package com.example.api.business;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BusinessRepository extends JpaRepository<Business, UUID> {

    List<Business> findByTenantId(UUID tenantId);
}
