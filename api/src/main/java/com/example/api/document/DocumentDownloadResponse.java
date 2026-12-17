package com.example.api.document;

import java.time.Instant;

/** A short-lived signed URL for downloading a document. */
public record DocumentDownloadResponse(
        String url,
        Instant expiresAt,
        long expiresInSeconds,
        String filename,
        String mime) {
}
