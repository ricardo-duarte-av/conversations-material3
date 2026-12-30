package eu.siacs.conversations.m3

import eu.siacs.conversations.ui.ConversationsActivity

/**
 * One conversation in a notification bubble (Android Conversations API). The same Material 3 UI as
 * [MainActivity], starting at that chat; back from it closes the bubble.
 */
class BubbleActivity : MainActivity() {
    override val bubbleConversation: String?
        get() = intent?.getStringExtra(ConversationsActivity.EXTRA_CONVERSATION)
}
