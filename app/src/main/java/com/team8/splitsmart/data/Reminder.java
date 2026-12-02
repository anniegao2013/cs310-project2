package com.team8.splitsmart.data;

/** A payment reminder one group member sends to another. */
public class Reminder {
    public long reminderId;
    public long groupId;
    public long senderId;
    public long recipientId;
    public int amountCents;
    public String note;
    public boolean isRead;
    /** Server insertion timestamp. */
    public String createdAt;
    /** Set when marked read; null when unread. */
    public String readAt;
}
