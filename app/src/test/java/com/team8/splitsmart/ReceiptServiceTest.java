package com.team8.splitsmart;

import com.team8.splitsmart.data.Expense;
import com.team8.splitsmart.data.ExpenseRepository;
import com.team8.splitsmart.data.GroupRepository;
import com.team8.splitsmart.data.Receipt;
import com.team8.splitsmart.data.ReceiptRepository;
import com.team8.splitsmart.data.User;
import com.team8.splitsmart.expense.ReceiptService;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** ReceiptService: membership, uploader stamping, size/blank checks and delete permissions. */
public class ReceiptServiceTest {
    private static final long GROUP_ID = 10;
    private static final long EXPENSE_ID = 7;

    private static User user(long id, String name) {
        User user = new User();
        user.userId = id;
        user.name = name;
        return user;
    }

    private static Expense expense(long createdBy) {
        Expense expense = new Expense();
        expense.expenseId = EXPENSE_ID;
        expense.groupId = GROUP_ID;
        expense.createdBy = createdBy;
        expense.title = "Dinner";
        return expense;
    }

    /** Group repository with a fixed member list. */
    private static class FakeGroupRepository extends GroupRepository {
        final Set<Long> memberIds = new HashSet<>();

        FakeGroupRepository() {
            super(null);
        }

        @Override
        public boolean isMember(long groupId, long userId) {
            return groupId == GROUP_ID && memberIds.contains(userId);
        }
    }

    /** Expense repository that returns one fixed expense. */
    private static class FakeExpenseRepository extends ExpenseRepository {
        Expense expense;

        FakeExpenseRepository(Expense expense) {
            super(null);
            this.expense = expense;
        }

        @Override
        public Expense findById(long expenseId) {
            return expense != null && expense.expenseId == expenseId ? expense : null;
        }
    }

    /** In-memory receipt repository. */
    private static class FakeReceiptRepository extends ReceiptRepository {
        final List<Receipt> stored = new ArrayList<>();
        long nextId = 1;

        FakeReceiptRepository() {
            super(null);
        }

        @Override
        public Receipt save(Receipt receipt) {
            receipt.receiptId = nextId++;
            receipt.createdAt = "2026-12-01T12:00:00Z";
            stored.add(receipt);
            return receipt;
        }

        @Override
        public Receipt findById(long receiptId) {
            for (Receipt receipt : stored) {
                if (receipt.receiptId == receiptId) {
                    return receipt;
                }
            }
            return null;
        }

        @Override
        public List<Receipt> findByExpense(long expenseId) {
            List<Receipt> result = new ArrayList<>();
            for (Receipt receipt : stored) {
                if (receipt.expenseId == expenseId) {
                    result.add(receipt);
                }
            }
            return result;
        }

        @Override
        public void delete(long receiptId) {
            stored.removeIf(receipt -> receipt.receiptId == receiptId);
        }
    }

    private static Receipt receipt(long id, long uploadedBy) {
        Receipt receipt = new Receipt();
        receipt.receiptId = id;
        receipt.expenseId = EXPENSE_ID;
        receipt.fileName = "receipt.jpg";
        receipt.contentType = "image/jpeg";
        receipt.imageData = "abc";
        receipt.uploadedBy = uploadedBy;
        receipt.createdAt = "2026-12-01T12:00:00Z";
        return receipt;
    }

    private static ReceiptService service(FakeGroupRepository groups, FakeExpenseRepository expenses,
                                          FakeReceiptRepository receipts) {
        return new ReceiptService(receipts, expenses, groups);
    }

    @Test
    public void groupMembersCanViewReceiptsButOutsidersCannot() {
        User alice = user(1, "Alice");
        User bob = user(2, "Bob");
        User carol = user(3, "Carol");
        FakeGroupRepository groups = new FakeGroupRepository();
        groups.memberIds.add(alice.userId);
        groups.memberIds.add(bob.userId);
        FakeReceiptRepository receipts = new FakeReceiptRepository();
        receipts.stored.add(receipt(1, alice.userId));
        ReceiptService service = service(groups, new FakeExpenseRepository(expense(alice.userId)), receipts);

        assertEquals(1, service.getReceipts(EXPENSE_ID, alice).size());
        assertEquals(1, service.getReceipts(EXPENSE_ID, bob).size());
        assertEquals("Only group members can view receipts for this expense",
                assertThrows(ValidationException.class,
                        () -> service.getReceipts(EXPENSE_ID, carol)).getMessage());
        assertEquals("This expense no longer exists",
                assertThrows(ValidationException.class,
                        () -> service.getReceipts(999, alice)).getMessage());
    }

