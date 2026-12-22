package com.example.api.workflow;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps workflow errors to the shared {error, message, ...} shape. */
@RestControllerAdvice
public class WorkflowExceptionHandler {

    @ExceptionHandler(WorkflowValidationException.class)
    public ResponseEntity<Map<String, Object>> validationFailed(WorkflowValidationException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "validation_failed");
        body.put("message", ex.getMessage());
        body.put("fields", ex.getFields());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(IllegalWorkflowTransitionException.class)
    public ResponseEntity<Map<String, Object>> illegalTransition(IllegalWorkflowTransitionException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "illegal_transition");
        body.put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    @ExceptionHandler(WorkflowRoleException.class)
    public ResponseEntity<Map<String, Object>> roleNotAllowed(WorkflowRoleException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "forbidden");
        body.put("message", ex.getMessage());
        body.put("allowedRoles", ex.getAllowedRoles());
        body.put("actorRoles", ex.getActorRoles());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    @ExceptionHandler(WorkflowGuardException.class)
    public ResponseEntity<Map<String, Object>> guardFailed(WorkflowGuardException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "guard_failed");
        body.put("message", ex.getMessage());
        body.put("reasons", ex.getReasons());
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(body);
    }

    @ExceptionHandler(ApplicationNotFoundException.class)
    public ResponseEntity<Map<String, Object>> notFound(ApplicationNotFoundException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "not_found");
        body.put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    @ExceptionHandler(WorkflowDefinitionException.class)
    public ResponseEntity<Map<String, Object>> configError(WorkflowDefinitionException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "workflow_config_error");
        body.put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}
