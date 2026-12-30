package eu.siacs.conversations.m3.data

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.MoreExecutors
import eu.siacs.conversations.Config
import eu.siacs.conversations.R
import eu.siacs.conversations.crypto.axolotl.FingerprintStatus
import eu.siacs.conversations.entities.Account
import eu.siacs.conversations.entities.Contact
import eu.siacs.conversations.entities.Conversation
import eu.siacs.conversations.entities.Conversational
import eu.siacs.conversations.entities.Message
import eu.siacs.conversations.entities.Transferable
import eu.siacs.conversations.entities.TransferablePlaceholder
import eu.siacs.conversations.m3.JavaInterop
import eu.siacs.conversations.m3.MainActivity
import eu.siacs.conversations.m3.model.Encryption
import eu.siacs.conversations.persistance.DatabaseBackend
import eu.siacs.conversations.persistance.FileBackend
import eu.siacs.conversations.services.CallIntegrationConnectionService
import eu.siacs.conversations.services.XmppConnectionService
import eu.siacs.conversations.ui.BlockContactDialog
import eu.siacs.conversations.ui.RtpSessionActivity
import eu.siacs.conversations.ui.util.PresenceSelector
import eu.siacs.conversations.ui.util.ViewUtil
import eu.siacs.conversations.utils.GeoHelper
import eu.siacs.conversations.utils.MessageUtils
import eu.siacs.conversations.utils.Resolver
import eu.siacs.conversations.xmpp.Jid
import eu.siacs.conversations.xmpp.jingle.RtpCapability
import eu.siacs.conversations.xmpp.manager.JingleManager
import java.time.Instant

/** Performs user actions against the XMPP backend on behalf of the Compose UI. */
private const val HATS_ADD = "urn:xmpp:hats:commands:don"
private const val HATS_REMOVE = "urn:xmpp:hats:commands:doff"

class XmppController(private val activity: MainActivity, private val bridge: XmppBridge) {

    private val service: XmppConnectionService?
        get() = bridge.service.value

    fun conversation(uuid: String): Conversation? = service?.findConversationByUuid(uuid)

    fun account(uuid: String): Account? = service?.accounts?.firstOrNull { it.uuid == uuid }

