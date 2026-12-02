package com.team8.splitsmart;

import com.team8.splitsmart.balance.BalanceService;
import com.team8.splitsmart.balance.BalanceSummary;
import com.team8.splitsmart.balance.PairBalance;
import com.team8.splitsmart.data.Group;
import com.team8.splitsmart.data.GroupRepository;
import com.team8.splitsmart.data.Reminder;
import com.team8.splitsmart.data.ReminderRepository;
import com.team8.splitsmart.data.User;
import com.team8.splitsmart.data.UserRepository;
import com.team8.splitsmart.reminder.DebtTarget;
import com.team8.splitsmart.reminder.ReminderItem;
import com.team8.splitsmart.reminder.ReminderService;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** ReminderService: membership, outstanding-balance amounts, inbox resolution and read state. */
public class ReminderServiceTest {
    private static final long GROUP = 10;
    private static final long OTHER_GROUP = 20;

    private static User user(long id, String name) {
        User user = new User();
        user.userId = id;
        user.name = name;
        return user;
    }

    private static Group group(long id, String name) {
        Group group = new Group();
        group.groupId = id;
        group.name = name;
        return group;
    }

    private static Reminder reminder(long id, long senderId, long recipientId, String note) {
        Reminder reminder = new Reminder();
        reminder.reminderId = id;
        reminder.groupId = GROUP;
        reminder.senderId = senderId;
        reminder.recipientId = recipientId;
        reminder.amountCents = 2500;
        reminder.note = note;
        reminder.createdAt = "2026-12-01T12:00:00Z";
        return reminder;
    }

    /** Group repository with a fixed member list and in-memory groups. */
    private static class FakeGroupRepository extends GroupRepository {
        final Set<Long> memberIds = new HashSet<>();
        final Map<Long, Group> groups = new java.util.LinkedHashMap<>();

        FakeGroupRepository() {
            super(null);
        }

        @Override
        public boolean isMember(long groupId, long userId) {
            return groups.containsKey(groupId) && memberIds.contains(userId);
        }

        @Override
        public Group findById(long groupId) {
            return groups.get(groupId);
        }

        @Override
        public List<Group> findGroupsForUser(long userId) {
            return new ArrayList<>(groups.values());
        }
    }

    /** User repository backed by a map. */
    private static class FakeUserRepository extends UserRepository {
        final Map<Long, User> users = new HashMap<>();

        FakeUserRepository() {
            super(null);
        }

        @Override
        public User findById(long userId) {
            return users.get(userId);
        }
    }

    /** Balance service returning canned pairs per group and logged-in user. */
    private static class FakeBalanceService extends BalanceService {
        private final Map<String, List<PairBalance>> pairs = new HashMap<>();

        FakeBalanceService() {
            super(null, null, null, null);
        }

        void put(long groupId, long userId, List<PairBalance> groupPairs) {
            pairs.put(groupId + ":" + userId, groupPairs);
        }

        @Override
        public BalanceSummary getBalances(long groupId, long userId) {
            List<PairBalance> result = pairs.getOrDefault(groupId + ":" + userId, new ArrayList<>());
            int toPay = 0;
            int toReceive = 0;
            for (PairBalance pair : result) {
                if (pair.netCents < 0) {
                    toPay -= pair.netCents;
                } else {
                    toReceive += pair.netCents;
                }
            }
            return new BalanceSummary(toPay, toReceive, result);
        }
    }

    /** In-memory reminder repository. */
    private static class FakeReminderRepository extends ReminderRepository {
        final List<Reminder> stored = new ArrayList<>();
        long nextId = 1;

        FakeReminderRepository() {
            super(null);
        }

        @Override
        public Reminder save(Reminder reminder) {
            reminder.reminderId = nextId++;
            reminder.createdAt = "2026-12-01T12:00:00Z";
            stored.add(reminder);
            return reminder;
        }

        @Override
        public Reminder findById(long reminderId) {
            for (Reminder reminder : stored) {
                if (reminder.reminderId == reminderId) {
                    return reminder;
                }
            }
            return null;
        }

        @Override
        public List<Reminder> findByRecipient(long recipientId) {
            List<Reminder> result = new ArrayList<>();
            for (Reminder reminder : stored) {
                if (reminder.recipientId == recipientId) {
                    result.add(reminder);
                }
            }
            return result;
        }

        @Override
        public Reminder setRead(long reminderId, boolean read) {
            Reminder reminder = findById(reminderId);
            if (reminder == null) {
                return null;
            }
            reminder.isRead = read;
            reminder.readAt = read ? "2026-12-01T13:00:00Z" : null;
            return reminder;
        }
    }

    private static ReminderService service(FakeReminderRepository reminders, FakeGroupRepository groups,
                                           FakeUserRepository users, FakeBalanceService balances) {
        return new ReminderService(reminders, groups, users, balances);
    }

