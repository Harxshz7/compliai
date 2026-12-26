package com.example.api.department;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.api.security.AuthenticatedUser;
import com.example.api.user.AppUser;
import com.example.api.user.AppUserRepository;
import com.example.api.workflow.Application;

/**
 * Department rules for staff users.
 * <ul>
 *   <li>ADMIN, BUSINESS_OWNER and COMPLIANCE_MANAGER are not department scoped.</li>
 *   <li>OFFICER and DEPT_HEAD only see applications of their own department.</li>
 *   <li>An OFFICER can act on an application only when it is assigned to them.</li>
 *   <li>A DEPT_HEAD can act on any application of their department.</li>
 * </ul>
 */
@Component
public class DepartmentAccess {

    private static final List<String> UNRESTRICTED =
            List.of("ADMIN", "BUSINESS_OWNER", "COMPLIANCE_MANAGER");

    private final AppUserRepository appUserRepository;

    public DepartmentAccess(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    public boolean isDepartmentScoped(AuthenticatedUser actor) {
        if (hasAny(actor, UNRESTRICTED)) {
            return false;
        }
        return hasAny(actor, List.of("OFFICER", "DEPT_HEAD"));
    }

    public String departmentOf(AuthenticatedUser actor) {
        if (actor == null) {
            return null;
        }
        return appUserRepository.findByIdAndTenantId(actor.userId(), actor.tenantId())
                .map(AppUser::getDepartment)
                .map(value -> value.trim().toUpperCase(Locale.ROOT))
                .filter(value -> !value.isEmpty())
                .orElse(null);
    }

    public boolean canView(AuthenticatedUser actor, Application application) {
        if (!isDepartmentScoped(actor)) {
            return true;
        }
        String department = departmentOf(actor);
        return department != null && department.equals(application.getDepartment());
    }

    public boolean canAct(AuthenticatedUser actor, Application application) {
        if (!canView(actor, application)) {
            return false;
        }
        if (hasAny(actor, List.of("ADMIN", "DEPT_HEAD"))) {
            return true;
        }
        if (hasAny(actor, List.of("OFFICER"))) {
            UUID assigned = application.getAssignedOfficerId();
            return assigned != null && assigned.equals(actor.userId());
        }
        return true;
    }

    private static boolean hasAny(AuthenticatedUser actor, List<String> roles) {
        if (actor == null || actor.roles() == null) {
            return false;
        }
        return actor.roles().stream()
                .filter(role -> role != null)
                .map(role -> role.trim().toUpperCase(Locale.ROOT))
                .anyMatch(roles::contains);
    }
}
