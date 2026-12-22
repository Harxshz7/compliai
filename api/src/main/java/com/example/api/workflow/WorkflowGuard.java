package com.example.api.workflow;

/** A named condition that must pass before a transition can fire. */
public interface WorkflowGuard {

    String ALL_REQUIRED_DOCUMENTS_VERIFIED = "ALL_REQUIRED_DOCUMENTS_VERIFIED";

    String code();

    GuardResult evaluate(WorkflowGuardContext context);
}
