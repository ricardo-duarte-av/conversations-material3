package eu.siacs.conversations.m3.data

import eu.siacs.conversations.crypto.axolotl.FingerprintStatus
import eu.siacs.conversations.crypto.axolotl.XmppAxolotlSession
import eu.siacs.conversations.m3.model.DeviceKey
import eu.siacs.conversations.m3.model.KeyTrust
import eu.siacs.conversations.m3.model.KeysState
import eu.siacs.conversations.services.XmppConnectionService
import eu.siacs.conversations.utils.CryptoHelper
import eu.siacs.conversations.xmpp.Jid
import eu.siacs.conversations.xmpp.manager.Omemo2Manager
import eu.siacs.conversations.xmpp.manager.OxManager

/** Builds the keys and trust screen state. Reads the local stores only: no network. */
object KeysMapper {

    fun prettyOmemo(fingerprint: String): String = CryptoHelper.prettifyFingerprint(fingerprint.substring(2))

    /** OpenPGP fingerprints in groups of four, like the OMEMO ones. */
    fun prettyOx(fingerprint: String): String = fingerprint.uppercase().chunked(4).joinToString(" ")

    fun trustOf(status: FingerprintStatus): KeyTrust =
        when {
            status.isVerified -> KeyTrust.VERIFIED
            status.trust == FingerprintStatus.Trust.UNDECIDED -> KeyTrust.UNDECIDED
            status.isTrusted -> KeyTrust.TRUSTED
            else -> KeyTrust.UNTRUSTED
        }

    private fun device(session: XmppAxolotlSession) =
        DeviceKey(
            fingerprint = session.fingerprint,
            pretty = prettyOmemo(session.fingerprint),
            trust = trustOf(session.trust),
            active = session.trust.isActive,
        )

    fun keys(service: XmppConnectionService, accountUuid: String, address: String): KeysState? {
        val account = service.accounts.firstOrNull { it.uuid == accountUuid } ?: return null
        val jid = runCatching { Jid.of(address).asBareJid() }.getOrNull() ?: return null
        val self = jid == account.jid.asBareJid()
        val axolotl = account.axolotlService
        val sessions =
            when {
                axolotl == null -> emptyList()
                self -> axolotl.findOwnSessions()
                else -> account.roster.getContact(jid)?.let { axolotl.findSessionsForContact(it) }.orEmpty()
            }
        val devices =
            sessions
                .filter { !it.trust.isCompromised }
                .map(::device)
                .sortedWith(compareByDescending<DeviceKey> { it.active }.thenBy { it.trust.ordinal })
        val connection = account.xmppConnection
        val ox = connection?.getManager(OxManager::class.java)
        val oxFingerprint =
            runCatching { if (self) ox?.ownFingerprint else ox?.pinnedFingerprint(jid) }.getOrNull()
        return KeysState(
            accountUuid = accountUuid,
            address = jid.toString(),
            self = self,
            ownOmemo = if (self) axolotl?.ownFingerprint?.let(::prettyOmemo) else null,
            devices = devices,
            omemo2 = !self && connection?.getManager(Omemo2Manager::class.java)?.hasOmemo2(jid) == true,
            ox = oxFingerprint?.let(::prettyOx),
            oxChanged = if (self) null else ox?.changedFingerprint(jid)?.let(::prettyOx),
        )
    }
}
