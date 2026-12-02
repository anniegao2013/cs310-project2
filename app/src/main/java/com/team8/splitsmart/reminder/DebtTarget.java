package com.team8.splitsmart.reminder;

/** Someone who owes the logged-in user money in a particular group; the target of a new reminder. */
public class DebtTarget {
    public final long groupId;
    public final String groupName;
    public final long recipientId;
    public final String recipientName;
    public final int amountCents;

    public DebtTarget(long groupId, String groupName, long recipientId, String recipientName, int amountCents) {
        this.groupId = groupId;
        this.groupName = groupName;
        this.recipientId = recipientId;
        this.recipientName = recipientName;
        this.amountCents = amountCents;
    }
}