    fun contact(accountUuid: String, address: String): Contact? =
        try {
            account(accountUuid)?.roster?.getContact(Jid.of(address))
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun toast(res: Int) = bridge.toast(activity.getString(res))

    // ---- chat --------------------------------------------------------------------------------

    /** Sends [text]; returns true if the composer should be cleared. */
    fun sendText(uuid: String, text: String): Boolean = sendText(uuid, text, OutgoingExtras())

    /** Reply target, spoiler hint and mention ranges to attach to an outgoing message. */
    data class OutgoingExtras(
        val replyToUuid: String? = null,
        val spoiler: String? = null,
        val mentions: List<Pair<IntRange, String>> = emptyList(),
    )

    fun sendText(uuid: String, text: String, extras: OutgoingExtras): Boolean {
        val service = service ?: return false
        val conversation = conversation(uuid) ?: return false
        val body = text.trim()
        if (body.isEmpty()) return false
        if (conversation.nextEncryption == Message.ENCRYPTION_PGP) {
            toast(R.string.pgp_message)
            return false
        }
        if (conversation.nextEncryption == Message.ENCRYPTION_AXOLOTL && launchTrustIfNeeded(conversation)) {
            return false
        }
        val correcting = conversation.correctingMessage
        val message: Message
        if (correcting == null) {
            message = Message(conversation, body, conversation.nextEncryption)
            Message.configurePrivateMessage(message)
            applyExtras(conversation, message, text, body, extras)
        } else {
            message = correcting
            val messageUuid = message.uuid
            message.putEdited(Message.BodyVersion(body, conversation.nextEncryption, null))
            DatabaseBackend.getInstance(activity).updateMessage(message, messageUuid)
        }
        service.sendMessage(message)
        conversation.setCorrectingMessage(null)
        saveDraft(uuid, "")
        bridge.invalidate()
        return true
    }

    private fun applyExtras(conversation: Conversation, message: Message, raw: String, body: String, extras: OutgoingExtras) {
        extras.replyToUuid?.let { target ->
            val original = conversation.findMessageWithUuid(target)
            if (original != null) {
                val group = conversation.mode == Conversational.MODE_MULTI && !message.isPrivateMessage
                val id = if (group) original.serverMsgId else original.remoteMsgId ?: original.uuid
                val author =
                    if (group) {
                        original.counterpart
                    } else if (original.status == Message.STATUS_RECEIVED) {
                        original.counterpart?.asBareJid()
                    } else {
                        conversation.account.jid.asBareJid()
                    }
                if (id != null) message.setReplyTo(id, author)
            }
        }
        if (extras.spoiler != null) message.spoiler = extras.spoiler
        if (extras.mentions.isNotEmpty()) {
            // ranges refer to the untrimmed text; convert them to code points of the trimmed body
            val offset = raw.indexOf(body).coerceAtLeast(0)
            message.mentions =
                extras.mentions.mapNotNull { (range, uri) ->
                    val start = range.first - offset
                    val end = range.last + 1 - offset
                    if (start < 0 || end > body.length || start >= end) {
                        null
                    } else {
                        eu.siacs.conversations.entities.Mention(body.codePointCount(0, start), body.codePointCount(0, end), uri)
                    }
                }
        }
    }

    /** XEP-0424: deletes one of our messages for everyone. */
    fun retract(uuid: String, messageUuid: String) {
        val conversation = conversation(uuid) ?: return
        val message = conversation.findMessageWithUuid(messageUuid) ?: return
        val connection = conversation.account.xmppConnection ?: return
        if (!connection.getManager(eu.siacs.conversations.xmpp.manager.ModerationManager::class.java).retract(message)) {
            toast(R.string.m3_retract_failed)
        }
        bridge.invalidate()
    }

    /** Group participants offered by @-mention autocomplete. */
    fun mentionCandidates(uuid: String): List<eu.siacs.conversations.m3.model.MentionCandidate> {
        val conversation = conversation(uuid) ?: return emptyList()
        if (conversation.mode != Conversational.MODE_MULTI) return emptyList()
        val room = conversation.address.asBareJid()
        return conversation.mucOptions.users
            .filter { user -> user.resource() != null && user.fullJid != null && !conversation.mucOptions.isSelf(user.fullJid) }
            .map { user ->
                val nick = user.resource()
                eu.siacs.conversations.m3.model.MentionCandidate(
                    nick = nick,
                    uri = "xmpp:" + (user.realJid?.asBareJid()?.toString() ?: "$room/$nick"),
                    avatar = null,
                    color = eu.siacs.conversations.utils.UIHelper.getColorForName(nick),
                )
            }
            .sortedBy { it.nick.lowercase() }
    }

    private fun launchTrustIfNeeded(conversation: Conversation): Boolean {
        val axolotl = conversation.account.axolotlService
        val targets = axolotl.getCryptoTargets(conversation)
        val hasUnaccepted = !conversation.acceptedCryptoTargets.containsAll(targets)
        val undecidedOwn = axolotl.getKeysWithTrust(FingerprintStatus.createActiveUndecided()).isNotEmpty()
        val undecidedContacts =
            axolotl.getKeysWithTrust(FingerprintStatus.createActiveUndecided(), targets).isNotEmpty()
        val pending = axolotl.findDevicesWithoutSession(conversation).isNotEmpty()
        val noTrusted = axolotl.anyTargetHasNoTrustedKeys(targets)
        val downloading = axolotl.hasPendingKeyFetches(targets)
        if (undecidedOwn || undecidedContacts || pending || noTrusted || hasUnaccepted || downloading) {
            axolotl.createSessionsIfNeeded(conversation)
            trustRequests.value = conversation.uuid
            return true
        }
        return false
    }

    /** The conversation whose OMEMO trust prompt is open, if any. */
    val trustRequests = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    private fun undecided(axolotl: eu.siacs.conversations.crypto.axolotl.AxolotlService, keys: Set<org.whispersystems.libsignal.IdentityKey>) =
        keys.map { key ->
            val fingerprint = eu.siacs.conversations.utils.CryptoHelper.bytesToHex(key.publicKey.serialize())
            eu.siacs.conversations.m3.model.DeviceKey(
                fingerprint = fingerprint,
                pretty = KeysMapper.prettyOmemo(fingerprint),
                trust = axolotl.getFingerprintTrust(fingerprint)?.let(KeysMapper::trustOf) ?: eu.siacs.conversations.m3.model.KeyTrust.UNDECIDED,
                active = true,
            )
        }

    /** Mirrors TrustKeysActivity: our undecided devices, and each recipient's undecided (or only) devices. */
    fun trustPrompt(uuid: String): eu.siacs.conversations.m3.model.TrustPrompt? {
        val conversation = conversation(uuid) ?: return null
        val axolotl = conversation.account.axolotlService ?: return null
        val targets = axolotl.getCryptoTargets(conversation)
        val accepted = conversation.acceptedCryptoTargets
        val ownKeys = axolotl.getKeysWithTrust(FingerprintStatus.createActiveUndecided())
        val foreign =
            targets.mapNotNull { jid ->
                val hasTrusted = axolotl.getNumTrustedKeys(jid) > 0
                val keys = axolotl.getKeysWithTrust(FingerprintStatus.createActiveUndecided(), jid).toMutableSet()
                if (!hasTrusted && ownKeys.isEmpty()) keys.addAll(axolotl.getKeysWithTrust(FingerprintStatus.createActive(false), jid))
                if (keys.isEmpty() && accepted.contains(jid) && hasTrusted) {
                    null
                } else {
                    eu.siacs.conversations.m3.model.TrustTarget(jid.asBareJid().toString(), undecided(axolotl, keys), hasTrusted)
                }
            }
        return eu.siacs.conversations.m3.model.TrustPrompt(
            own = undecided(axolotl, ownKeys),
            targets = foreign,
            fetching = axolotl.hasPendingKeyFetches(targets),
        )
    }

    /** Applies the trust decisions of the prompt and accepts its recipients. */
    fun commitTrust(uuid: String, decisions: Map<String, Boolean>) {
        val service = service ?: return
        val conversation = conversation(uuid) ?: return
        val axolotl = conversation.account.axolotlService ?: return
        decisions.forEach { (fingerprint, trusted) -> axolotl.setFingerprintTrust(fingerprint, FingerprintStatus.createActive(trusted)) }
        if (conversation.mode == Conversation.MODE_MULTI) {
            conversation.setAcceptedCryptoTargets(
                com.google.common.collect.ImmutableSet.builder<Jid>()
                    .addAll(conversation.acceptedCryptoTargets)
                    .addAll(axolotl.getCryptoTargets(conversation))
                    .build(),
            )
            service.updateConversation(conversation)
        }
        trustRequests.value = null
        bridge.invalidate()
    }

    /** Files shared into a conversation, waiting for the user to confirm sending them. */
    val pendingShare = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, eu.siacs.conversations.m3.model.SharePayload>?>(null)

    /** Hands [payload] to conversation [uuid]: text becomes the draft, files are offered for sending. */
    fun deliverShare(uuid: String, payload: eu.siacs.conversations.m3.model.SharePayload) {
        val text = payload.text
        if (!text.isNullOrBlank()) {
            saveDraft(uuid, if (payload.asQuote) text.lines().joinToString("\n") { "> $it" } + "\n" else text)
        }
        if (payload.uris.isNotEmpty()) pendingShare.value = uuid to payload
        bridge.invalidate()
    }

    /** Sends (or drops) the files waiting in [pendingShare]. */
    fun confirmShare(send: Boolean) {
        val (uuid, payload) = pendingShare.value ?: return
        pendingShare.value = null
        if (send) attach(uuid, payload.uris, asImage = true)
    }

    fun saveDraft(uuid: String, text: String) {
        val conversation = conversation(uuid) ?: return
        if (conversation.setNextMessage(text)) {
            service?.updateConversation(conversation)
        }
    }

    fun startCorrection(uuid: String, messageUuid: String): String? {
        val conversation = conversation(uuid) ?: return null
        val message = conversation.findMessageWithUuid(messageUuid) ?: return null
        conversation.setCorrectingMessage(message)
        return message.body
    }

    fun cancelCorrection(uuid: String) {
        conversation(uuid)?.setCorrectingMessage(null)
    }

    fun markRead(uuid: String, lastMessageUuid: String?) {
        val conversation = conversation(uuid) ?: return
        if (lastMessageUuid != null) service?.sendReadMarker(conversation, lastMessageUuid)
    }

    fun loadMore(uuid: String, before: Long) {
        val service = service ?: return
        val conversation = conversation(uuid) ?: return
        service.loadMoreMessages(
            conversation,
            before,
            object : XmppConnectionService.OnMoreMessagesLoaded {
                override fun onMoreMessagesLoaded(count: Int, conversation: Conversation) {
                    activity.runOnUiThread { bridge.invalidate() }
                }

                override fun informUser(r: Int) {
                    activity.runOnUiThread { toast(r) }
                }
            },
        )
    }

    fun archive(uuid: String) {
        val conversation = conversation(uuid) ?: return
        service?.archiveConversation(conversation)
        bridge.invalidate()
    }

    fun togglePinned(uuid: String) {
        val conversation = conversation(uuid) ?: return
        conversation.setPinnedOnTop(!conversation.isPinnedOnTop)
        service?.updateConversation(conversation)
        bridge.invalidate()
    }

    /** Mutes for [seconds] (or forever if < 0); 0 unmutes. */
    fun mute(uuid: String, seconds: Long) {
        val conversation = conversation(uuid) ?: return
        val till =
            when {
                seconds == 0L -> Instant.EPOCH
                seconds < 0 -> Instant.MAX
                else -> Instant.now().plusSeconds(seconds)
            }
        conversation.setMutedTill(till)
        service?.updateConversation(conversation)
        bridge.invalidate()
    }

    fun setEncryption(uuid: String, encryption: Encryption) {
        val conversation = conversation(uuid) ?: return
        val value =
            when (encryption) {
                Encryption.OMEMO -> Message.ENCRYPTION_AXOLOTL
                Encryption.OX -> Message.ENCRYPTION_OX
                Encryption.PGP -> Message.ENCRYPTION_PGP
                Encryption.NONE -> Message.ENCRYPTION_NONE
            }
        if (conversation.setNextEncryption(value)) {
            service?.updateConversation(conversation)
        }
        bridge.invalidate()
    }

    fun clearHistory(uuid: String) {
        val conversation = conversation(uuid) ?: return
        service?.clearConversationHistory(conversation)
        bridge.invalidate()
    }

    fun toggleReaction(uuid: String, messageUuid: String, emoji: String) {
        val conversation = conversation(uuid) ?: return
        val message = conversation.findMessageWithUuid(messageUuid) ?: return
        val current = message.aggregatedReactions.ourReactions.toMutableSet()
        if (!current.add(emoji)) current.remove(emoji)
        activity.sendReactions(message, current)
    }

    fun resend(uuid: String, messageUuid: String) {
        val conversation = conversation(uuid) ?: return
        val message = conversation.findMessageWithUuid(messageUuid) ?: return
        service?.resendFailedMessages(message, false)
    }

    fun download(uuid: String, messageUuid: String) {
        val service = service ?: return
        val message = conversation(uuid)?.findMessageWithUuid(messageUuid) ?: return
        val transferable = message.transferable
        if (transferable != null) {
            if (transferable is TransferablePlaceholder && message.hasFileOnRemoteHost()) {
                service.httpConnectionManager.createNewDownloadConnection(message, true)
            } else if (!transferable.start()) {
                toast(R.string.not_connected_try_again)
            }
        } else if (message.treatAsDownloadable() || message.hasFileOnRemoteHost() ||
            MessageUtils.unInitiatedButKnownSize(message)
        ) {
            service.httpConnectionManager.createNewDownloadConnection(message, true)
        }
    }

    fun cancelTransfer(uuid: String, messageUuid: String) {
        val message = conversation(uuid)?.findMessageWithUuid(messageUuid) ?: return
        val transferable: Transferable? = message.transferable
        if (transferable != null) {
            transferable.cancel()
        } else if (message.status != Message.STATUS_RECEIVED) {
            service?.markMessage(message, Message.STATUS_SEND_FAILED, Message.ERROR_MESSAGE_CANCELLED)
        }
    }

    fun open(uuid: String, messageUuid: String) {
        val service = service ?: return
        val message = conversation(uuid)?.findMessageWithUuid(messageUuid) ?: return
        val file = service.fileBackend.getFile(message)
        ViewUtil.view(activity, file, message.uuid)
    }

    fun attach(uuid: String, uris: List<Uri>, asImage: Boolean) {
        val service = service ?: return
        val conversation = conversation(uuid) ?: return
        for (uri in uris) {
            val type = activity.contentResolver.getType(uri)
            val future =
                if (asImage && type?.startsWith("image/") == true) {
                    service.attachImageToConversation(conversation, uri, type)
                } else {
                    service.attachFileToConversation(conversation, uri, type)
                }
            Futures.addCallback(
                future,
                object : FutureCallback<Void?> {
                    override fun onSuccess(result: Void?) {
                        activity.runOnUiThread { bridge.invalidate() }
                    }

                    override fun onFailure(t: Throwable) {
                        activity.runOnUiThread {
                            Toast.makeText(activity, t.message ?: activity.getString(R.string.error), Toast.LENGTH_LONG)
                                .show()
                        }
                    }
                },
                MoreExecutors.directExecutor(),
            )
        }
        bridge.invalidate()
    }

    /** Tells the notification service which chat is on screen, to suppress its notifications. */
    fun setOpenConversation(uuid: String?) {
        val service = service ?: return
        service.notificationService.setOpenConversation(uuid?.let { conversation(it) })
        if (uuid != null) conversation(uuid)?.let { service.notificationService.clear(it) }
    }

    fun newPhotoFile(): java.io.File = FileBackend.Cache(activity).takePicture()

    fun uriForFile(file: java.io.File): Uri = FileBackend.getUriForFile(activity, file)

    fun openLocation(uuid: String, messageUuid: String) {
        val message = conversation(uuid)?.findMessageWithUuid(messageUuid) ?: return
        try {
            activity.startActivity(GeoHelper.showLocationIntent(activity, message))
        } catch (_: RuntimeException) {
            toast(R.string.no_application_found_to_display_location)
        }
    }

    // ---- calls ---------------------------------------------------------------------------------

    /** XEP-0272: joins (or starts) the group call of a group chat, then runs [onJoined]. */
    fun groupCall(uuid: String, video: Boolean, onJoined: () -> Unit) {
        val conversation = conversation(uuid) ?: return
        if (conversation.mode != Conversational.MODE_MULTI) return
        val service = service ?: return
        val permissions =
            if (video) {
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            } else {
                arrayOf(Manifest.permission.RECORD_AUDIO)
            }
        activity.withPermissions(permissions) {
            if (groupCallOf(uuid) == null && JingleManager.isBusy(service.accounts)) {
                toast(R.string.only_one_call_at_a_time)
                return@withPermissions
            }
            val media =
                if (video) {
                    java.util.EnumSet.of(eu.siacs.conversations.xmpp.jingle.Media.AUDIO, eu.siacs.conversations.xmpp.jingle.Media.VIDEO)
                } else {
                    java.util.EnumSet.of(eu.siacs.conversations.xmpp.jingle.Media.AUDIO)
                }
            val call =
                conversation.account.xmppConnection
                    ?.getManager(eu.siacs.conversations.xmpp.manager.MujiManager::class.java)
                    ?.join(conversation, media)
            if (call == null) {
                toast(R.string.m3_group_call_unavailable)
            } else {
                bridge.invalidate()
                onJoined()
            }
        }
    }

    fun groupCallOf(uuid: String): eu.siacs.conversations.xmpp.jingle.MujiCall? =
        conversation(uuid)?.let { Mappers.groupCall(it) }

    /** XEP-0045 §8.6: asks the moderators of a moderated group for voice. */
    /** Answers the join bar of a group that is not joined: retry, leave, password or accept. */
    fun joinAction(uuid: String, action: eu.siacs.conversations.m3.model.JoinAction, password: String? = null) {
        val service = service ?: return
        val conversation = conversation(uuid) ?: return
        when (action) {
            eu.siacs.conversations.m3.model.JoinAction.RETRY -> service.joinMuc(conversation)
            eu.siacs.conversations.m3.model.JoinAction.LEAVE -> service.archiveConversation(conversation)
            eu.siacs.conversations.m3.model.JoinAction.PASSWORD -> service.providePasswordForMuc(conversation, password.orEmpty())
            eu.siacs.conversations.m3.model.JoinAction.ACCEPT -> {
                conversation.setAcceptNonAnonymous(true)
                service.updateConversation(conversation)
                service.joinMuc(conversation)
            }
        }
        bridge.invalidate()
    }

    fun requestVoice(uuid: String) {
        val service = service ?: return
        val conversation = conversation(uuid) ?: return
        val request = im.conversations.android.xmpp.model.stanza.Message(im.conversations.android.xmpp.model.stanza.Message.Type.NORMAL)
        request.to = conversation.address.asBareJid()
        request.addExtension(
            im.conversations.android.xmpp.model.data.Data.of(
                mapOf<String, Any>("muc#role" to "participant"),
                "http://jabber.org/protocol/muc#request",
            ),
        )
        service.sendMessagePacket(conversation.account, request)
        toast(R.string.m3_voice_requested)
    }

    fun leaveGroupCall(uuid: String) {
        conversation(uuid)
            ?.account
            ?.xmppConnection
            ?.getManager(eu.siacs.conversations.xmpp.manager.MujiManager::class.java)
            ?.leave()
        bridge.invalidate()
    }

    fun call(uuid: String, video: Boolean) {
        val service = service ?: return
        val conversation = conversation(uuid) ?: return
        if (conversation.mode != Conversational.MODE_SINGLE) return
        val permissions =
            if (video) {
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            } else {
                arrayOf(Manifest.permission.RECORD_AUDIO)
            }
        activity.withPermissions(permissions) { placeCall(service, conversation, video) }
    }

    private fun placeCall(service: XmppConnectionService, conversation: Conversation, video: Boolean) {
        if (JingleManager.isBusy(service.accounts)) {
            toast(R.string.only_one_call_at_a_time)
            return
        }
        val account = conversation.account
        if (account.setOption(Account.OPTION_SOFT_DISABLED, false)) {
            service.updateAccount(account)
        }
        val action = if (video) RtpSessionActivity.ACTION_MAKE_VIDEO_CALL else RtpSessionActivity.ACTION_MAKE_VOICE_CALL
        val contact = conversation.contact
        if (Config.USE_JINGLE_MESSAGE_INIT && RtpCapability.jmiSupport(contact)) {
            CallIntegrationConnectionService.placeCall(
                service,
                account,
                contact.address.asBareJid(),
                RtpSessionActivity.actionToMedia(action),
            )
        } else {
            val capability = if (video) RtpCapability.Capability.VIDEO else RtpCapability.Capability.AUDIO
            PresenceSelector.selectFullJidForDirectRtpConnection(activity, contact, capability) { fullJid ->
                CallIntegrationConnectionService.placeCall(service, account, fullJid, RtpSessionActivity.actionToMedia(action))
            }
        }
    }

    // ---- contacts & conversations --------------------------------------------------------------

    fun startChat(accountUuid: String, address: String): String? {
        val service = service ?: return null
        val account = account(accountUuid) ?: return null
        val jid =
            try {
                Jid.ofUserInput(address)
            } catch (_: IllegalArgumentException) {
                toast(R.string.invalid_jid)
                return null
            }
        return service.findOrCreateConversation(account, jid, false, true).uuid
    }

    /** Adds [address] to the roster of [accountUuid]; returns the conversation uuid. */
    fun addContact(accountUuid: String, address: String): String? {
        val service = service ?: return null
        val account = account(accountUuid) ?: return null
        val jid =
            try {
                Jid.ofUserInput(address.trim())
            } catch (_: IllegalArgumentException) {
                toast(R.string.invalid_jid)
                return null
            }
        val contact = account.roster.getContact(jid)
        if (!contact.showInRoster() && !contact.isSelf) {
            service.createContact(contact)
        }
        return service.findOrCreateConversation(account, jid, false, true).uuid
    }

    fun joinChannel(accountUuid: String, address: String): String? {
        val service = service ?: return null
        val account = account(accountUuid) ?: return null
        val jid =
            try {
                Jid.ofUserInput(address.trim())
            } catch (_: IllegalArgumentException) {
                toast(R.string.invalid_jid)
                return null
            }
        return JavaInterop.joinChannel(service, account, jid).uuid
    }

    fun toggleBlock(accountUuid: String, address: String) {
        val contact = contact(accountUuid, address) ?: return
        BlockContactDialog.show(activity, contact)
    }

    fun deleteContact(accountUuid: String, address: String) {
        val contact = contact(accountUuid, address) ?: return
        service?.deleteContactOnServer(contact)
        bridge.invalidate()
    }

    // ---- accounts ------------------------------------------------------------------------------

    sealed interface LoginResult {
        data class Started(val accountUuid: String) : LoginResult

        data class InvalidAddress(val message: String) : LoginResult

        data class Failed(val message: String) : LoginResult
    }

    fun login(address: String, password: String, register: Boolean, hostname: String?, port: Int?): LoginResult {
        val service = service ?: return LoginResult.Failed(activity.getString(R.string.not_connected_try_again))
        val jid =
            try {
                Jid.ofUserInput(address.trim()).also { Resolver.checkDomain(it) }
            } catch (_: RuntimeException) {
                return LoginResult.InvalidAddress(activity.getString(R.string.invalid_jid))
            }
        if (jid.local == null) return LoginResult.InvalidAddress(activity.getString(R.string.invalid_jid))
        if (service.findAccountByJid(jid) != null) {
            return LoginResult.InvalidAddress(activity.getString(R.string.account_already_exists))
        }
        val account = Account(jid.asBareJid(), password)
        applyConnectionOverride(account, hostname, port)
        account.setOption(Account.OPTION_REGISTER, register)
        service.createAccount(account)
        bridge.invalidate()
        return LoginResult.Started(account.uuid)
    }

    /** Stores a manual hostname/port; the core honours it only with extended connection options on. */
    private fun applyConnectionOverride(account: Account, hostname: String?, port: Int?) {
        val manualHost = hostname?.trim()?.takeIf { it.isNotEmpty() }
        account.setHostname(manualHost)
        account.port = port ?: 5222
        if (manualHost != null) {
            androidx.preference.PreferenceManager.getDefaultSharedPreferences(activity)
                .edit()
                .putBoolean(eu.siacs.conversations.AppSettings.SHOW_CONNECTION_OPTIONS, true)
                .apply()
        }
    }

    fun retryLogin(accountUuid: String, password: String, hostname: String?, port: Int?) {
        val service = service ?: return
        val account = account(accountUuid) ?: return
        account.password = password
        applyConnectionOverride(account, hostname, port)
        account.setOption(Account.OPTION_DISABLED, false)
        service.updateAccount(account)
    }

    fun setAccountEnabled(accountUuid: String, enabled: Boolean) {
        val service = service ?: return
        val account = account(accountUuid) ?: return
        account.setOption(Account.OPTION_DISABLED, !enabled)
        service.updateAccount(account)
        bridge.invalidate()
    }

    fun deleteAccount(accountUuid: String) {
        val service = service ?: return
        val account = account(accountUuid) ?: return
        service.deleteAccount(account)
        bridge.invalidate()
    }

    // ---- legacy screens ------------------------------------------------------------------------

    // ---- group settings ----------------------------------------------------------------------

    fun groupSettings(uuid: String): eu.siacs.conversations.m3.model.GroupSettings? {
        val conversation = conversation(uuid) ?: return null
        if (conversation.mode != Conversation.MODE_MULTI) return null
        val muc = conversation.mucOptions
        val owner = (muc.self?.ranks(im.conversations.android.xmpp.model.muc.Affiliation.OWNER) == true)
        val config = eu.siacs.conversations.ui.util.MucConfiguration.get(activity, muc)
        val notify =
            when {
                Instant.MAX == conversation.mutedTill -> eu.siacs.conversations.m3.model.NotifyLevel.NEVER
                conversation.alwaysNotify() -> eu.siacs.conversations.m3.model.NotifyLevel.ALL
                else -> eu.siacs.conversations.m3.model.NotifyLevel.MENTIONS
            }
        return eu.siacs.conversations.m3.model.GroupSettings(
            name = muc.roomConfigName.orEmpty(),
            subject = muc.subject.orEmpty(),
            canEditName = owner,
            canEditSubject = muc.canChangeSubject(),
            privateGroup = muc.isPrivateAndNonAnonymous,
            owner = owner,
            options = config.names.indices.map { eu.siacs.conversations.m3.model.GroupOption(config.names[it], config.values[it]) },
            notify = notify,
        )
    }

    private val onConfigurationPushed =
        object : com.google.common.util.concurrent.FutureCallback<Void?> {
            override fun onSuccess(result: Void?) {
                toast(R.string.modified_conference_options)
                bridge.invalidate()
            }

            override fun onFailure(t: Throwable) = toast(R.string.could_not_modify_conference_options)
        }

    private fun pushConfiguration(conversation: Conversation, options: Map<String, Any>) {
        val future =
            conversation.account.xmppConnection
                .getManager(eu.siacs.conversations.xmpp.manager.MultiUserChatManager::class.java)
                .pushConfiguration(conversation, options)
        com.google.common.util.concurrent.Futures.addCallback(future, onConfigurationPushed, androidx.core.content.ContextCompat.getMainExecutor(activity))
    }

    /** Renames the room (owners) and changes its topic (when allowed); null leaves a field alone. */
    fun setGroupInfo(uuid: String, name: String?, subject: String?) {
        val service = service ?: return
        val conversation = conversation(uuid) ?: return
        val muc = conversation.mucOptions
        if (subject != null && muc.canChangeSubject() && subject != muc.subject.orEmpty()) {
            service.pushSubjectToConference(conversation, subject)
        }
        if (name != null && (muc.self?.ranks(im.conversations.android.xmpp.model.muc.Affiliation.OWNER) == true) && name != muc.roomConfigName.orEmpty()) {
            pushConfiguration(conversation, mapOf("muc#roomconfig_persistentroom" to true, "muc#roomconfig_roomname" to name))
        }
    }

    /** Pushes the room option switches, in the order [groupSettings] listed them. */
    fun setGroupOptions(uuid: String, values: List<Boolean>) {
        val conversation = conversation(uuid) ?: return
        val config = eu.siacs.conversations.ui.util.MucConfiguration.get(activity, conversation.mucOptions)
        if (values.size != config.values.size) return
        pushConfiguration(conversation, config.toBundle(values.toBooleanArray()))
    }

    fun setNotifyLevel(uuid: String, level: eu.siacs.conversations.m3.model.NotifyLevel) {
        val conversation = conversation(uuid) ?: return
        if (level == eu.siacs.conversations.m3.model.NotifyLevel.NEVER) {
            conversation.setMutedTill(Instant.MAX)
        } else {
            conversation.setMutedTill(null)
            conversation.setAlwaysNotify(level == eu.siacs.conversations.m3.model.NotifyLevel.ALL)
        }
        service?.updateConversation(conversation)
        bridge.invalidate()
    }

    /** Destroys the room on the server; [onDestroyed] runs on success. */
    fun destroyGroup(uuid: String, onDestroyed: () -> Unit) {
        val service = service ?: return
        val conversation = conversation(uuid) ?: return
        val privateGroup = conversation.isPrivateAndNonAnonymous
        com.google.common.util.concurrent.Futures.addCallback(
            service.destroyRoom(conversation),
            object : com.google.common.util.concurrent.FutureCallback<Void?> {
                override fun onSuccess(result: Void?) {
                    service.archiveConversation(conversation)
                    bridge.invalidate()
                    onDestroyed()
                }

                override fun onFailure(t: Throwable) = toast(if (privateGroup) R.string.could_not_destroy_room else R.string.could_not_destroy_channel)
            },
            androidx.core.content.ContextCompat.getMainExecutor(activity),
        )
    }

    /** Every file shared in conversation [uuid], newest first. */
    suspend fun mediaOf(uuid: String): List<eu.siacs.conversations.m3.model.MediaEntry> {
        val service = service ?: return emptyList()
        val conversation = conversation(uuid) ?: return emptyList()
        val attachments =
            kotlinx.coroutines.suspendCancellableCoroutine<List<eu.siacs.conversations.ui.util.Attachment>> { continuation ->
                service.getAttachments(conversation, 0) { found ->
                    if (continuation.isActive) continuation.resumeWith(Result.success(found))
                }
            }
        return attachments.mapNotNull { attachment ->
            val path = attachment.uri?.path ?: return@mapNotNull null
            val mime = attachment.mime
            val kind =
                when {
                    mime == null -> eu.siacs.conversations.m3.model.MediaKind.DOCUMENT
                    mime.startsWith("image/") || mime.startsWith("video/") -> eu.siacs.conversations.m3.model.MediaKind.VISUAL
                    mime.startsWith("audio/") -> eu.siacs.conversations.m3.model.MediaKind.AUDIO
                    else -> eu.siacs.conversations.m3.model.MediaKind.DOCUMENT
                }
            eu.siacs.conversations.m3.model.MediaEntry(
                messageUuid = attachment.uuid.toString(),
                path = path,
                mime = mime,
                kind = kind,
                video = mime?.startsWith("video/") == true,
                name = java.io.File(path).name,
            )
        }
    }

    /** Opens a shared document or audio file in another app. */
    fun openFile(entry: eu.siacs.conversations.m3.model.MediaEntry) {
        val file = java.io.File(entry.path)
        val uri = runCatching { eu.siacs.conversations.persistance.FileBackend.getUriForFile(activity, file) }.getOrNull() ?: return
        val intent =
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, entry.mime ?: "*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            activity.startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            toast(R.string.no_application_found)
        }
    }

