package com.team8.splitsmart.reminder;

import com.team8.splitsmart.data.Reminder;

/** A received reminder with the sender and group names already resolved for display. */
public class ReminderItem {
    public final Reminder reminder;
    public final String senderName;
    public final String groupName;

    public ReminderItem(Reminder reminder, String senderName, String groupName) {
        this.reminder = reminder;
        this.senderName = senderName;
        this.groupName = groupName;
    }
}
