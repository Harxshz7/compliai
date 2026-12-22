package com.example.api.workflow;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Immutable view of one workflow definition loaded from the configuration tables. */
public record WorkflowGraph(
        WorkflowDefinition definition,
        List<WorkflowState> states,
        List<WorkflowTransition> transitions) {

    public WorkflowGraph {
        states = states == null ? List.of() : List.copyOf(states);
        transitions = transitions == null ? List.of() : List.copyOf(transitions);
    }

    public Optional<WorkflowState> initialState() {
        return states.stream().filter(WorkflowState::isInitial).findFirst();
    }

    public Optional<WorkflowState> findStateByCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return states.stream()
                .filter(state -> state.getCode().equalsIgnoreCase(code))
                .findFirst();
    }

    public Optional<WorkflowState> findStateById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        return states.stream()
                .filter(state -> id.equals(state.getId()))
                .findFirst();
    }

    public WorkflowState requireState(UUID id) {
        return findStateById(id).orElseThrow(() -> new WorkflowDefinitionException(
                "State " + id + " is not part of workflow '" + definition.getCode() + "'"));
    }

    public Optional<WorkflowTransition> findTransition(String fromCode, String toCode) {
        Optional<WorkflowState> from = findStateByCode(fromCode);
        Optional<WorkflowState> to = findStateByCode(toCode);
        if (from.isEmpty() || to.isEmpty()) {
            return Optional.empty();
        }
        return transitions.stream()
                .filter(transition -> transition.getFromStateId().equals(from.get().getId())
                        && transition.getToStateId().equals(to.get().getId()))
                .findFirst();
    }

    public WorkflowTransition requireTransition(String fromCode, String toCode) {
        return findTransition(fromCode, toCode)
                .orElseThrow(() -> new IllegalWorkflowTransitionException(
                        "Illegal transition from " + fromCode + " to " + toCode));
    }
}
