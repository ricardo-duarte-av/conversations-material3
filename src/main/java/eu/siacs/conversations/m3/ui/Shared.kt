package eu.siacs.conversations.m3.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape

/** Shared-transition scope of the navigation host; null in previews and screenshot tests. */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** Animated scope of the current navigation entry; null in previews and screenshot tests. */
val LocalNavAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Keys for shared elements / container transforms between screens. */
object SharedKeys {
    fun chatContainer(uuid: String) = "chat-container-$uuid"

    fun chatAvatar(uuid: String) = "chat-avatar-$uuid"

    fun chatTitle(uuid: String) = "chat-title-$uuid"

    fun profileAvatar(address: String) = "profile-avatar-$address"

    fun fab(name: String) = "fab-$name"

    fun settingsItem(name: String) = "settings-$name"

    fun accountCard(uuid: String) = "account-$uuid"
}

/**
 * Material container transform: the element morphs its bounds (and clip shape) into the element
 * with the same [key] on the destination screen. Predictive back scrubs this transform.
 */
@Composable
fun Modifier.containerTransform(key: String, shape: Shape = RectangleShape): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalNavAnimatedScope.current ?: return this
    return with(shared) {
        this@containerTransform.sharedBounds(
            // a whole screen lives inside this container: during a back gesture Navigation 3 only moves the
            // screen layers, which an overlay-rendered container ignores, so let it shrink towards its card instead
            sharedContentState =
                rememberSharedContentState(
                    key,
                    SharedContentConfig(SharedTransitionScope.DeferredTransitionBehavior.SeekToTarget),
                ),
            animatedVisibilityScope = animated,
            enter = fadeIn(),
            exit = fadeOut(),
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

/** A shared element that keeps its content (e.g. an avatar) while flying between screens. */
@Composable
fun Modifier.sharedItem(key: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalNavAnimatedScope.current ?: return this
    return with(shared) {
        this@sharedItem.sharedElement(
            // during a back gesture the element is drawn in the overlay, away from the screen layers Navigation 3
            // moves: seek it towards where it lands (e.g. the avatar back into the chat header) with the gesture
            sharedContentState =
                rememberSharedContentState(
                    key,
                    SharedContentConfig(SharedTransitionScope.DeferredTransitionBehavior.SeekToTarget),
                ),
            animatedVisibilityScope = animated,
            boundsTransform = { _, _ -> spring(dampingRatio = 0.8f, stiffness = 380f) },
        )
    }
}

/** Keeps an element (e.g. a top bar) above the shared-transition overlay while animating. */
@Composable
fun Modifier.renderAboveTransitions(): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    return with(shared) { this@renderAboveTransitions.renderInSharedTransitionScopeOverlay(zIndexInOverlay = 1f) }
}
