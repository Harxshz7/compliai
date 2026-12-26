package com.example.api.workflow;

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
 * A tenant-scoped workflow instance. It points at its current state and
 * carries the per-state SLA timer ({@code stateEnteredAt} / {@code slaDueAt}).
 */
@Entity
@Table(name = "applications")
@Filter(name = TenantContext.FILTER_NAME, condition = "tenant_id = :tenantId")
public class Application {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "workflow_definition_id", nullable = false)
    private UUID workflowDefinitionId;

    @Column(name = "business_id")
    private UUID businessId;

    @Column(name = "checklist_item_id")
    private UUID checklistItemId;

    @Column(nullable = false)
    private String title;

    @Column(name = "current_state_id", nullable = false)
    private UUID currentStateId;

    @Column(name = "state_entered_at", nullable = false)
    private Instant stateEnteredAt;

    @Column(name = "sla_due_at")
    private Instant slaDueAt;

    @Column(name = "sla_breached_at")
    private Instant slaBreachedAt;

    /** Review department code; null until derived from the checklist rule. */
    @Column
    private String department;

    /** Officer this application is assigned to, set by a department head. */
    @Column(name = "assigned_officer_id")
    private UUID assignedOfficerId;

    @Column(name = "assigned_at")
    private Instant assignedAt;

    @Column(name = "created_by")
    private UUID createdBy;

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

    public UUID getWorkflowDefinitionId() {
        return workflowDefinitionId;
    }

    public void setWorkflowDefinitionId(UUID workflowDefinitionId) {
        this.workflowDefinitionId = workflowDefinitionId;
    }

    public UUID getBusinessId() {
        return businessId;
    }

    public void setBusinessId(UUID businessId) {
        this.businessId = businessId;
    }

    public UUID getChecklistItemId() {
        return checklistItemId;
    }

    public void setChecklistItemId(UUID checklistItemId) {
        this.checklistItemId = checklistItemId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public UUID getCurrentStateId() {
        return currentStateId;
    }

    public void setCurrentStateId(UUID currentStateId) {
        this.currentStateId = currentStateId;
    }

    public Instant getStateEnteredAt() {
        return stateEnteredAt;
    }

    public void setStateEnteredAt(Instant stateEnteredAt) {
        this.stateEnteredAt = stateEnteredAt;
    }

    public Instant getSlaDueAt() {
        return slaDueAt;
    }

    public void setSlaDueAt(Instant slaDueAt) {
        this.slaDueAt = slaDueAt;
    }

    public Instant getSlaBreachedAt() {
        return slaBreachedAt;
    }

    public void setSlaBreachedAt(Instant slaBreachedAt) {
        this.slaBreachedAt = slaBreachedAt;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public UUID getAssignedOfficerId() {
        return assignedOfficerId;
    }

    public void setAssignedOfficerId(UUID assignedOfficerId) {
        this.assignedOfficerId = assignedOfficerId;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public void setAssignedAt(Instant assignedAt) {
        this.assignedAt = assignedAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(UUID createdBy) {
        this.createdBy = createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
