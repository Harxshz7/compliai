package com.example.api.document;

/** Object storage rejected an operation or could not be reached. */
public class DocumentStorageException extends RuntimeException {

    public DocumentStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
