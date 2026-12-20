package com.example.api.review;

import java.util.Map;

/** Body of POST /documents/{id}/review. */
public record ReviewRequest(String action, Map<String, Object> fields, String comment) {
}
