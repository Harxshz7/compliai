package com.example.api.business;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UpdateTimestamp;

import com.example.api.security.TenantContext;

/**
 * A business registered by a tenant.
 */
@Entity
@Table(name = "businesses")
@Filter(name = TenantContext.FILTER_NAME, condition = "tenant_id = :tenantId")
public class Business {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String name;

    @Column(name = "legal_type")
    private String legalType;

    @Column
    private String sector;

    @Column(name = "employee_count")
    private Integer employeeCount;

    @Column(name = "turnover_range")
    private String turnoverRange;

    @Column
    private String state;

    @Column
    private String district;

    @Column
    private String gstin;

    @Column
    private String pan;

    @Column(name = "udyam_no")
    private String udyamNo;

    /** DRAFT while onboarding is in progress, ACTIVE once it is finished. */
    @Column(nullable = false)
    private String status = BusinessStatus.DRAFT;

    /** Wizard step to resume from, 1-5. */
    @Column(name = "onboarding_step", nullable = false)
    private Integer onboardingStep = 1;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLegalType() {
        return legalType;
    }

    public void setLegalType(String legalType) {
        this.legalType = legalType;
    }

    public String getSector() {
        return sector;
    }

    public void setSector(String sector) {
        this.sector = sector;
    }

    public Integer getEmployeeCount() {
        return employeeCount;
    }

    public void setEmployeeCount(Integer employeeCount) {
        this.employeeCount = employeeCount;
    }

    public String getTurnoverRange() {
        return turnoverRange;
    }

    public void setTurnoverRange(String turnoverRange) {
        this.turnoverRange = turnoverRange;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public String getDistrict() {
        return district;
    }

    public void setDistrict(String district) {
        this.district = district;
    }

    public String getGstin() {
        return gstin;
    }

    public void setGstin(String gstin) {
        this.gstin = gstin;
    }

    public String getPan() {
        return pan;
    }

    public void setPan(String pan) {
        this.pan = pan;
    }

    public String getUdyamNo() {
        return udyamNo;
    }

    public void setUdyamNo(String udyamNo) {
        this.udyamNo = udyamNo;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getOnboardingStep() {
        return onboardingStep;
    }

    public void setOnboardingStep(Integer onboardingStep) {
        this.onboardingStep = onboardingStep;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
