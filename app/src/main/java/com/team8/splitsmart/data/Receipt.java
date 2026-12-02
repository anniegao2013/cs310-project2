package com.team8.splitsmart.data;

/** A receipt image attached to an expense. The image is stored as a base64 JPEG in the database. */
public class Receipt {
    public long receiptId;
    public long expenseId;
    public String fileName;
    public String contentType;
    /** Base64-encoded image bytes. */
    public String imageData;
    public long uploadedBy;
    /** Server insertion timestamp. */
    public String createdAt;
}
