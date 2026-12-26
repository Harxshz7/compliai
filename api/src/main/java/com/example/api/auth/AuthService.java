package com.example.api.auth;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.example.api.auth.dto.LoginRequest;
import com.example.api.auth.dto.RefreshRequest;
import com.example.api.auth.dto.RegisterRequest;
import com.example.api.auth.dto.TokenResponse;
import com.example.api.auth.dto.UserResponse;
import com.example.api.security.AuthenticatedUser;
import com.example.api.security.JwtService;
import com.example.api.security.RefreshTokens;
import com.example.api.tenant.Tenant;
import com.example.api.tenant.TenantRepository;
import com.example.api.user.AppUser;
import com.example.api.user.AppUserRepository;
import com.example.api.user.Role;
import com.example.api.user.RoleRepository;
import com.example.api.user.UserRole;
import com.example.api.user.UserRoleId;
import com.example.api.user.UserRoleRepository;

@Service
public class AuthService {

    private static final String OWNER_ROLE = "BUSINESS_OWNER";
    private static final String ACTIVE = "ACTIVE";

    private final TenantRepository tenantRepository;
    private final AppUserRepository appUserRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    /** Commits revocation even though the surrounding refresh request fails. */
    private final TransactionTemplate revokeAllTemplate;
    /** Verified against when the email is unknown, to keep timing uniform. */
    private final String dummyHash;

    public AuthService(TenantRepository tenantRepository,
            AppUserRepository appUserRepository,
            RoleRepository roleRepository,
            UserRoleRepository userRoleRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            PlatformTransactionManager transactionManager) {
        this.tenantRepository = tenantRepository;
        this.appUserRepository = appUserRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode("not-a-real-password");
        this.revokeAllTemplate = new TransactionTemplate(transactionManager);
        this.revokeAllTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public TokenResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (appUserRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }

        Role ownerRole = roleRepository.findByTenantIdIsNullAndCode(OWNER_ROLE)
                .orElseThrow(() -> new IllegalStateException("BUSINESS_OWNER role is not seeded"));

        try {
            Tenant tenant = new Tenant();
            tenant.setName(request.tenantName().trim());
            tenantRepository.save(tenant);

            AppUser user = new AppUser();
            user.setTenantId(tenant.getId());
            user.setEmail(email);
            user.setFullName(request.fullName().trim());
            user.setPasswordHash(passwordEncoder.encode(request.password()));
            appUserRepository.save(user);

            userRoleRepository.save(new UserRole(
                    new UserRoleId(user.getId(), ownerRole.getId()), tenant.getId()));

            return issueTokens(user, List.of(ownerRole.getCode()));
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }
    }

    @Transactional
    public TokenResponse login(LoginRequest request) {
        Optional<AppUser> found = appUserRepository.findByEmailIgnoreCase(normalizeEmail(request.email()));
        if (found.isEmpty()) {
            passwordEncoder.matches(request.password(), dummyHash);
            throw invalidCredentials();
        }

        AppUser user = found.get();
        if (!ACTIVE.equals(user.getStatus())
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }
        return issueTokens(user, rolesOf(user));
    }

    /**
     * Rotates the refresh token: the presented row is revoked and a new pair is
     * issued. Presenting an already-revoked token is treated as theft and
     * revokes every active session for that user.
     */
    @Transactional
    public TokenResponse refresh(RefreshRequest request) {
        RefreshToken stored = refreshTokenRepository
                .findByTokenHash(RefreshTokens.hash(request.refreshToken()))
                .orElseThrow(AuthService::invalidRefreshToken);

        Instant now = Instant.now();
        if (stored.getRevokedAt() != null) {
            // Commit the revocation before failing: throwing from this
            // transaction would otherwise roll it back.
            revokeAllTemplate.executeWithoutResult(status ->
                    refreshTokenRepository.revokeAllForUser(stored.getUserId(), now));
            throw invalidRefreshToken();
        }
        if (!stored.getExpiresAt().isAfter(now)) {
            throw invalidRefreshToken();
        }

        AppUser user = appUserRepository.findByIdAndTenantId(stored.getUserId(), stored.getTenantId())
                .orElseThrow(AuthService::invalidRefreshToken);
        if (!ACTIVE.equals(user.getStatus())) {
            throw invalidRefreshToken();
        }

        List<String> roles = rolesOf(user);
        String newRefreshToken = RefreshTokens.generate();

        stored.setRevokedAt(now);
        stored.setReplacedByHash(RefreshTokens.hash(newRefreshToken));
        refreshTokenRepository.save(stored);
        storeRefreshToken(user, newRefreshToken);

        String accessToken = jwtService.createAccessToken(
                user.getId(), user.getTenantId(), user.getEmail(), roles);
        return new TokenResponse(accessToken, newRefreshToken, "Bearer",
                jwtService.accessTtlSeconds(), toResponse(user, roles));
    }

    @Transactional
    public void logout(AuthenticatedUser principal, RefreshRequest request) {
        refreshTokenRepository.findByTokenHash(RefreshTokens.hash(request.refreshToken()))
                .filter(token -> token.getUserId().equals(principal.userId()))
                .ifPresent(token -> {
                    token.setRevokedAt(Instant.now());
                    refreshTokenRepository.save(token);
                });
    }

    @PreAuthorize("hasAnyRole('BUSINESS_OWNER', 'COMPLIANCE_MANAGER', 'OFFICER', 'DEPT_HEAD', 'ADMIN')")
    @Transactional(readOnly = true)
    public UserResponse currentUser(AuthenticatedUser principal) {
        AppUser user = appUserRepository.findByIdAndTenantId(principal.userId(), principal.tenantId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
        return toResponse(user, principal.roles());
    }

    private TokenResponse issueTokens(AppUser user, List<String> roles) {
        String accessToken = jwtService.createAccessToken(
                user.getId(), user.getTenantId(), user.getEmail(), roles);
        String refreshToken = RefreshTokens.generate();
        storeRefreshToken(user, refreshToken);
        return new TokenResponse(accessToken, refreshToken, "Bearer",
                jwtService.accessTtlSeconds(), toResponse(user, roles));
    }

    private void storeRefreshToken(AppUser user, String rawToken) {
        RefreshToken token = new RefreshToken();
        token.setTenantId(user.getTenantId());
        token.setUserId(user.getId());
        token.setTokenHash(RefreshTokens.hash(rawToken));
        token.setExpiresAt(jwtService.refreshExpiry());
        refreshTokenRepository.save(token);
    }

    private List<String> rolesOf(AppUser user) {
        return userRoleRepository.findRoleCodes(user.getId(), user.getTenantId());
    }

    private static UserResponse toResponse(AppUser user, List<String> roles) {
        return new UserResponse(user.getId(), user.getTenantId(), user.getEmail(),
                user.getFullName(), roles, user.getDepartment());
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
    }

    private static ResponseStatusException invalidRefreshToken() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token");
    }
}
