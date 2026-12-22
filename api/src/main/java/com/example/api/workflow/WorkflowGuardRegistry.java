package com.example.api.workflow;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

/** Resolves guard codes from the transitions table to guard implementations. */
@Component
public class WorkflowGuardRegistry {

    private final Map<String, WorkflowGuard> guards;

    public WorkflowGuardRegistry(List<WorkflowGuard> guardList) {
        Map<String, WorkflowGuard> mapped = new LinkedHashMap<>();
        for (WorkflowGuard guard : guardList) {
            String code = guard.code().trim().toUpperCase(Locale.ROOT);
            WorkflowGuard previous = mapped.put(code, guard);
            if (previous != null) {
                throw new IllegalStateException("Duplicate workflow guard code: " + code);
            }
        }
        this.guards = Map.copyOf(mapped);
    }

    public GuardResult evaluate(String code, WorkflowGuardContext context) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        WorkflowGuard guard = guards.get(normalized);
        if (guard == null) {
            throw new WorkflowDefinitionException("Unknown workflow guard '" + code + "'");
        }
        GuardResult result = guard.evaluate(context);
        return result == null
                ? GuardResult.deny("Guard '" + normalized + "' returned no result")
                : result;
    }
}
