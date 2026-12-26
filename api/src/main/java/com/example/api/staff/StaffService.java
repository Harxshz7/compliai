package com.example.api.staff;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.api.department.Department;
import com.example.api.security.AuthenticatedUser;
import com.example.api.user.AppUser;
import com.example.api.user.AppUserRepository;
import com.example.api.user.Role;
import com.example.api.user.RoleRepository;
import com.example.api.user.UserRole;
import com.example.api.user.UserRoleId;
import com.example.api.user.UserRoleRepository;

/**
 * Admin-only staff management. Officers and department heads need an account
 * with a role and a department before they can use the officer dashboard.
 */
@Service
public class StaffService {

    private static final List<String> ALLOWED_ROLES =
            List.of("OFFICER", "DEPT_HEAD", "COMPLIANCE_MANAGER", "ADMIN");

    private final AppUserRepository appUserRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final PasswordEncoder passwordEncoder;

    public StaffService(AppUserRepository appUserRepository,
            RoleRepository roleRepository,
            UserRoleRepository userRoleRepository,
            PasswordEncoder passwordEncoder) {
        this.appUserRepository = appUserRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<StaffUserResponse> list(AuthenticatedUser actor) {
        List<StaffUserResponse> staff = new ArrayList<>();
        for (AppUser user : appUserRepository.findByTenantId(actor.tenantId())) {
            staff.add(toResponse(user,
                    userRoleRepository.findRoleCodes(user.getId(), actor.tenantId())));
        }
        return staff;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public StaffUserResponse create(AuthenticatedUser actor, CreateStaffRequest request) {
        String roleCode = request.role().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_ROLES.contains(roleCode)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose OFFICER, DEPT_HEAD, COMPLIANCE_MANAGER or ADMIN");
        }

        String department = null;
        if ("OFFICER".equals(roleCode) || "DEPT_HEAD".equals(roleCode)) {
            department = Department.fromCode(request.department())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Choose a valid department"))
                    .code();
        } else if (request.department() != null && !request.department().isBlank()) {
            department = Department.fromCode(request.department())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Choose a valid department"))
                    .code();
        }

        Role role = roleRepository.findByTenantIdIsNullAndCode(roleCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Role is not configured"));

        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (appUserRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }

        try {
            AppUser user = new AppUser();
            user.setTenantId(actor.tenantId());
            user.setEmail(email);
            user.setFullName(request.fullName().trim());
            user.setPasswordHash(passwordEncoder.encode(request.password()));
            user.setDepartment(department);
            appUserRepository.save(user);

            userRoleRepository.save(new UserRole(
                    new UserRoleId(user.getId(), role.getId()), actor.tenantId()));

            return toResponse(user, List.of(roleCode));
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }
    }

    private static StaffUserResponse toResponse(AppUser user, List<String> roles) {
        return new StaffUserResponse(user.getId(), user.getEmail(), user.getFullName(),
                roles, user.getDepartment(), user.getStatus());
    }

    /** Used by the officer dashboard to resolve assignee names. */
    @Transactional(readOnly = true)
    public UUID userIdByEmail(UUID tenantId, String email) {
        return appUserRepository.findByTenantIdAndEmail(tenantId, email)
                .map(AppUser::getId)
                .orElse(null);
    }
}