    // ---- account server page (EditAccountActivity in M3) -------------------------------------

    @Suppress("CyclomaticComplexMethod", "LongMethod")
    fun serverInfo(accountUuid: String): eu.siacs.conversations.m3.model.ServerInfo? {
        val account = account(accountUuid) ?: return null
        val magic = account.isOptionSet(Account.OPTION_MAGIC_CREATE)
        if (!account.isOnlineAndConnected) return eu.siacs.conversations.m3.model.ServerInfo(connected = false, magicCreate = magic)
        val connection = account.xmppConnection
        val features = connection.features
        fun feature(label: Int, on: Boolean, value: String? = null) = eu.siacs.conversations.m3.model.ServerFeature(label, value, on)
        val push = eu.siacs.conversations.services.PushManagementService(activity)
        val pep = connection.getManager(eu.siacs.conversations.xmpp.manager.PepManager::class.java)
        val pepValue =
            when {
                !pep.isAvailable -> null
                account.axolotlService?.isPepBroken == true -> activity.getString(R.string.server_info_broken)
                pep.hasPublishOptions() -> null
                else -> activity.getString(R.string.server_info_partial)
            }
        val upload = connection.getManager(eu.siacs.conversations.xmpp.manager.HttpUploadManager::class.java).service
        val list =
            buildList {
                add(feature(R.string.server_info_roster_version, connection.getManager(eu.siacs.conversations.xmpp.manager.RosterManager::class.java).versioning()))
                add(feature(R.string.server_info_carbon_messages, connection.getManager(eu.siacs.conversations.xmpp.manager.CarbonsManager::class.java).isEnabled))
                add(feature(R.string.server_info_mam, connection.getManager(eu.siacs.conversations.xmpp.manager.MessageArchiveManager::class.java).hasFeature()))
                add(feature(R.string.server_info_csi, connection.getManager(eu.siacs.conversations.xmpp.manager.ClientStateIndicationManager::class.java).hasFeature()))
                add(feature(R.string.server_info_blocking, connection.getManager(eu.siacs.conversations.xmpp.manager.BlockingManager::class.java).hasFeature()))
                add(feature(R.string.server_info_stream_management, features.sm()))
                add(
                    feature(
                        R.string.server_info_external_service_discovery,
                        connection.getManager(eu.siacs.conversations.xmpp.manager.ExternalServiceDiscoveryManager::class.java).hasFeature(),
                    ),
                )
                add(feature(R.string.server_info_bind2, features.bind2()))
                add(feature(R.string.server_info_sasl2, features.sasl2()))
                add(feature(R.string.server_info_pep, pep.isAvailable, pepValue))
                add(feature(R.string.server_info_http_upload, upload != null, upload?.maxFileSize?.let { eu.siacs.conversations.utils.UIHelper.filesizeToString(it) }))
                if (push.isEnabled) add(feature(R.string.server_info_push, push.available(account)))
            }
        val rxTx = connection.stanzaRxTx
        return eu.siacs.conversations.m3.model.ServerInfo(
            connected = true,
            sessionEstablished = eu.siacs.conversations.utils.UIHelper.readableTimeDifferenceFull(activity, connection.lastSessionEstablished),
            loginMechanism = features.loginMechanism(),
            stanzas = "${rxTx.rx()} / ${rxTx.tx()}",
            features = list,
            magicCreate = magic,
            canWipeDevices = account.axolotlService?.ownDeviceIds?.isNotEmpty() == true,
        )
    }

