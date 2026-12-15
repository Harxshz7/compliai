package com.example.api.checklist;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ChecklistController {

    private final ChecklistService checklistService;

    public ChecklistController(ChecklistService checklistService) {
        this.checklistService = checklistService;
    }

    @GetMapping("/businesses/{id}/checklist")
    public ChecklistResponse get(@PathVariable UUID id) {
        return checklistService.getForBusiness(id);
    }

    @PatchMapping("/checklist-items/{id}")
    public ChecklistItemResponse updateItem(@PathVariable UUID id,
            @RequestBody ChecklistItemUpdateRequest request) {
        return checklistService.updateItem(id, request);
    }
}
