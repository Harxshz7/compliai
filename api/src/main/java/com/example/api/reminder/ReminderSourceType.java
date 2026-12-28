package com.example.api.reminder;

/** Where a reminder comes from: a rule due date or a document expiry. */
public final class ReminderSourceType {

    public static final String RULE_DUE = "RULE_DUE";
    public static final String DOCUMENT_EXPIRY = "DOCUMENT_EXPIRY";

    private ReminderSourceType() {
    }
}
