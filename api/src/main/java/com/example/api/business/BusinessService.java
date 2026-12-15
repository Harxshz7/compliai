package com.example.api.business;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.api.checklist.ChecklistService;
import com.example.api.security.TenantContext;

@Service
public class BusinessService {

    private final BusinessRepository businessRepository;
    private final ChecklistService checklistService;

    public BusinessService(BusinessRepository businessRepository,
            ChecklistService checklistService) {
        this.businessRepository = businessRepository;
        this.checklistService = checklistService;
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

    /** One business of the caller's tenant; another tenant's id is a 404. */
    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional(readOnly = true)
    public BusinessResponse get(UUID id) {
        return BusinessResponse.from(requireOwned(id));
    }

    /** Creates a draft, or an active profile when the wizard finishes in one go. */
    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional
    public BusinessResponse create(BusinessRequest request) {
        Business business = new Business();
        business.setTenantId(TenantContext.requireTenantId());
        business.setStatus(BusinessStatus.DRAFT);
        business.setOnboardingStep(1);

        apply(business, request);
        Business saved = businessRepository.save(business);
        if (BusinessStatus.ACTIVE.equals(saved.getStatus())) {
            checklistService.syncFor(saved);
        }
        return BusinessResponse.from(saved);
    }

    /** Saves the wizard's progress; never downgrades an active profile. */
    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'ADMIN')")
    @Transactional
    public BusinessResponse update(UUID id, BusinessRequest request) {
        Business business = requireOwned(id);
        apply(business, request);
        Business saved = businessRepository.save(business);
        if (BusinessStatus.ACTIVE.equals(saved.getStatus())) {
            checklistService.syncFor(saved);
        }
        return BusinessResponse.from(saved);
    }

    private Business requireOwned(UUID id) {
        return businessRepository.findById(id)
                .orElseThrow(() -> new BusinessNotFoundException(id));
    }

    /**
     * Validates and copies the request onto the entity. Values are checked as
     * they arrive so a draft can be saved mid-wizard, but {@code complete}
     * requires the whole profile.
     */
    private void apply(Business business, BusinessRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();

        String legalType = trimToNull(request.legalType());
        String sector = trimToNull(request.sector());
        String turnover = trimToNull(request.turnoverRange());
        String state = trimToNull(request.state());
        String district = trimToNull(request.district());
        String gstin = RegistrationValidators.normalize(request.gstin());
        String pan = RegistrationValidators.normalize(request.pan());
        String udyam = RegistrationValidators.normalize(request.udyamNo());

        if (legalType != null && !BusinessOptions.LEGAL_TYPES.contains(legalType)) {
            errors.put("legalType", "Choose a legal type from the list");
        }
        if (sector != null && !BusinessOptions.SECTORS.contains(sector)) {
            errors.put("sector", "Choose a sector from the list");
        }
        if (turnover != null && !BusinessOptions.TURNOVER_RANGES.contains(turnover)) {
            errors.put("turnoverRange", "Choose a turnover range from the list");
        }

        if (gstin != null) {
            if (!RegistrationValidators.isValidGstin(gstin)) {
                errors.put("gstin", "Enter a valid GSTIN, e.g. 27AAPFU0939F1ZV");
            } else if (pan != null && !RegistrationValidators.panOf(gstin).equals(pan)) {
                errors.put("gstin", "GSTIN does not contain this PAN");
            }
        }
        if (pan != null && !RegistrationValidators.isValidPan(pan)) {
            errors.put("pan", "Enter a valid PAN, e.g. ABCDE1234F");
        }
        if (udyam != null && !RegistrationValidators.isValidUdyam(udyam)) {
            errors.put("udyamNo", "Enter a valid Udyam number, e.g. UDYAM-MH-01-1234567");
        }

        boolean complete = request.complete();
        if (complete) {
            requireText(errors, "legalType", legalType, "Choose a legal type");
            requireText(errors, "sector", sector, "Choose a sector");
            requireText(errors, "turnoverRange", turnover, "Choose a turnover range");
            requireText(errors, "state", state, "Choose a state");
            requireText(errors, "district", district, "Enter a district");
            if (request.employeeCount() == null) {
                errors.put("employeeCount", "Enter the number of employees");
            }
        }

        if (!errors.isEmpty()) {
            throw new BusinessValidationException(errors);
        }

        business.setName(request.name().trim());
        business.setLegalType(legalType);
        business.setSector(sector);
        business.setEmployeeCount(request.employeeCount());
        business.setTurnoverRange(turnover);
        business.setState(state);
        business.setDistrict(district);
        business.setGstin(gstin);
        business.setPan(pan);
        business.setUdyamNo(udyam);

        if (complete) {
            business.setStatus(BusinessStatus.ACTIVE);
            business.setOnboardingStep(5);
        } else if (request.onboardingStep() != null) {
            business.setOnboardingStep(request.onboardingStep());
        }
    }

    private static void requireText(Map<String, String> errors, String field,
            String value, String message) {
        if (value == null) {
            errors.put(field, message);
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
