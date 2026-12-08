package com.example.api.business;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/businesses")
public class BusinessController {

    private final BusinessService businessService;

    public BusinessController(BusinessService businessService) {
        this.businessService = businessService;
    }

    @GetMapping
    public List<BusinessResponse> list() {
        return businessService.listForCurrentTenant();
    }

    /** Dropdown values for the onboarding wizard. */
    @GetMapping("/options")
    public BusinessOptionsResponse options() {
        return BusinessOptionsResponse.current();
    }

    @GetMapping("/{id}")
    public BusinessResponse get(@PathVariable UUID id) {
        return businessService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BusinessResponse create(@Valid @RequestBody BusinessRequest request) {
        return businessService.create(request);
    }

    @PutMapping("/{id}")
    public BusinessResponse update(@PathVariable UUID id,
            @Valid @RequestBody BusinessRequest request) {
        return businessService.update(id, request);
    }
}
