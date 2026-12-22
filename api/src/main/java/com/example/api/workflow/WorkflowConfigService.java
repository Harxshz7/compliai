package com.example.api.workflow;

import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads workflow definitions, states and transitions from the database tables. */
@Service
public class WorkflowConfigService {

    private final WorkflowDefinitionRepository definitionRepository;
    private final WorkflowStateRepository stateRepository;
    private final WorkflowTransitionRepository transitionRepository;

    public WorkflowConfigService(WorkflowDefinitionRepository definitionRepository,
            WorkflowStateRepository stateRepository,
            WorkflowTransitionRepository transitionRepository) {
        this.definitionRepository = definitionRepository;
        this.stateRepository = stateRepository;
        this.transitionRepository = transitionRepository;
    }

    @Transactional(readOnly = true)
    public WorkflowGraph load(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        WorkflowDefinition definition = definitionRepository.findByCodeAndActiveTrue(normalized)
                .orElseThrow(() -> new WorkflowDefinitionException(
                        "Workflow definition '" + code + "' is not configured or inactive"));
        return graphFor(definition);
    }

    @Transactional(readOnly = true)
    public WorkflowGraph loadById(UUID definitionId) {
        WorkflowDefinition definition = definitionRepository.findById(definitionId)
                .orElseThrow(() -> new WorkflowDefinitionException(
                        "Workflow definition " + definitionId + " is not configured"));
        if (!definition.isActive()) {
            throw new WorkflowDefinitionException(
                    "Workflow definition '" + definition.getCode() + "' is inactive");
        }
        return graphFor(definition);
    }

    private WorkflowGraph graphFor(WorkflowDefinition definition) {
        return new WorkflowGraph(
                definition,
                stateRepository.findByWorkflowDefinitionIdOrderBySortOrderAsc(definition.getId()),
                transitionRepository.findByWorkflowDefinitionId(definition.getId()));
    }
}
