package eu.siacs.conversations.m3;

import eu.siacs.conversations.entities.Account;
import eu.siacs.conversations.entities.Conversation;
import eu.siacs.conversations.services.XmppConnectionService;
import eu.siacs.conversations.xmpp.Jid;
import eu.siacs.conversations.xmpp.manager.BookmarkManager;
import im.conversations.android.model.Bookmark;
import im.conversations.android.model.ImmutableBookmark;

/**
 * Helpers for the Kotlin UI layer that need annotation-processor generated classes (Immutables),
 * which Kotlin cannot see at compile time because javac runs after kotlinc.
 */
public final class JavaInterop {

    private JavaInterop() {}

    /** Joins (and bookmarks) a group chat, returning its conversation. */
    public static Conversation joinChannel(
            final XmppConnectionService service, final Account account, final Jid address) {
        final Jid bare = address.asBareJid();
        final var existing =
                account.getXmppConnection().getManager(BookmarkManager.class).getBookmark(bare);
        if (existing == null) {
            final String nick = Bookmark.nickOfAddress(account, bare);
            final var bookmark =
                    ImmutableBookmark.builder()
                            .account(account)
                            .address(bare)
                            .nick(nick)
                            .isAutoJoin(true)
                            .build();
            service.createBookmark(account, bookmark);
        }
        return service.findOrCreateConversation(account, bare, true, true, true);
    }
}
