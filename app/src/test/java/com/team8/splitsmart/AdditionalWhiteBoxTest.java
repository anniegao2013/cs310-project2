package com.team8.splitsmart;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.team8.splitsmart.balance.BalanceCalculator;
import com.team8.splitsmart.balance.BalanceService;
import com.team8.splitsmart.balance.BalanceSummary;
import com.team8.splitsmart.balance.PairBalance;
import com.team8.splitsmart.dashboard.HistoryService;
import com.team8.splitsmart.dashboard.TransactionItem;
import com.team8.splitsmart.data.Category;
import com.team8.splitsmart.data.Expense;
import com.team8.splitsmart.data.ExpenseRepository;
import com.team8.splitsmart.data.ExpenseSplit;
import com.team8.splitsmart.data.GroupRepository;
import com.team8.splitsmart.data.Settlement;
import com.team8.splitsmart.data.SettlementRepository;
import com.team8.splitsmart.data.SplitMethod;
import com.team8.splitsmart.data.TransactionType;
import com.team8.splitsmart.data.User;
import com.team8.splitsmart.data.UserRepository;
import com.team8.splitsmart.expense.AmountValidator;
import com.team8.splitsmart.settlement.SettlementService;
import com.team8.splitsmart.split.SplitCalculator;
import com.team8.splitsmart.split.SplitResult;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * White-box tests WB-21 through WB-25 (author: Trent Kobielusz). Each test targets branches that the
 * JaCoCo report showed were never taken by the earlier unit tests.
 */
public class AdditionalWhiteBoxTest {
    private static final long GROUP = 1;
    private static final long ALICE = 1;
    private static final long BOB = 2;
    private static final long CAROL = 3;
    private static final long DAVE = 4;
    private static final long GHOST = 99;

    private static User user(long id, String name) {
        User user = new User();
        user.userId = id;
        user.name = name;
        return user;
    }

    private static PairBalance findPair(List<PairBalance> pairs, long otherUserId) {
        for (PairBalance pair : pairs) {
            if (pair.otherUserId == otherUserId) {
                return pair;
            }
        }
        throw new AssertionError("No pair for user " + otherUserId);
    }

    private static TransactionItem firstOfType(List<TransactionItem> items, TransactionType type) {
        for (TransactionItem item : items) {
            if (item.type == type) {
                return item;
            }
        }
        throw new AssertionError("No item of type " + type);
    }

    /** WB-21: the non-positive-total guard in SplitCalculator.preview and the null-split guard in verify. */
    @Test
    public void splitPreviewRejectsNonPositiveTotalAndVerifyRejectsNullSplit() {
        SplitCalculator calculator = new SplitCalculator();
        List<Long> participants = Arrays.asList(ALICE, BOB);
        Map<Long, String> inputs = new HashMap<>();
        inputs.put(ALICE, "5.00");
        inputs.put(BOB, "5.00");

        for (SplitMethod method : SplitMethod.values()) {
            for (int total : new int[]{0, -100}) {
                SplitResult result = calculator.preview(method, total, participants, inputs);
                assertFalse(result.valid);
                assertEquals("Enter a total amount greater than $0.00", result.errorMessage);
                assertTrue(result.sharesCents.isEmpty());
            }
        }

        SplitResult oneCent = calculator.preview(SplitMethod.EQUAL, 1, participants, new HashMap<>());
        assertTrue(oneCent.valid);

        assertFalse(calculator.verify(1000, null));
    }

