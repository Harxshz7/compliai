package com.example.api.business;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.api.security.TenantContext;

@Service
public class BusinessService {

    private final BusinessRepository businessRepository;

    public BusinessService(BusinessRepository businessRepository) {
        this.businessRepository = businessRepository;
    }

    /**
     * Businesses of the caller's tenant. The tenant comes from the access token
     * via {@link TenantContext}, never from the request.
     */
    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional(readOnly = true)
    public List<BusinessResponse> listForCurrentTenant() {
        return businessRepository
                .findByTenantIdOrderByNameAsc(TenantContext.requireTenantId())
                .stream()
                .map(BusinessResponse::from)
                .toList();
    }
}
