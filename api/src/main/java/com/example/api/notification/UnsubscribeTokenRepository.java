package com.example.api.notification;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Tokens are looked up from a public link, so there is no tenant context. */
public interface UnsubscribeTokenRepository extends JpaRepository<UnsubscribeToken, String> {

    Optional<UnsubscribeToken> findByUserIdAndTenantId(UUID userId, UUID tenantId);
}
