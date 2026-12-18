package com.example.api.document;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.api.security.AuthenticatedUser;

@RestController
@RequestMapping("/documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentResponse> upload(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestPart("file") MultipartFile file,
            @RequestParam("type") String type,
            @RequestParam(value = "checklistItemId", required = false) UUID checklistItemId,
            @RequestParam(value = "expiryDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiryDate) {
        DocumentService.UploadOutcome outcome =
                documentService.upload(principal, file, type, checklistItemId, expiryDate);
        return ResponseEntity
                .status(outcome.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(outcome.document());
    }

    @GetMapping
    public List<DocumentResponse> list(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(value = "checklistItemId", required = false) UUID checklistItemId,
            @RequestParam(value = "status", required = false) String status) {
        return documentService.list(principal, checklistItemId, status);
    }

    @GetMapping("/{id}/download")
    public DocumentDownloadResponse download(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        return documentService.downloadLink(principal, id);
    }

    @GetMapping("/{id}/preview")
    public DocumentDownloadResponse preview(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        return documentService.previewLink(principal, id);
    }

    @GetMapping("/{id}/versions")
    public List<DocumentResponse> versions(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        return documentService.versions(principal, id);
    }

    @PatchMapping("/{id}")
    public DocumentResponse link(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id,
            @RequestBody DocumentLinkRequest request) {
        return documentService.linkChecklistItem(principal, id, request.checklistItemId());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        documentService.delete(principal, id);
    }
}
