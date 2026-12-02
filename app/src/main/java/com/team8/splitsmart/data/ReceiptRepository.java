package com.team8.splitsmart.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

public class ReceiptRepository {
    private static final String TABLE = "receipts";

    private final SplitSmartDatabase db;

    public ReceiptRepository(SplitSmartDatabase db) {
        this.db = db;
    }

    /** Inserts a receipt and returns the stored row (including its server-assigned ID and timestamp). */
    public Receipt save(Receipt receipt) {
        JsonObject row = new JsonObject();
        row.addProperty("expense_id", receipt.expenseId);
        row.addProperty("file_name", receipt.fileName);
        row.addProperty("content_type", receipt.contentType);
        row.addProperty("image_data", receipt.imageData);
        row.addProperty("uploaded_by", receipt.uploadedBy);
        JsonArray rows = db.insert(TABLE, row);
        return rows.size() == 0 ? null : db.gson().fromJson(rows.get(0), Receipt.class);
    }

    public Receipt findById(long receiptId) {
        List<Receipt> rows = toList(db.select(TABLE, "receipt_id", "eq." + receiptId));
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** All receipts for an expense, oldest first. */
    public List<Receipt> findByExpense(long expenseId) {
        return toList(db.select(TABLE,
                "expense_id", "eq." + expenseId,
                "order", "created_at.asc,receipt_id.asc"));
    }

    public void delete(long receiptId) {
        db.delete(TABLE, "receipt_id", "eq." + receiptId);
    }

    private List<Receipt> toList(JsonArray rows) {
        List<Receipt> receipts = new ArrayList<>();
        for (JsonElement row : rows) {
            receipts.add(db.gson().fromJson(row, Receipt.class));
        }
        return receipts;
    }
}