    /** WB-22: BalanceService.getBalances excludes the requester's own row and lists inactive members at $0.00. */
    @Test
    public void balanceServiceExcludesSelfAndListsInactiveMembersAtZero() {
        Expense expense = new Expense();
        expense.expenseId = 1;
        expense.payerId = ALICE;
        expense.splits = Arrays.asList(
                new ExpenseSplit(ALICE, 450, null),
                new ExpenseSplit(BOB, 450, null));

        Settlement settlement = new Settlement();
        settlement.settlementId = 1;
        settlement.payerId = BOB;
        settlement.payeeId = ALICE;
        settlement.amountCents = 200;

        ExpenseRepository expenseRepo = new ExpenseRepository(null) {
            @Override
            public List<Expense> findByGroup(long groupId) {
                return Collections.singletonList(expense);
            }
        };
        SettlementRepository settlementRepo = new SettlementRepository(null) {
            @Override
            public List<Settlement> findByGroup(long groupId) {
                return Collections.singletonList(settlement);
            }
        };
        UserRepository userRepo = new UserRepository(null) {
            @Override
            public List<User> findByGroup(long groupId) {
                return Arrays.asList(user(ALICE, "Alice"), user(BOB, "Bob"), user(CAROL, "Carol"));
            }
        };
        BalanceService service = new BalanceService(expenseRepo, settlementRepo, userRepo, new BalanceCalculator());

        // Alice is still owed $9.00/2 - $2.00 = $2.50 by Bob; her own row must not appear.
        BalanceSummary aliceSummary = service.getBalances(GROUP, ALICE);
        assertEquals(2, aliceSummary.pairs.size());
        assertEquals(250, findPair(aliceSummary.pairs, BOB).netCents);
        assertEquals(0, findPair(aliceSummary.pairs, CAROL).netCents);
        assertEquals(250, aliceSummary.totalToReceiveCents);
        assertEquals(0, aliceSummary.totalToPayCents);

        // From Bob's side the same $2.50 is money he owes, and his own row must not appear.
        BalanceSummary bobSummary = service.getBalances(GROUP, BOB);
        assertEquals(2, bobSummary.pairs.size());
        assertEquals(-250, findPair(bobSummary.pairs, ALICE).netCents);
        assertEquals(0, findPair(bobSummary.pairs, CAROL).netCents);
        assertEquals(250, bobSummary.totalToPayCents);
        assertEquals(0, bobSummary.totalToReceiveCents);
    }

    /** WB-23: the missing-user fallback in HistoryService.nameOf labels a non-member "Unknown user". */
    @Test
    public void historyLabelsNonMemberUsersAsUnknownUser() {
        Expense expense = new Expense();
        expense.expenseId = 1;
        expense.title = "Dinner";
        expense.payerId = DAVE;
        expense.category = Category.OTHER;
        expense.splitMethod = SplitMethod.EQUAL;
        expense.createdDate = LocalDate.now();
        expense.splits = Arrays.asList(
                new ExpenseSplit(DAVE, 500, null),
                new ExpenseSplit(ALICE, 500, null));

        Settlement settlement = new Settlement();
        settlement.settlementId = 1;
        settlement.payerId = ALICE;
        settlement.payeeId = DAVE;
        settlement.amountCents = 200;
        settlement.date = LocalDate.now();

        ExpenseRepository expenseRepo = new ExpenseRepository(null) {
            @Override
            public List<Expense> findByGroup(long groupId) {
                return Collections.singletonList(expense);
            }
        };
        SettlementRepository settlementRepo = new SettlementRepository(null) {
            @Override
            public List<Settlement> findByGroup(long groupId) {
                return Collections.singletonList(settlement);
            }
        };
        UserRepository userRepo = new UserRepository(null) {
            @Override
            public List<User> findByGroup(long groupId) {
                return Collections.singletonList(user(ALICE, "Alice"));
            }
        };
        HistoryService history = new HistoryService(expenseRepo, settlementRepo, userRepo);

        List<TransactionItem> items = history.getHistory(GROUP);
        TransactionItem expenseItem = firstOfType(items, TransactionType.EXPENSE);
        assertEquals("Unknown user", expenseItem.payerName);
        assertEquals(Arrays.asList("Unknown user", "Alice"), expenseItem.involvedUserNames);
        assertTrue(expenseItem.sharesByName.containsKey("Unknown user"));
        assertTrue(expenseItem.sharesByName.containsKey("Alice"));

        TransactionItem settlementItem = firstOfType(items, TransactionType.SETTLEMENT);
        assertEquals("Alice", settlementItem.payerName);
        assertEquals("Alice", settlementItem.settledBy);
        assertEquals("Unknown user", settlementItem.payeeName);
        assertEquals(Arrays.asList("Alice", "Unknown user"), settlementItem.involvedUserNames);
    }