    /** Changes the account password on the server; [onResult] gets null on success, else an error string res. */
    fun changePassword(accountUuid: String, current: String, new: String, onResult: (Int?) -> Unit) {
        val service = service ?: return
        val account = account(accountUuid) ?: return
        when {
            !account.isOptionSet(Account.OPTION_MAGIC_CREATE) && current != account.password -> onResult(R.string.account_status_unauthorized)
            new.isBlank() -> onResult(R.string.password_should_not_be_empty)
            else ->
                com.google.common.util.concurrent.Futures.addCallback(
                    service.updateAccountPasswordOnServer(account, new),
                    object : com.google.common.util.concurrent.FutureCallback<Void?> {
                        override fun onSuccess(result: Void?) {
                            toast(R.string.password_changed)
                            onResult(null)
                        }

                        override fun onFailure(t: Throwable) = onResult(R.string.could_not_change_password)
                    },
                    androidx.core.content.ContextCompat.getMainExecutor(activity),
                )
        }
    }

    /** Fetches the server-side archiving default; null when the server would not say. */
    fun archiving(accountUuid: String, onResult: (eu.siacs.conversations.m3.model.ArchivingDefault?) -> Unit) {
        val account = account(accountUuid) ?: return onResult(null)
        com.google.common.util.concurrent.Futures.addCallback(
            account.xmppConnection.getManager(eu.siacs.conversations.xmpp.manager.MessageArchiveManager::class.java).archivingPreference,
            object : com.google.common.util.concurrent.FutureCallback<im.conversations.android.xmpp.model.mam.Preferences.Default> {
                override fun onSuccess(result: im.conversations.android.xmpp.model.mam.Preferences.Default) =
                    onResult(eu.siacs.conversations.m3.model.ArchivingDefault.valueOf(result.name))

                override fun onFailure(t: Throwable) {
                    toast(R.string.unable_to_fetch_mam_prefs)
                    onResult(null)
                }
            },
            androidx.core.content.ContextCompat.getMainExecutor(activity),
        )
    }