    @Test
    public void addingAReceiptRequiresTheCreatorAndValidImage() {
        User alice = user(1, "Alice");
        User bob = user(2, "Bob");
        FakeGroupRepository groups = new FakeGroupRepository();
        groups.memberIds.add(alice.userId);
        groups.memberIds.add(bob.userId);
        FakeReceiptRepository receipts = new FakeReceiptRepository();
        ReceiptService service = service(groups, new FakeExpenseRepository(expense(alice.userId)), receipts);

        assertEquals("Choose an image to attach",
                assertThrows(ValidationException.class,
                        () -> service.addReceipt(EXPENSE_ID, alice, "receipt.jpg", "image/jpeg", "  ")).getMessage());
        assertEquals("Only the person who created this expense can change it",
                assertThrows(ValidationException.class,
                        () -> service.addReceipt(EXPENSE_ID, bob, "receipt.jpg", "image/jpeg", "abc")).getMessage());
        assertEquals("This expense no longer exists",
                assertThrows(ValidationException.class,
                        () -> service.addReceipt(999, alice, "receipt.jpg", "image/jpeg", "abc")).getMessage());

        Receipt saved = service.addReceipt(EXPENSE_ID, alice, "  dinner.jpg  ", null, "abc");
        assertNotNull(saved);
        assertEquals(EXPENSE_ID, saved.expenseId);
        assertEquals(alice.userId, saved.uploadedBy);
        assertEquals("dinner.jpg", saved.fileName);
        assertEquals("image/jpeg", saved.contentType);
        assertEquals("abc", saved.imageData);
        assertEquals(1, receipts.stored.size());
    }

    @Test
    public void receiptsOverTheSizeLimitAreRejected() {
        User alice = user(1, "Alice");
        FakeGroupRepository groups = new FakeGroupRepository();
        groups.memberIds.add(alice.userId);
        ReceiptService service = service(groups, new FakeExpenseRepository(expense(alice.userId)),
                new FakeReceiptRepository());

        String tooLarge = "a".repeat(8 * 1024 * 1024 + 1);
        assertEquals("That receipt image is too large. Choose a smaller image.",
                assertThrows(ValidationException.class,
                        () -> service.addReceipt(EXPENSE_ID, alice, "big.jpg", "image/jpeg", tooLarge)).getMessage());
    }

    @Test
    public void onlyTheUploaderOrExpenseCreatorCanDeleteAReceipt() {
        User alice = user(1, "Alice");
        User bob = user(2, "Bob");
        User carol = user(3, "Carol");
        FakeGroupRepository groups = new FakeGroupRepository();
        groups.memberIds.add(alice.userId);
        groups.memberIds.add(bob.userId);
        groups.memberIds.add(carol.userId);
        FakeReceiptRepository receipts = new FakeReceiptRepository();
        receipts.stored.add(receipt(1, bob.userId));
        receipts.stored.add(receipt(2, alice.userId));
        Expense expense = expense(alice.userId);
        ReceiptService service = service(groups, new FakeExpenseRepository(expense), receipts);

        assertTrue(service.canDelete(expense, receipts.stored.get(0), alice));
        assertTrue(service.canDelete(expense, receipts.stored.get(0), bob));
        assertFalse(service.canDelete(expense, receipts.stored.get(0), carol));

        assertEquals("Only the person who uploaded this receipt or created the expense can delete it",
                assertThrows(ValidationException.class,
                        () -> service.deleteReceipt(1, carol)).getMessage());

        service.deleteReceipt(1, bob);
        assertEquals(1, receipts.stored.size());

        service.deleteReceipt(2, alice);
        assertEquals(0, receipts.stored.size());

        assertEquals("This receipt no longer exists",
                assertThrows(ValidationException.class,
                        () -> service.deleteReceipt(99, alice)).getMessage());
    }
}
