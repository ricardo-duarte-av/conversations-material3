package eu.siacs.conversations.m3.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.siacs.conversations.entities.ListItem
import eu.siacs.conversations.m3.data.XmppBridge
import eu.siacs.conversations.m3.model.AvatarKey
import eu.siacs.conversations.xmpp.Jid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Resolves [AvatarKey]s to bitmaps. Tests and previews use [AvatarLoader.None]. */
interface AvatarLoader {
    fun cached(key: AvatarKey, sizePx: Int): ImageBitmap?

    suspend fun load(key: AvatarKey, sizePx: Int): ImageBitmap?

    object None : AvatarLoader {
        override fun cached(key: AvatarKey, sizePx: Int): ImageBitmap? = null

        override suspend fun load(key: AvatarKey, sizePx: Int): ImageBitmap? = null
    }
}

val LocalAvatarLoader = staticCompositionLocalOf<AvatarLoader> { AvatarLoader.None }

class ServiceAvatarLoader(private val bridge: XmppBridge) : AvatarLoader {

    private fun resolve(key: AvatarKey, sizePx: Int, cachedOnly: Boolean): Bitmap? {
        val service = bridge.service.value ?: return null
        val avatars = service.avatarService
        return try {
            when (key) {
                is AvatarKey.OfConversation ->
                    service.findConversationByUuid(key.uuid)?.let { avatars.get(it, sizePx, cachedOnly) }
                is AvatarKey.OfAccount ->
                    service.accounts.firstOrNull { it.uuid == key.uuid }?.let { avatars.get(it, sizePx, cachedOnly) }
                is AvatarKey.OfContact -> {
                    val account = service.accounts.firstOrNull { it.uuid == key.accountUuid }
                    val contact = account?.roster?.getContact(Jid.of(key.address))
                    contact?.let { avatars.get(it as ListItem, sizePx, cachedOnly) }
                }
                is AvatarKey.OfMessageSender -> {
                    val conversation = service.findConversationByUuid(key.conversationUuid)
                    val message = conversation?.findMessageWithUuid(key.messageUuid)
                    message?.let { avatars.get(it, sizePx, cachedOnly) }
                }
            }
        } catch (_: RuntimeException) {
            null
        }
    }

    override fun cached(key: AvatarKey, sizePx: Int): ImageBitmap? =
        resolve(key, sizePx, cachedOnly = true)?.asImageBitmap()

    override suspend fun load(key: AvatarKey, sizePx: Int): ImageBitmap? =
        withContext(Dispatchers.IO) { resolve(key, sizePx, cachedOnly = false)?.asImageBitmap() }
}

/**
 * An avatar. People are drawn as circles; group chats use an expressive "cookie" shape so they
 * are recognisable at a glance.
 */
@Composable
fun Avatar(
    key: AvatarKey?,
    name: String,
    color: Int,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    isGroup: Boolean = false,
    shape: Shape? = null,
) {
    val loader = LocalAvatarLoader.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val image by
        produceState(initialValue = key?.let { loader.cached(it, sizePx) }, key, sizePx) {
            if (key != null && value == null) value = loader.load(key, sizePx)
        }
    val resolvedShape = shape ?: if (isGroup) MaterialShapes.Cookie9Sided.toShape() else CircleShape
    Box(
        modifier = modifier.size(size).clip(resolvedShape),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        } else {
            Box(
                Modifier.size(size).background(if (color == 0) MaterialTheme.colorScheme.primaryContainer else Color(color)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initials(name),
                    color = if (color == 0) MaterialTheme.colorScheme.onPrimaryContainer else Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (size.value * 0.4f).sp,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

fun initials(name: String): String {
    val parts = name.trim().split(' ', '.', '@', '_', '-').filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}
