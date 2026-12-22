package com.example.api.workflow;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowStateRepository extends JpaRepository<WorkflowState, UUID> {

    List<WorkflowState> findByWorkflowDefinitionIdOrderBySortOrderAsc(UUID workflowDefinitionId);

    Optional<WorkflowState> findByWorkflowDefinitionIdAndCode(UUID workflowDefinitionId, String code);
}
