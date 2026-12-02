package com.team8.splitsmart.ui;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.team8.splitsmart.Money;
import com.team8.splitsmart.R;
import com.team8.splitsmart.SplitSmartApp;
import com.team8.splitsmart.data.Expense;
import com.team8.splitsmart.data.Receipt;
import com.team8.splitsmart.data.User;
import com.team8.splitsmart.expense.ExpenseService;
import com.team8.splitsmart.expense.ReceiptImage;
import com.team8.splitsmart.expense.ReceiptService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Shows every receipt attached to an expense; group members can open and, where allowed, delete them. */
public class ReceiptsActivity extends AppCompatActivity {
    public static final String EXTRA_EXPENSE_ID = "expenseId";

    private ExpenseService expenseService;
    private ReceiptService receiptService;
    private User user;
    private long expenseId;

    private Expense expense;
    private final List<Receipt> receipts = new ArrayList<>();
    private final Map<Long, Bitmap> images = new HashMap<>();

    private View content;
    private View progress;
    private TextView expenseTitle;
    private TextView expenseMeta;
    private TextView noReceiptsText;
    private LinearLayout receiptsRows;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        user = Screens.requireUser(this);
        if (user == null) {
            return;
        }
        setContentView(R.layout.activity_receipts);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        setTitle(R.string.receipts);

        SplitSmartApp app = SplitSmartApp.get();
        expenseService = app.expenses();
        receiptService = app.receipts();
        expenseId = getIntent().getLongExtra(EXTRA_EXPENSE_ID, 0);

        content = findViewById(R.id.content);
        progress = findViewById(R.id.progress);
        expenseTitle = findViewById(R.id.expenseTitle);
        expenseMeta = findViewById(R.id.expenseMeta);
        noReceiptsText = findViewById(R.id.noReceiptsText);
        receiptsRows = findViewById(R.id.receiptsRows);
        load();
    }

    private void load() {
        progress.setVisibility(View.VISIBLE);
        UiAsync.run(this, () -> {
            PageData data = new PageData();
            data.expense = expenseService.getExpense(expenseId);
            data.receipts = receiptService.getReceipts(expenseId, user);
            for (Receipt receipt : data.receipts) {
                data.images.put(receipt.receiptId, ReceiptImage.decode(receipt.imageData));
            }
            return data;
        }, data -> {
            progress.setVisibility(View.GONE);
            content.setVisibility(View.VISIBLE);
            expense = data.expense;
            receipts.clear();
            receipts.addAll(data.receipts);
            images.clear();
            images.putAll(data.images);
            showReceipts();
        }, message -> {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            finish();
        });
    }

    private void showReceipts() {
        expenseTitle.setText(expense.title);
        expenseMeta.setText("Expense · " + Money.format(expense.amountCents) + " · " + expense.createdDate);
        getSupportActionBar().setSubtitle(expense.title);
        receiptsRows.removeAllViews();
        noReceiptsText.setVisibility(receipts.isEmpty() ? View.VISIBLE : View.GONE);

        for (Receipt receipt : receipts) {
            View row = LayoutInflater.from(this).inflate(R.layout.item_receipt, receiptsRows, false);
            ImageView image = row.findViewById(R.id.receiptImage);
            TextView name = row.findViewById(R.id.receiptName);
            TextView meta = row.findViewById(R.id.receiptMeta);
            View deleteButton = row.findViewById(R.id.deleteReceiptButton);

            Bitmap bitmap = images.get(receipt.receiptId);
            if (bitmap != null) {
                image.setImageBitmap(bitmap);
            }
            image.setOnClickListener(v -> showFullImage(receipt));
            name.setText(receipt.fileName);
            String when = dateOf(receipt.createdAt);
            String uploader = receipt.uploadedBy == user.userId
                    ? getString(R.string.uploaded_by_you)
                    : "Uploaded";
            meta.setText(uploader + (when.isEmpty() ? "" : " · " + when));

            boolean canDelete = receiptService.canDelete(expense, receipt, user);
            deleteButton.setVisibility(canDelete ? View.VISIBLE : View.GONE);
            deleteButton.setOnClickListener(v -> confirmDelete(receipt));
            receiptsRows.addView(row);
        }
    }

    private void showFullImage(Receipt receipt) {
        Bitmap bitmap = images.get(receipt.receiptId);
        if (bitmap == null) {
            UiAsync.showError(this, "That receipt image could not be opened");
            return;
        }
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_receipt_image, null);
        ((ImageView) view.findViewById(R.id.fullImage)).setImageBitmap(bitmap);

        boolean canDelete = receiptService.canDelete(expense, receipt, user);
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle(receipt.fileName)
                .setView(view)
                .setPositiveButton(R.string.close, null);
        if (canDelete) {
            builder.setNegativeButton(R.string.delete, null);
        }
        AlertDialog dialog = builder.create();
        dialog.show();
        if (canDelete) {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> {
                dialog.dismiss();
                confirmDelete(receipt);
            });
        }
    }

    private void confirmDelete(Receipt receipt) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_receipt)
                .setMessage("\"" + receipt.fileName + "\" will be removed from this expense and no longer "
                        + "be visible to the group.")
                .setPositiveButton(R.string.delete, (dialog, which) -> UiAsync.run(this, () -> {
                    receiptService.deleteReceipt(receipt.receiptId, user);
                    return true;
                }, ok -> {
                    UiAsync.showError(this, "Receipt deleted");
                    load();
                }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static String dateOf(String createdAt) {
        if (createdAt == null || createdAt.isEmpty()) {
            return "";
        }
        int separator = createdAt.indexOf('T');
        return separator > 0 ? createdAt.substring(0, separator) : createdAt;
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private static class PageData {
        Expense expense;
        List<Receipt> receipts;
        final Map<Long, Bitmap> images = new HashMap<>();
    }
}
