package io.github.c1589190.bma3.inbox.core;

/** Bounded summary of directly addressed messages in one item. */
public record InboxAttention(int directMentions, String latestSource, long latestSeq) {

    public static final InboxAttention EMPTY = new InboxAttention(0, "", 0);

    InboxAttention append(InboxEntry entry) {
        if (entry == null || entry.mentionSource().isEmpty() || entry.localSeq() <= 0) {
            return this;
        }
        return new InboxAttention(directMentions + 1, entry.mentionSource(), entry.localSeq());
    }
}
