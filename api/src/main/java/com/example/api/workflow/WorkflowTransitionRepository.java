package com.example.api.workflow;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowTransitionRepository extends JpaRepository<WorkflowTransition, UUID> {

    List<WorkflowTransition> findByWorkflowDefinitionId(UUID workflowDefinitionId);

    Optional<WorkflowTransition> findByWorkflowDefinitionIdAndFromStateIdAndToStateId(
            UUID workflowDefinitionId, UUID fromStateId, UUID toStateId);
}
