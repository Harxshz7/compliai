package com.example.api.extraction;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.api.config.ExtractionProperties;
import com.example.api.security.TenantContext;

/** Polls the Redis queue and processes extraction jobs in the background. */
@Component
public class DocumentExtractionWorker {

    private static final Logger log = LoggerFactory.getLogger(DocumentExtractionWorker.class);

    private final ExtractionJobQueue queue;
    private final DocumentExtractionProcessor processor;
    private final ExtractionProperties properties;

    public DocumentExtractionWorker(ExtractionJobQueue queue,
            DocumentExtractionProcessor processor,
            ExtractionProperties properties) {
        this.queue = queue;
        this.processor = processor;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${app.extraction.worker-delay-ms:2000}")
    public void poll() {
        if (!properties.workerEnabled()) {
            return;
        }
        try {
            for (int i = 0; i < properties.batchSize(); i++) {
                ExtractionJob job = queue.dequeue();
                if (job == null) {
                    break;
                }
                processJob(job);
            }
        } catch (RuntimeException ex) {
            log.warn("Could not poll the extraction queue: {}", ex.getMessage());
        }
    }

    /** Runs one job with the job's tenant in context and clears it afterwards. */
    public void processJob(ExtractionJob job) {
        if (job == null || job.documentId() == null || job.tenantId() == null) {
            return;
        }
        UUID previousTenant = TenantContext.getTenantId();
        TenantContext.set(job.tenantId());
        try {
            processor.process(job);
        } catch (RuntimeException ex) {
            log.error("Extraction failed for document {}", job.documentId(), ex);
        } finally {
            if (previousTenant == null) {
                TenantContext.clear();
            } else {
                TenantContext.set(previousTenant);
            }
        }
    }
}