    fun setArchiving(accountUuid: String, value: eu.siacs.conversations.m3.model.ArchivingDefault) {
        val account = account(accountUuid) ?: return
        account.xmppConnection
            .getManager(eu.siacs.conversations.xmpp.manager.MessageArchiveManager::class.java)
            .setArchivingPreference(im.conversations.android.xmpp.model.mam.Preferences.Default.valueOf(value.name))
    }

    /** Removes every other device of ours from the OMEMO device list. */
    fun wipeOtherDevices(accountUuid: String) {
        account(accountUuid)?.axolotlService?.wipeOtherPepDevices()
        bridge.invalidate()
    }

    /** Addresses this account blocks (XEP-0191), sorted. */
    fun blocklist(accountUuid: String): List<String> {
        val account = account(accountUuid) ?: return emptyList()
        if (!account.isOnlineAndConnected) return emptyList()
        return account.xmppConnection
            .getManager(eu.siacs.conversations.xmpp.manager.BlockingManager::class.java)
            .blocklist
            .map { it.toString() }
            .sorted()
    }

    fun blockAddress(accountUuid: String, address: String) {
        val service = service ?: return
        val account = account(accountUuid) ?: return
        val jid = runCatching { Jid.of(address.trim()) }.getOrNull() ?: return toast(R.string.invalid_jid)
        if (service.sendBlockRequest(eu.siacs.conversations.entities.RawBlockable(account, jid), false, null)) {
            toast(R.string.corresponding_chats_closed)
        }
        bridge.invalidate()
    }

