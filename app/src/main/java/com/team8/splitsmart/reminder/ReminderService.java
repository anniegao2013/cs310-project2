package com.team8.splitsmart.reminder;

import com.team8.splitsmart.ValidationException;
import com.team8.splitsmart.balance.BalanceService;
import com.team8.splitsmart.balance.PairBalance;
import com.team8.splitsmart.data.Group;
import com.team8.splitsmart.data.GroupRepository;
import com.team8.splitsmart.data.Reminder;
import com.team8.splitsmart.data.ReminderRepository;
import com.team8.splitsmart.data.User;
import com.team8.splitsmart.data.UserRepository;

import java.util.ArrayList;
import java.util.List;

/** Sends reminders for outstanding balances and manages the recipient's reminder inbox. */
public class ReminderService {
    private final ReminderRepository reminderRepo;
    private final GroupRepository groupRepo;
    private final UserRepository userRepo;
    private final BalanceService balanceService;

    public ReminderService(ReminderRepository reminderRepo, GroupRepository groupRepo,
                           UserRepository userRepo, BalanceService balanceService) {
        this.reminderRepo = reminderRepo;
        this.groupRepo = groupRepo;
        this.userRepo = userRepo;
        this.balanceService = balanceService;
    }

    /**
     * Sends a reminder to a group member who currently owes the sender money. The amount is the
     * member's outstanding balance in that group, so it always matches the balance page.
     */
    public Reminder sendReminder(long groupId, long recipientId, User sender, String note) {
        if (sender == null) {
            throw new ValidationException("Log in to send a reminder");
        }
        if (sender.userId == recipientId) {
            throw new ValidationException("You cannot send a reminder to yourself");
        }
        if (!groupRepo.isMember(groupId, sender.userId)) {
            throw new ValidationException("Only group members can send reminders");
        }
        if (!groupRepo.isMember(groupId, recipientId)) {
            throw new ValidationException("That person is not a member of this group");
        }

        PairBalance owed = findDebt(groupId, sender.userId, recipientId);
        if (owed == null) {
            throw new ValidationException("That member does not owe you anything in this group");
        }

        Reminder reminder = new Reminder();
        reminder.groupId = groupId;
        reminder.senderId = sender.userId;
        reminder.recipientId = recipientId;
        reminder.amountCents = owed.netCents;
        reminder.note = note == null || note.trim().isEmpty() ? null : note.trim();
        reminder.isRead = false;
        return reminderRepo.save(reminder);
    }

    /** The logged-in user's received reminders, newest first, with sender and group names resolved. */
    public List<ReminderItem> getInbox(User recipient) {
        List<ReminderItem> items = new ArrayList<>();
        for (Reminder reminder : reminderRepo.findByRecipient(recipient.userId)) {
            User sender = userRepo.findById(reminder.senderId);
            Group group = groupRepo.findById(reminder.groupId);
            items.add(new ReminderItem(reminder,
                    sender != null ? sender.name : "Unknown user",
                    group != null ? group.name : "Unknown group"));
        }
        return items;
    }

    /** Only the recipient can change a reminder's read state. */
    public Reminder setRead(long reminderId, User recipient, boolean read) {
        Reminder reminder = reminderRepo.findById(reminderId);
        if (reminder == null) {
            throw new ValidationException("This reminder no longer exists");
        }
        if (reminder.recipientId != recipient.userId) {
            throw new ValidationException("Only the person who received this reminder can change it");
        }
        return reminderRepo.setRead(reminderId, read);
    }

    /** Everyone who owes the sender money, across all of the sender's groups. */
    public List<DebtTarget> getDebtors(User sender) {
        List<DebtTarget> targets = new ArrayList<>();
        for (Group group : groupRepo.findGroupsForUser(sender.userId)) {
            for (PairBalance pair : balanceService.getBalances(group.groupId, sender.userId).pairs) {
                if (pair.netCents > 0) {
                    targets.add(new DebtTarget(group.groupId, group.name, pair.otherUserId,
                            pair.otherUserName, pair.netCents));
                }
            }
        }
        return targets;
    }

    private PairBalance findDebt(long groupId, long senderId, long recipientId) {
        for (PairBalance pair : balanceService.getBalances(groupId, senderId).pairs) {
            if (pair.otherUserId == recipientId) {
                return pair.netCents > 0 ? pair : null;
            }
        }
        return null;
    }
}
