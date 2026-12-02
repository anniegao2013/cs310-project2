package com.team8.splitsmart.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class ReminderRepository {
    private static final String TABLE = "reminders";

    private final SplitSmartDatabase db;

    public ReminderRepository(SplitSmartDatabase db) {
        this.db = db;
    }

    public Reminder save(Reminder reminder) {
        JsonObject row = new JsonObject();
        row.addProperty("group_id", reminder.groupId);
        row.addProperty("sender_id", reminder.senderId);
        row.addProperty("recipient_id", reminder.recipientId);
        row.addProperty("amount_cents", reminder.amountCents);
        row.addProperty("note", reminder.note);
        row.addProperty("is_read", reminder.isRead);
        JsonArray rows = db.insert(TABLE, row);
        return rows.size() == 0 ? null : db.gson().fromJson(rows.get(0), Reminder.class);
    }

    public Reminder findById(long reminderId) {
        List<Reminder> rows = toList(db.select(TABLE, "reminder_id", "eq." + reminderId));
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** Reminders received by a user, newest first. */
    public List<Reminder> findByRecipient(long recipientId) {
        return toList(db.select(TABLE,
                "recipient_id", "eq." + recipientId,
                "order", "created_at.desc,reminder_id.desc"));
    }

    /** Marks a reminder read or unread and returns the updated row. */
    public Reminder setRead(long reminderId, boolean read) {
        JsonObject changes = new JsonObject();
        changes.addProperty("is_read", read);
        if (read) {
            changes.addProperty("read_at", Instant.now().toString());
        } else {
            changes.add("read_at", JsonNull.INSTANCE);
        }
        JsonArray rows = db.update(TABLE, changes, "reminder_id", "eq." + reminderId);
        return rows.size() == 0 ? null : db.gson().fromJson(rows.get(0), Reminder.class);
    }

    private List<Reminder> toList(JsonArray rows) {
        List<Reminder> reminders = new ArrayList<>();
        for (JsonElement row : rows) {
            reminders.add(db.gson().fromJson(row, Reminder.class));
        }
        return reminders;
    }
}
