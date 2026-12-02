package com.team8.splitsmart.expense;

import com.team8.splitsmart.ValidationException;
import com.team8.splitsmart.data.Expense;
import com.team8.splitsmart.data.ExpenseRepository;
import com.team8.splitsmart.data.GroupRepository;
import com.team8.splitsmart.data.Receipt;
import com.team8.splitsmart.data.ReceiptRepository;
import com.team8.splitsmart.data.User;

import java.util.List;

/** Validates and manages receipt images attached to expenses. */
public class ReceiptService {
    /** About 6 MB of image bytes once the base64 text is decoded. */
    static final int MAX_ENCODED_CHARS = 8 * 1024 * 1024;

    private final ReceiptRepository receiptRepo;
    private final ExpenseRepository expenseRepo;
    private final GroupRepository groupRepo;

    public ReceiptService(ReceiptRepository receiptRepo, ExpenseRepository expenseRepo,
                          GroupRepository groupRepo) {
        this.receiptRepo = receiptRepo;
        this.expenseRepo = expenseRepo;
        this.groupRepo = groupRepo;
    }

    /** Group members can view the receipts of a shared expense. */
    public List<Receipt> getReceipts(long expenseId, User requester) {
        Expense expense = requireExpense(expenseId);
        requireMember(expense, requester);
        return receiptRepo.findByExpense(expenseId);
    }

    /** Attaches an image to an expense. Only the expense's creator can change it. */
    public Receipt addReceipt(long expenseId, User uploader, String fileName, String contentType,
                              String imageData) {
        Expense expense = requireExpense(expenseId);
        requireMember(expense, uploader);
        requireCreator(expense, uploader);
        if (imageData == null || imageData.trim().isEmpty()) {
            throw new ValidationException("Choose an image to attach");
        }
        if (imageData.length() > MAX_ENCODED_CHARS) {
            throw new ValidationException("That receipt image is too large. Choose a smaller image.");
        }

        Receipt receipt = new Receipt();
        receipt.expenseId = expenseId;
        receipt.fileName = fileName == null || fileName.trim().isEmpty() ? "receipt.jpg" : fileName.trim();
        receipt.contentType = contentType == null || contentType.isEmpty() ? "image/jpeg" : contentType;
        receipt.imageData = imageData;
        receipt.uploadedBy = uploader.userId;
        return receiptRepo.save(receipt);
    }

    /** The uploader and the expense's creator can delete a receipt. */
    public void deleteReceipt(long receiptId, User requester) {
        Receipt receipt = receiptRepo.findById(receiptId);
        if (receipt == null) {
            throw new ValidationException("This receipt no longer exists");
        }
        Expense expense = requireExpense(receipt.expenseId);
        requireMember(expense, requester);
        if (!canDelete(expense, receipt, requester)) {
            throw new ValidationException("Only the person who uploaded this receipt or created the expense can delete it");
        }
        receiptRepo.delete(receiptId);
    }

    /** Whether the delete control should be shown for this receipt on this screen. */
    public boolean canDelete(Expense expense, Receipt receipt, User user) {
        if (expense == null || receipt == null || user == null) {
            return false;
        }
        return expense.createdBy == user.userId || receipt.uploadedBy == user.userId;
    }

    private Expense requireExpense(long expenseId) {
        Expense expense = expenseRepo.findById(expenseId);
        if (expense == null) {
            throw new ValidationException("This expense no longer exists");
        }
        return expense;
    }

    private void requireMember(Expense expense, User requester) {
        if (requester == null || !groupRepo.isMember(expense.groupId, requester.userId)) {
            throw new ValidationException("Only group members can view receipts for this expense");
        }
    }

    private static void requireCreator(Expense expense, User requester) {
        if (expense.createdBy != requester.userId) {
            throw new ValidationException("Only the person who created this expense can change it");
        }
    }
}
