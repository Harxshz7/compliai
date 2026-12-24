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

import com.example.api.security.TenantContext;

/** A verified document attached to an application. */
@Entity
@Table(name = "application_documents")
@Filter(name = TenantContext.FILTER_NAME, condition = "tenant_id = :tenantId")
public class ApplicationDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "auto_attached", nullable = false)
    private boolean autoAttached = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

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

    public UUID getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(UUID applicationId) {
        this.applicationId = applicationId;
    }

    public UUID getDocumentId() {
        return documentId;
    }

    public void setDocumentId(UUID documentId) {
        this.documentId = documentId;
    }

    public boolean isAutoAttached() {
        return autoAttached;
    }

    public void setAutoAttached(boolean autoAttached) {
        this.autoAttached = autoAttached;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
