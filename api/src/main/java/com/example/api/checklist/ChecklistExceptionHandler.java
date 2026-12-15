package com.example.api.checklist;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps checklist errors to the shared {error, message, fields} shape. */
@RestControllerAdvice
public class ChecklistExceptionHandler {

    @ExceptionHandler(ChecklistValidationException.class)
    public ResponseEntity<Map<String, Object>> validationFailed(ChecklistValidationException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "validation_failed");
        body.put("message", ex.getMessage());
        body.put("fields", ex.getFields());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(ChecklistNotFoundException.class)
    public ResponseEntity<Map<String, Object>> checklistNotFound(ChecklistNotFoundException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "not_found");
        body.put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    @ExceptionHandler(ChecklistItemNotFoundException.class)
    public ResponseEntity<Map<String, Object>> itemNotFound(ChecklistItemNotFoundException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "not_found");
        body.put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }
}
