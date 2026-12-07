package com.example.api.business;

import java.time.Instant;
import java.util.UUID;

/**
 * A business as listed to the owning tenant.
 */
public record BusinessResponse(
        UUID id,
        String name,
        String legalType,
        String sector,
        Integer employeeCount,
        String state,
        String district,
        Instant createdAt) {

    public static BusinessResponse from(Business business) {
        return new BusinessResponse(
                business.getId(),
                business.getName(),
                business.getLegalType(),
                business.getSector(),
                business.getEmployeeCount(),
                business.getState(),
                business.getDistrict(),
                business.getCreatedAt());
    }
}
