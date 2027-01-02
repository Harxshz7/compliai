package com.example.api.notification;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Tokens are looked up from a public link, so there is no tenant context. */
public interface UnsubscribeTokenRepository extends JpaRepository<UnsubscribeToken, String> {

    Optional<UnsubscribeToken> findByUserIdAndTenantId(UUID userId, UUID tenantId);

    /** Inserts a token unless the user already has one (concurrent-safe). */
    @Modifying
    @Query(value = "INSERT INTO notification_unsubscribe_tokens (token, tenant_id, user_id) "
            + "VALUES (:token, :tenantId, :userId) ON CONFLICT (user_id) DO NOTHING",
            nativeQuery = true)
    int insertIfAbsent(@Param("token") String token,
            @Param("tenantId") UUID tenantId,
            @Param("userId") UUID userId);
}
