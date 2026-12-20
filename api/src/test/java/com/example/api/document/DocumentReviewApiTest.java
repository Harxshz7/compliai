package com.example.api.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import com.example.api.auth.dto.TokenResponse;
import com.example.api.extraction.AiExtractionClient;
import com.example.api.extraction.DocumentExtractionWorker;
import com.example.api.extraction.ExtractionJob;
import com.example.api.extraction.ExtractionJobQueue;
import com.example.api.support.IntegrationTestSupport;
import com.fasterxml.jackson.databind.JsonNode;

class DocumentReviewApiTest extends IntegrationTestSupport {

    private static final String VALID_GSTIN = "27AAPFU0939F1ZV";
    private static final String VALID_PAN = "AAPFU0939F";
    private static final String VALID_UDYAM = "UDYAM-MH-01-1234567";

    @MockBean
    private ExtractionJobQueue extractionJobQueue;

    @MockBean
    private AiExtractionClient aiExtractionClient;

    @Autowired
    private DocumentExtractionWorker extractionWorker;

    @Test
    void uploadEnqueuesJobAndWorkerSetsVerified() throws Exception {
        TokenResponse owner = register("Verified Tenant", uniqueEmail("verified"));
        createBusiness(owner, "Complete Traders");

        when(aiExtractionClient.extract(anyString(), anyString()))
                .thenReturn(extraction(
                        Map.of(
                                "gstin", VALID_GSTIN,
                                "legal_name", "Complete Traders",
                                "trade_name", "Complete Traders",
                                "registration_date", "2020-01-15",
                                "state", "Maharashtra"),
                        0.95));

        JsonNode uploaded = upload(owner, "gst_certificate", "gst.pdf",
                "%PDF-1.4 verified".getBytes(StandardCharsets.UTF_8));
        String documentId = uploaded.get("id").asText();
        assertThat(uploaded.get("verificationStatus").asText()).isEqualTo("PENDING");

        ExtractionJob job = captureEnqueuedJob();
        assertThat(job.documentId().toString()).isEqualTo(documentId);

        extractionWorker.processJob(job);

        JsonNode document = findDocument(owner, documentId);
        assertThat(document.get("verificationStatus").asText()).isEqualTo("VERIFIED");
        assertThat(document.get("extractedFields").get("gstin").asText()).isEqualTo(VALID_GSTIN);
        assertThat(document.get("confidence").get("gstin").asDouble()).isEqualTo(0.95);
        assertThat(document.get("verificationReasons")).isEmpty();
        assertThat(auditCount(documentId, "DOCUMENT_VERIFIED")).isEqualTo(1);
    }

