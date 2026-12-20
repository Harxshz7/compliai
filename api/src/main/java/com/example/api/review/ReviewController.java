package com.example.api.review;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.example.api.document.DocumentResponse;
import com.example.api.security.AuthenticatedUser;

@RestController
public class ReviewController {

    private final DocumentReviewService documentReviewService;

    public ReviewController(DocumentReviewService documentReviewService) {
        this.documentReviewService = documentReviewService;
    }

    @GetMapping("/review-queue")
    public List<DocumentResponse> reviewQueue(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return documentReviewService.reviewQueue(principal);
    }

    @PostMapping("/documents/{id}/review")
    public DocumentResponse review(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id,
            @RequestBody ReviewRequest request) {
        return documentReviewService.review(principal, id, request);
    }
}
