package com.example.api.review;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.example.api.security.TenantContext;

/** Corrected fields saved as labelled data from a human review. */
@Entity
@Table(name = "document_labels")
@Filter(name = TenantContext.FILTER_NAME, condition = "tenant_id = :tenantId")
public class DocumentLabel {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "doc_type", nullable = false)
    private String docType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "labelled_fields", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> labelledFields;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "original_fields", columnDefinition = "jsonb")
    private Map<String, Object> originalFields;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Double> confidence;

    @Column
    private String comment;

    @Column(name = "labelled_by")
    private UUID labelledBy;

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

    public UUID getDocumentId() {
        return documentId;
    }

    public void setDocumentId(UUID documentId) {
        this.documentId = documentId;
    }

    public String getDocType() {
        return docType;
    }

    public void setDocType(String docType) {
        this.docType = docType;
    }

    public Map<String, Object> getLabelledFields() {
        return labelledFields;
    }

    public void setLabelledFields(Map<String, Object> labelledFields) {
        this.labelledFields = labelledFields;
    }

    public Map<String, Object> getOriginalFields() {
        return originalFields;
    }

    public void setOriginalFields(Map<String, Object> originalFields) {
        this.originalFields = originalFields;
    }

    public Map<String, Double> getConfidence() {
        return confidence;
    }

    public void setConfidence(Map<String, Double> confidence) {
        this.confidence = confidence;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public UUID getLabelledBy() {
        return labelledBy;
    }

    public void setLabelledBy(UUID labelledBy) {
        this.labelledBy = labelledBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