    @Test
    public void sendingRequiresMembershipAndAnOutstandingBalance() {
        User alice = user(1, "Alice");
        User bob = user(2, "Bob");
        User carol = user(3, "Carol");
        User dave = user(4, "Dave");

        FakeGroupRepository groups = new FakeGroupRepository();
        groups.groups.put(GROUP, group(GROUP, "Roadtrip"));
        groups.memberIds.add(alice.userId);
        groups.memberIds.add(bob.userId);
        groups.memberIds.add(carol.userId);

        FakeUserRepository users = new FakeUserRepository();
        users.users.put(alice.userId, alice);
        users.users.put(bob.userId, bob);
        users.users.put(carol.userId, carol);

        FakeBalanceService balances = new FakeBalanceService();
        balances.put(GROUP, alice.userId, Arrays.asList(
                new PairBalance(bob.userId, "Bob", 2500),
                new PairBalance(carol.userId, "Carol", 0)));

        FakeReminderRepository reminders = new FakeReminderRepository();
        ReminderService service = service(reminders, groups, users, balances);

        Reminder sent = service.sendReminder(GROUP, bob.userId, alice, "  dinner  ");
        assertEquals(2500, sent.amountCents);
        assertEquals("dinner", sent.note);
        assertFalse(sent.isRead);
        assertEquals(1, reminders.stored.size());

        assertEquals("That member does not owe you anything in this group",
                assertThrows(ValidationException.class,
                        () -> service.sendReminder(GROUP, carol.userId, alice, null)).getMessage());
        assertEquals("You cannot send a reminder to yourself",
                assertThrows(ValidationException.class,
                        () -> service.sendReminder(GROUP, alice.userId, alice, null)).getMessage());
        assertEquals("Only group members can send reminders",
                assertThrows(ValidationException.class,
                        () -> service.sendReminder(GROUP, bob.userId, dave, null)).getMessage());
        assertEquals("That person is not a member of this group",
                assertThrows(ValidationException.class,
                        () -> service.sendReminder(GROUP, dave.userId, alice, null)).getMessage());
        assertEquals("Log in to send a reminder",
                assertThrows(ValidationException.class,
                        () -> service.sendReminder(GROUP, bob.userId, null, null)).getMessage());
    }

    @Test
    public void inboxResolvesNamesAndFallsBackForMissingRows() {
        User alice = user(1, "Alice");
        User bob = user(2, "Bob");

        FakeGroupRepository groups = new FakeGroupRepository();
        groups.groups.put(GROUP, group(GROUP, "Roadtrip"));
        FakeUserRepository users = new FakeUserRepository();
        users.users.put(alice.userId, alice);

        Reminder known = reminder(1, alice.userId, bob.userId, "Please pay");
        Reminder unknownSender = reminder(2, 99, bob.userId, null);
        Reminder unknownGroup = reminder(3, alice.userId, bob.userId, null);
        unknownGroup.groupId = 999;

        FakeReminderRepository reminders = new FakeReminderRepository();
        reminders.stored.add(known);
        reminders.stored.add(unknownSender);
        reminders.stored.add(unknownGroup);
        ReminderService service = service(reminders, groups, users, new FakeBalanceService());

        List<ReminderItem> inbox = service.getInbox(bob);
        assertEquals(3, inbox.size());
        assertEquals("Alice", inbox.get(0).senderName);
        assertEquals("Roadtrip", inbox.get(0).groupName);
        assertEquals("Please pay", inbox.get(0).reminder.note);
        assertEquals("Unknown user", inbox.get(1).senderName);
        assertEquals("Unknown group", inbox.get(2).groupName);
    }

    @Test
    public void onlyTheRecipientCanMarkAReminderReadOrUnread() {
        User alice = user(1, "Alice");
        User bob = user(2, "Bob");

        FakeReminderRepository reminders = new FakeReminderRepository();
        reminders.stored.add(reminder(1, alice.userId, bob.userId, null));
        ReminderService service = service(reminders, new FakeGroupRepository(),
                new FakeUserRepository(), new FakeBalanceService());

        Reminder read = service.setRead(1, bob, true);
        assertTrue(read.isRead);
        assertNotNull(read.readAt);

        Reminder unread = service.setRead(1, bob, false);
        assertFalse(unread.isRead);
        assertNull(unread.readAt);

        assertEquals("Only the person who received this reminder can change it",
                assertThrows(ValidationException.class,
                        () -> service.setRead(1, alice, true)).getMessage());
        assertEquals("This reminder no longer exists",
                assertThrows(ValidationException.class,
                        () -> service.setRead(99, bob, true)).getMessage());
    }

    @Test
    public void debtorsListOnlyPeopleWhoOweTheSenderAcrossGroups() {
        User alice = user(1, "Alice");
        User bob = user(2, "Bob");
        User carol = user(3, "Carol");
        User dave = user(4, "Dave");

        FakeGroupRepository groups = new FakeGroupRepository();
        groups.groups.put(GROUP, group(GROUP, "Roadtrip"));
        groups.groups.put(OTHER_GROUP, group(OTHER_GROUP, "Apartment"));

        FakeBalanceService balances = new FakeBalanceService();
        balances.put(GROUP, alice.userId, Arrays.asList(
                new PairBalance(bob.userId, "Bob", 2500),
                new PairBalance(carol.userId, "Carol", -700)));
        balances.put(OTHER_GROUP, alice.userId, Arrays.asList(
                new PairBalance(dave.userId, "Dave", 1200),
                new PairBalance(bob.userId, "Bob", 0)));

        ReminderService service = service(new FakeReminderRepository(), groups,
                new FakeUserRepository(), balances);

        List<DebtTarget> targets = service.getDebtors(alice);
        assertEquals(2, targets.size());
        assertEquals("Bob", targets.get(0).recipientName);
        assertEquals("Roadtrip", targets.get(0).groupName);
        assertEquals(2500, targets.get(0).amountCents);
        assertEquals("Dave", targets.get(1).recipientName);
        assertEquals("Apartment", targets.get(1).groupName);
        assertEquals(1200, targets.get(1).amountCents);
    }
}