    @Test
    void lowConfidenceGoesToReviewQueueAndCorrectionSavesLabel() throws Exception {
        TokenResponse owner = register("Review Tenant", uniqueEmail("review"));
        createBusiness(owner, "Acme Traders");

        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("gstin", VALID_GSTIN);
        fields.put("legal_name", "Wrong Name");
        fields.put("state", "Maharashtra");
        Map<String, Double> confidence = Map.of(
                "gstin", 0.95,
                "legal_name", 0.40,
                "state", 0.95);
        when(aiExtractionClient.extract(anyString(), anyString()))
                .thenReturn(new AiExtractionClient.ExtractionResult(fields, confidence, "raw"));

        JsonNode uploaded = upload(owner, "gst_certificate", "gst-review.pdf",
                "%PDF-1.4 review".getBytes(StandardCharsets.UTF_8));
        String documentId = uploaded.get("id").asText();
        extractionWorker.processJob(captureEnqueuedJob());

        JsonNode queued = findDocument(owner, documentId);
        assertThat(queued.get("verificationStatus").asText()).isEqualTo("NEEDS_REVIEW");
        assertThat(queued.get("verificationReasons").toString())
                .contains("low_confidence")
                .contains("business_name_mismatch");

        MvcResult queueResult = mockMvc.perform(get("/review-queue")
                        .header(authorizationHeader(), bearer(owner)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode queue = objectMapper.readTree(queueResult.getResponse().getContentAsString());
        assertThat(queue.toString()).contains(documentId);

        Map<String, Object> correction = Map.of(
                "legal_name", "Acme Traders",
                "gstin", VALID_GSTIN);
        MvcResult reviewResult = mockMvc.perform(post("/documents/" + documentId + "/review")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of(
                                "action", "CORRECT",
                                "fields", correction,
                                "comment", "Fixed the legal name"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode reviewed = objectMapper.readTree(reviewResult.getResponse().getContentAsString());
        assertThat(reviewed.get("verificationStatus").asText()).isEqualTo("APPROVED");
        assertThat(reviewed.get("extractedFields").get("legal_name").asText())
                .isEqualTo("Acme Traders");
        assertThat(reviewed.get("reviewComment").asText()).isEqualTo("Fixed the legal name");
        assertThat(reviewed.get("correctedFields").get("legal_name").asText())
                .isEqualTo("Acme Traders");

        Integer labels = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM document_labels WHERE document_id = ?::uuid",
                Integer.class, documentId);
        assertThat(labels).isEqualTo(1);
        String labelled = jdbcTemplate.queryForObject(
                "SELECT labelled_fields::text FROM document_labels WHERE document_id = ?::uuid",
                String.class, documentId);
        assertThat(labelled).contains("Acme Traders");

        assertThat(auditCount(documentId, "DOCUMENT_REVIEW_CORRECTED")).isEqualTo(1);
        String comment = jdbcTemplate.queryForObject(
                "SELECT details->>'comment' FROM audit_logs "
                        + "WHERE entity_id = ?::uuid AND action = 'DOCUMENT_REVIEW_CORRECTED'",
                String.class, documentId);
        assertThat(comment).isEqualTo("Fixed the legal name");

        // A rejected document is also audited and leaves the review queue.
        Map<String, Object> rejectDocFields = new LinkedHashMap<>();
        rejectDocFields.put("gstin", VALID_GSTIN);
        rejectDocFields.put("legal_name", "Acme Traders");
        when(aiExtractionClient.extract(anyString(), anyString()))
                .thenReturn(extraction(rejectDocFields, 0.99));
        JsonNode secondUpload = upload(owner, "gst_certificate", "gst-verified.pdf",
                "%PDF-1.4 second".getBytes(StandardCharsets.UTF_8));
        String secondId = secondUpload.get("id").asText();
        extractionWorker.processJob(captureEnqueuedJob());

        mockMvc.perform(post("/documents/" + secondId + "/review")
                        .header(authorizationHeader(), bearer(owner))
                        .contentType(JSON)
                        .content(json(Map.of(
                                "action", "REJECT",
                                "comment", "Blurry scan"))))
                .andExpect(status().isOk());

        JsonNode rejected = findDocument(owner, secondId);
        assertThat(rejected.get("verificationStatus").asText()).isEqualTo("REJECTED");
        assertThat(auditCount(secondId, "DOCUMENT_REVIEW_REJECTED")).isEqualTo(1);
    }

    private Map<String, Object> completeProfile(String name) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", name);
        payload.put("legalType", "Private Limited Company");
        payload.put("sector", "Manufacturing");
        payload.put("employeeCount", 42);
        payload.put("turnoverRange", "5-20 Cr");
        payload.put("state", "Maharashtra");
        payload.put("district", "Pune");
        payload.put("gstin", VALID_GSTIN);
        payload.put("pan", VALID_PAN);
        payload.put("udyamNo", VALID_UDYAM);
        payload.put("onboardingStep", 5);
        payload.put("complete", true);
        return payload;
    }

    private void createBusiness(TokenResponse tokens, String name) throws Exception {
        mockMvc.perform(post("/businesses")
                        .header(authorizationHeader(), bearer(tokens))
                        .contentType(JSON)
                        .content(json(completeProfile(name))))
                .andExpect(status().isCreated());
    }

    private static AiExtractionClient.ExtractionResult extraction(
            Map<String, Object> fields, double score) {
        Map<String, Double> confidence = new LinkedHashMap<>();
        fields.keySet().forEach(key -> confidence.put(key, score));
        return new AiExtractionClient.ExtractionResult(new LinkedHashMap<>(fields), confidence, "raw");
    }

    private JsonNode upload(TokenResponse tokens, String type, String filename, byte[] bytes)
            throws Exception {
        MvcResult result = mockMvc.perform(multipart("/documents")
                        .file(new MockMultipartFile("file", filename, "application/pdf", bytes))
                        .param("type", type)
                        .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode findDocument(TokenResponse tokens, String documentId) throws Exception {
        MvcResult result = mockMvc.perform(get("/documents")
                        .header(authorizationHeader(), bearer(tokens)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode documents = objectMapper.readTree(result.getResponse().getContentAsString());
        for (JsonNode document : documents) {
            if (documentId.equals(document.get("id").asText())) {
                return document;
            }
        }
        throw new AssertionError("Document " + documentId + " was not listed");
    }

    private ExtractionJob captureEnqueuedJob() {
        ArgumentCaptor<ExtractionJob> captor = ArgumentCaptor.forClass(ExtractionJob.class);
        verify(extractionJobQueue, org.mockito.Mockito.atLeastOnce()).enqueue(captor.capture());
        java.util.List<ExtractionJob> jobs = captor.getAllValues();
        return jobs.get(jobs.size() - 1);
    }

    private int auditCount(String documentId, String action) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM audit_logs WHERE entity_id = ?::uuid AND action = ?",
                Integer.class, documentId, action);
        return count == null ? 0 : count;
    }
}
