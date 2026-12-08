package com.example.api.business;

import java.util.Map;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A business profile as the onboarding wizard saves it. Only the name is
 * required while the profile is a draft; the remaining fields are validated as
 * they arrive, and {@code complete} asks the server to check the whole profile
 * before marking it active.
 */
public record BusinessRequest(
        @NotBlank(message = "Business name is required")
        @Size(min = 2, max = 160, message = "Business name must be 2-160 characters")
        String name,

        @Size(max = 60) String legalType,
        @Size(max = 60) String sector,

        @Min(value = 0, message = "Employee count cannot be negative")
        @Max(value = 10_000_000, message = "Employee count is too large")
        Integer employeeCount,

        @Size(max = 40) String turnoverRange,
        @Size(max = 60) String state,
        @Size(max = 80) String district,
        @Size(max = 20) String gstin,
        @Size(max = 10) String pan,
        @Size(max = 24) String udyamNo,

        @Min(value = 1, message = "Step must be between 1 and 5")
        @Max(value = 5, message = "Step must be between 1 and 5")
        Integer onboardingStep,

        boolean complete) {

    /** Field-keyed errors from service-level checks, or an empty map. */
    public Map<String, String> noErrors() {
        return Map.of();
    }
}
