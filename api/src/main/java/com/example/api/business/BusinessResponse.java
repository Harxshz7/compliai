package com.example.api.business;

import java.time.Instant;
import java.util.UUID;

/**
 * A business profile as the wizard and the businesses list read it.
 */
public record BusinessResponse(
        UUID id,
        String name,
        String legalType,
        String sector,
        Integer employeeCount,
        String turnoverRange,
        String state,
        String district,
        String gstin,
        String pan,
        String udyamNo,
        String status,
        Integer onboardingStep,
        Instant createdAt,
        Instant updatedAt) {

    public static BusinessResponse from(Business business) {
        return new BusinessResponse(
                business.getId(),
                business.getName(),
                business.getLegalType(),
                business.getSector(),
                business.getEmployeeCount(),
                business.getTurnoverRange(),
                business.getState(),
                business.getDistrict(),
                business.getGstin(),
                business.getPan(),
                business.getUdyamNo(),
                business.getStatus(),
                business.getOnboardingStep(),
                business.getCreatedAt(),
                business.getUpdatedAt());
    }
}
