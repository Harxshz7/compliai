package com.example.api.officer;

/** A canned reason for raising a query or rejecting an application. */
public record ReasonTemplateResponse(String code, String label, String text) {
}
