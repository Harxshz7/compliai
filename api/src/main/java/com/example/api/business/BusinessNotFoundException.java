package com.example.api.business;

import java.util.UUID;

/** The business does not exist, or belongs to another tenant. */
public class BusinessNotFoundException extends RuntimeException {

    public BusinessNotFoundException(UUID id) {
        super("No business with id " + id + " in this workspace.");
    }
}