    fun unblockAddress(accountUuid: String, address: String) {
        val service = service ?: return
        val account = account(accountUuid) ?: return
        val jid = runCatching { Jid.of(address) }.getOrNull() ?: return
        val blockable: eu.siacs.conversations.entities.Blockable =
            if (jid.isFullJid) eu.siacs.conversations.entities.RawBlockable(account, jid) else account.roster.getContact(jid)
        service.sendUnblockRequest(blockable)
        bridge.invalidate()
    }

    // ---- search ------------------------------------------------------------------------------

    /** Full text search over stored messages, everywhere or in one conversation. */
    suspend fun searchMessages(query: String, conversationUuid: String? = null): List<eu.siacs.conversations.m3.model.SearchHit> {
        val service = service ?: return emptyList()
        val term = eu.siacs.conversations.utils.FtsUtils.parse(query)
        if (term.isEmpty()) return emptyList()
        val found =
            kotlinx.coroutines.suspendCancellableCoroutine<List<eu.siacs.conversations.entities.Message>> { continuation ->
                eu.siacs.conversations.services.MessageSearchTask.search(service, term, conversationUuid) { _, messages ->
                    if (continuation.isActive) continuation.resumeWith(Result.success(messages))
                }
            }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            found.asReversed().map { Mappers.searchHit(activity, service, it) }
        }
    }

    // ---- keys and trust ----------------------------------------------------------------------

    fun keys(accountUuid: String, address: String): eu.siacs.conversations.m3.model.KeysState? =
        service?.let { KeysMapper.keys(it, accountUuid, address) }

    /** Trusts or distrusts an OMEMO device; an undecided device becomes active and decided. */
    fun setKeyTrust(accountUuid: String, fingerprint: String, trusted: Boolean) {
        val axolotl = account(accountUuid)?.axolotlService ?: return
        axolotl.setFingerprintTrust(fingerprint, eu.siacs.conversations.crypto.axolotl.FingerprintStatus.createActive(trusted))
        bridge.invalidate()
    }

    /** Marks an OMEMO key as compromised-for-us (legacy "distrust"). */
    fun purgeKey(accountUuid: String, fingerprint: String) {
        account(accountUuid)?.axolotlService?.distrustFingerprint(fingerprint) ?: return
        bridge.invalidate()
    }

    /** Verifies fingerprints from a scanned xmpp: URI. Returns false when the code does not fit [address]. */
    fun verifyScanned(accountUuid: String, address: String, code: String): Boolean {
        val service = service ?: return false
        val account = account(accountUuid) ?: return false
        val uri =
            when (val parsed = runCatching { de.gultsch.common.MiniUri.tryParse(code.trim()) }.getOrNull()) {
                is de.gultsch.common.MiniUri.Xmpp -> parsed
                is de.gultsch.common.MiniUri.Transformable -> parsed.transform() as? de.gultsch.common.MiniUri.Xmpp
                else -> null
            } ?: return false
        if (!uri.isAddress || !uri.hasOmemoFingerprints() || uri.asJid()?.asBareJid()?.toString() != address) return false
        val verified =
            if (account.jid.asBareJid().toString() == address) {
                service.verifyFingerprints(account, uri.omemoFingerprints)
            } else {
                val contact = contact(accountUuid, address) ?: return false
                service.verifyFingerprints(contact, uri.omemoFingerprints)
            }
        bridge.invalidate()
        return verified
    }

    private fun oxManager(accountUuid: String): eu.siacs.conversations.xmpp.manager.OxManager? =
        account(accountUuid)?.xmppConnection?.getManager(eu.siacs.conversations.xmpp.manager.OxManager::class.java)

    /** Looks for a new OX key of [address]; returns its fingerprint when it changed. */
    suspend fun oxCheck(accountUuid: String, address: String): String? {
        val ox = oxManager(accountUuid) ?: return null
        val changed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ox.checkForKeyChange(Jid.of(address)) }
        bridge.invalidate()
        return changed
    }

    /** Trusts the OX key [address] announces now. Returns its fingerprint, or null when none could be fetched. */
    suspend fun oxAcceptNewKey(accountUuid: String, address: String): String? {
        val ox = oxManager(accountUuid) ?: return null
        val fingerprint = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ox.acceptNewKey(Jid.of(address)) }
        bridge.invalidate()
        return fingerprint
    }

    /** Creates an OX secret key backup on the server; returns the backup code, or null on failure. */
    suspend fun oxCreateBackup(accountUuid: String): String? {
        val ox = oxManager(accountUuid) ?: return null
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { ox.createBackup() }.getOrNull() }
    }

    /** Restores our OX key from the server backup. */
    suspend fun oxRestoreBackup(accountUuid: String, code: String): Result<String> {
        val ox = oxManager(accountUuid) ?: return Result.failure(IllegalStateException("offline"))
        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { ox.restoreBackup(code) } }
        bridge.invalidate()
        return result
    }

    suspend fun oxHasBackup(accountUuid: String): Boolean {
        val ox = oxManager(accountUuid) ?: return false
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ox.hasBackup() }
    }

    /** The local file and MIME type of a media message, for the built-in viewer. */
    fun mediaFile(uuid: String, messageUuid: String): Pair<java.io.File, String?>? {
        val service = service ?: return null
        val message = conversation(uuid)?.findMessageWithUuid(messageUuid) ?: return null
        val file = service.fileBackend.getFile(message)
        return if (file.exists()) file to message.mimeType else null
    }

    fun setDisplayName(accountUuid: String, name: String) {
        val service = service ?: return
        val account = account(accountUuid) ?: return
        account.setDisplayName(name.trim().ifEmpty { null })
        service.databaseBackend.updateAccount(account)
        service.publishDisplayName(account)
        bridge.invalidate()
    }

    fun setStatus(accountUuid: String, availability: im.conversations.android.xmpp.model.stanza.Presence.Availability, message: String) {
        val service = service ?: return
        val account = account(accountUuid) ?: return
        service.changeStatus(account, eu.siacs.conversations.entities.PresenceTemplate(availability, message.trim()), account.pgpSignature)
        bridge.invalidate()
    }

    fun publishAvatar(accountUuid: String, image: Uri) {
        val service = service ?: return
        val account = account(accountUuid) ?: return
        service.publishAvatar(
            account,
            image,
            true,
            object : eu.siacs.conversations.ui.interfaces.OnAvatarPublication {
                override fun onAvatarPublicationSucceeded() {
                    activity.runOnUiThread {
                        service.avatarService.clear(account)
                        toast(R.string.m3_avatar_updated)
                        bridge.invalidate()
                    }
                }

                override fun onAvatarPublicationFailed(res: Int) {
                    activity.runOnUiThread { toast(res) }
                }
            },
        )
    }

    /** Copies a received image or video into the shared Pictures / Movies collection. */
    fun saveToGallery(file: java.io.File, mime: String?) {
        val save = {
            val ok =
                runCatching {
                    val video = mime?.startsWith("video/") == true
                    val values =
                        android.content.ContentValues().apply {
                            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime ?: "image/jpeg")
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                val dir = if (video) android.os.Environment.DIRECTORY_MOVIES else android.os.Environment.DIRECTORY_PICTURES
                                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "$dir/Conversations")
                            }
                        }
                    val collection =
                        if (video) {
                            android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        } else {
                            android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        }
                    val resolver = activity.contentResolver
                    val target = resolver.insert(collection, values) ?: error("insert failed")
                    resolver.openOutputStream(target)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                        ?: error("open failed")
                }.isSuccess
            toast(if (ok) R.string.m3_saved_to_gallery else R.string.m3_save_failed)
        }
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            activity.withPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)) { save() }
        } else {
            save()
        }
    }

    // ---- XEP-0317 hats -------------------------------------------------------------------------

    /** Starts the group's "add hat" or "remove hat" command and returns its form. */
    suspend fun hatForm(uuid: String, add: Boolean): eu.siacs.conversations.m3.model.HatForm? {
        val conversation = conversation(uuid) ?: return null
        val connection = conversation.account.xmppConnection ?: return null
        val node = if (add) HATS_ADD else HATS_REMOVE
        val stage =
            runCatching {
                connection
                    .getManager(eu.siacs.conversations.xmpp.manager.AdHocCommandsManager::class.java)
                    .command(conversation.address.asBareJid(), node)
                    .await()
            }.getOrNull() as? eu.siacs.conversations.xmpp.manager.AdHocCommandsManager.Executing ?: return null
        val data = stage.data() ?: return null
        val fields = data.fields
        val jidField =
            fields.firstOrNull { it.type == im.conversations.android.xmpp.model.data.Field.Type.JID_SINGLE }?.fieldName ?: return null
        val listField = fields.firstOrNull { it.type == im.conversations.android.xmpp.model.data.Field.Type.LIST_SINGLE }?.fieldName
        val textFields = fields.filter { it.type == im.conversations.android.xmpp.model.data.Field.Type.TEXT_SINGLE }.mapNotNull { it.fieldName }
        val uriField = textFields.firstOrNull { it.contains("uri", ignoreCase = true) }
        val titleField = textFields.firstOrNull { it.contains("title", ignoreCase = true) }
        val hatField = listField ?: uriField ?: textFields.firstOrNull() ?: return null
        val options =
            fields.first { it.fieldName == hatField }
                .getExtensions(im.conversations.android.xmpp.model.data.Option::class.java)
                .mapNotNull { option ->
                    val value = option.findChildContent("value") ?: return@mapNotNull null
                    value to (option.getAttribute("label") ?: value)
                }
        return eu.siacs.conversations.m3.model.HatForm(
            stage.sessionId(),
            node,
            jidField,
            hatField,
            options,
            titleField = if (listField == null) titleField else null,
        )
    }

    /** Completes a hat form for [memberJid]; returns whether the group accepted it. */
    suspend fun submitHat(
        uuid: String,
        form: eu.siacs.conversations.m3.model.HatForm,
        memberJid: String,
        hat: String,
        title: String? = null,
    ): Boolean {
        val conversation = conversation(uuid) ?: return false
        val connection = conversation.account.xmppConnection ?: return false
        val ok =
            runCatching {
                connection
                    .getManager(eu.siacs.conversations.xmpp.manager.AdHocCommandsManager::class.java)
                    .command(
                        conversation.address.asBareJid(),
                        form.node,
                        im.conversations.android.xmpp.model.commands.Command.Action.COMPLETE,
                        form.sessionId,
                        buildMap<String, Any> {
                            put(form.jidField, memberJid)
                            put(form.hatField, hat)
                            if (form.titleField != null && title != null) put(form.titleField, title)
                        },
                    ).await()
            }.getOrNull() is eu.siacs.conversations.xmpp.manager.AdHocCommandsManager.Completed
        if (!ok) toast(R.string.m3_hat_failed)
        bridge.invalidate()
        return ok
    }

    // ---- profile (XEP-0054 + XEP-0292) ----------------------------------------------------------

    suspend fun fetchProfile(accountUuid: String, address: String? = null): eu.siacs.conversations.entities.ProfileCard? {
        val account = account(accountUuid) ?: return null
        val connection = account.xmppConnection ?: return null
        val jid = address?.let { runCatching { Jid.of(it) }.getOrNull() } ?: account.jid.asBareJid()
        return runCatching {
            connection.getManager(eu.siacs.conversations.xmpp.manager.VCardManager::class.java).fetchProfile(jid).await()
        }.getOrNull()
    }

    suspend fun publishProfile(accountUuid: String, card: eu.siacs.conversations.entities.ProfileCard): Boolean {
        val account = account(accountUuid) ?: return false
        val connection = account.xmppConnection ?: return false
        val ok =
            runCatching {
                connection.getManager(eu.siacs.conversations.xmpp.manager.VCardManager::class.java).publishProfile(card).await()
            }.isSuccess
        toast(if (ok) R.string.m3_profile_saved else R.string.m3_profile_save_failed)
        return ok
    }
}

/** Suspends until this Guava future completes, without kotlinx-coroutines-guava. */
private suspend fun <T> com.google.common.util.concurrent.ListenableFuture<T>.await(): T =
    kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
        Futures.addCallback(
            this,
            object : FutureCallback<T> {
                override fun onSuccess(result: T) = continuation.resumeWith(Result.success(result))

                override fun onFailure(t: Throwable) = continuation.resumeWith(Result.failure(t))
            },
            MoreExecutors.directExecutor(),
        )
        continuation.invokeOnCancellation { cancel(false) }
    }
