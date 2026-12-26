package com.example.api.staff;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.api.department.Department;
import com.example.api.security.AuthenticatedUser;

/** Admin staff accounts and the department list shared with the web app. */
@RestController
public class StaffController {

    private final StaffService staffService;

    public StaffController(StaffService staffService) {
        this.staffService = staffService;
    }

    @GetMapping("/staff")
    public List<StaffUserResponse> list(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return staffService.list(principal);
    }

    @PostMapping("/staff")
    @ResponseStatus(HttpStatus.CREATED)
    public StaffUserResponse create(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CreateStaffRequest request) {
        return staffService.create(principal, request);
    }

    @GetMapping("/departments")
    public List<Map<String, String>> departments() {
        return java.util.Arrays.stream(Department.values())
                .map(department -> {
                    Map<String, String> view = new LinkedHashMap<>();
                    view.put("code", department.code());
                    view.put("label", department.label());
                    return view;
                })
                .toList();
    }
}
