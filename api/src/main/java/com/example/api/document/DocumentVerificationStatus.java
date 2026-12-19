package com.example.api.document;

/** Values allowed by documents_verification_status_check. */
public final class DocumentVerificationStatus {

    public static final String PENDING = "PENDING";
    public static final String PROCESSING = "PROCESSING";
    public static final String VERIFIED = "VERIFIED";
    public static final String NEEDS_REVIEW = "NEEDS_REVIEW";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";

    private DocumentVerificationStatus() {
    }
}