    /** WB-24: currentDebt skips non-matching members before matching, and the creator can delete a settlement. */
    @Test
    public void settlementDebtLookupSkipsOtherMembersAndCreatorCanDelete() {
        Expense expense = new Expense();
        expense.expenseId = 1;
        expense.payerId = ALICE;
        expense.splits = Arrays.asList(
                new ExpenseSplit(ALICE, 500, null),
                new ExpenseSplit(BOB, 500, null));

        ExpenseRepository expenseRepo = new ExpenseRepository(null) {
            @Override
            public List<Expense> findByGroup(long groupId) {
                return Collections.singletonList(expense);
            }
        };
        UserRepository userRepo = new UserRepository(null) {
            @Override
            public List<User> findByGroup(long groupId) {
                // Carol appears before Alice, so the debt lookup must skip her to find Alice's pair.
                return Arrays.asList(user(CAROL, "Carol"), user(ALICE, "Alice"));
            }
        };
        GroupRepository groupRepo = new GroupRepository(null) {
            @Override
            public boolean isMember(long groupId, long userId) {
                return userId == ALICE || userId == BOB || userId == CAROL || userId == GHOST;
            }
        };

        Settlement[] stored = new Settlement[1];
        List<Long> deletedIds = new ArrayList<>();
        SettlementRepository settlementRepo = new SettlementRepository(null) {
            @Override
            public List<Settlement> findByGroup(long groupId) {
                return Collections.emptyList();
            }

            @Override
            public Settlement save(Settlement settlement) {
                settlement.settlementId = 42;
                stored[0] = settlement;
                return settlement;
            }

            @Override
            public Settlement findById(long settlementId) {
                return stored[0] != null && stored[0].settlementId == settlementId ? stored[0] : null;
            }

            @Override
            public void delete(long settlementId) {
                deletedIds.add(settlementId);
            }
        };

        BalanceService balanceService = new BalanceService(expenseRepo, settlementRepo, userRepo,
                new BalanceCalculator());
        SettlementService service = new SettlementService(settlementRepo, groupRepo, new AmountValidator(),
                balanceService);
        User bob = user(BOB, "Bob");

        // A payment to a "member" with no user record has nothing to compare against.
        ValidationException noUserRecord = assertThrows(ValidationException.class,
                () -> service.recordSettlement(GROUP, bob, BOB, GHOST, "1.00", null));
        assertEquals("Nothing is owed between these members", noUserRecord.getMessage());

        // Bob owes Alice $5.00; one cent more is rejected and the exact amount is saved.
        ValidationException tooMuch = assertThrows(ValidationException.class,
                () -> service.recordSettlement(GROUP, bob, BOB, ALICE, "5.01", null));
        assertEquals("Amount cannot be more than the $5.00 owed", tooMuch.getMessage());
        service.recordSettlement(GROUP, bob, BOB, ALICE, "5.00", null);

        Settlement saved = stored[0];
        assertEquals(500, saved.amountCents);
        assertEquals(BOB, saved.createdBy);

        service.deleteSettlement(saved.settlementId, bob);
        assertEquals(Collections.singletonList(saved.settlementId), deletedIds);
    }

    /** WB-25: sorting falls back to creation time, then ID, for transactions sharing the same date. */
    @Test
    public void sameDayTransactionsSortByCreationTimeThenId() {
        TransactionItem a = transaction(1, "2024-01-10", null);
        TransactionItem b = transaction(2, "2024-01-10", "not-a-timestamp");
        TransactionItem c = transaction(3, "2024-01-10", "2024-01-10T10:00:00Z");
        TransactionItem d = transaction(4, "2024-01-10", "2024-01-10T12:00:00Z");
        TransactionItem e = transaction(5, "2024-01-05", "2024-06-01T00:00:00Z");

        List<TransactionItem> items = new ArrayList<>(Arrays.asList(a, c, e, b, d));
        items.sort(TransactionItem.NEWEST_FIRST);
        assertEquals(Arrays.asList(d, c, b, a, e), items);

        items.sort(TransactionItem.NEWEST_FIRST.reversed());
        assertEquals(Arrays.asList(e, a, b, c, d), items);
    }

    private static TransactionItem transaction(long id, String date, String createdAt) {
        TransactionItem item = new TransactionItem();
        item.id = id;
        item.date = LocalDate.parse(date);
        item.createdAt = createdAt;
        return item;
    }
}
