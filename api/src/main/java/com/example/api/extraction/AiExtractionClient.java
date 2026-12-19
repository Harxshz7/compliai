package com.example.api.extraction;

import java.time.Duration;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.example.api.config.AiServiceProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Calls the AI service's POST /extract endpoint. */
@Component
public class AiExtractionClient {

    private final RestClient restClient;

    public AiExtractionClient(AiServiceProperties properties) {
        Duration timeout = properties.timeout();
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    public ExtractionResult extract(String url, String docType) {
        try {
            ExtractionResponse response = restClient.post()
                    .uri("/extract")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("url", url, "doc_type", docType))
                    .retrieve()
                    .body(ExtractionResponse.class);
            if (response == null || response.fields() == null) {
                throw new AiExtractionException("The AI service returned an empty response");
            }
            Map<String, Double> confidence = response.confidencePerField() == null
                    ? Map.of()
                    : response.confidencePerField();
            return new ExtractionResult(response.fields(), confidence, response.rawText());
        } catch (RestClientResponseException ex) {
            throw new AiExtractionException(
                    "AI service returned HTTP " + ex.getStatusCode().value() + ": "
                            + ex.getResponseBodyAsString(),
                    ex);
        } catch (RestClientException ex) {
            throw new AiExtractionException("Could not reach the AI service: " + ex.getMessage(), ex);
        }
    }

    public record ExtractionResponse(
            Map<String, Object> fields,
            @JsonProperty("confidence_per_field") Map<String, Double> confidencePerField,
            @JsonProperty("raw_text") String rawText) {
    }

    public record ExtractionResult(
            Map<String, Object> fields,
            Map<String, Double> confidence,
            String rawText) {
    }

    public static class AiExtractionException extends RuntimeException {

        public AiExtractionException(String message) {
            super(message);
        }

        public AiExtractionException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
