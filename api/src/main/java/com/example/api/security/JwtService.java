package com.example.api.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import com.example.api.config.JwtProperties;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Issues short-lived HS256 access tokens carrying the user, tenant and roles.
 */
@Service
public class JwtService {

    private final JwtProperties properties;
    private final SecretKey key;
    private final JwtParser parser;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        if (properties.getSecret() == null
                || properties.getSecret().getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
        this.parser = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(properties.getIssuer())
                .build();
    }

    public String createAccessToken(UUID userId, UUID tenantId, String email, List<String> roles) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(properties.getIssuer())
                .subject(userId.toString())
                .claim("tid", tenantId.toString())
                .claim("email", email)
                .claim("roles", roles)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.getAccessTtl())))
                .signWith(key)
                .compact();
    }

    public AuthenticatedUser parseAccessToken(String token) {
        Claims claims = parser.parseSignedClaims(token).getPayload();
        List<String> roles = roles(claims);
        return new AuthenticatedUser(
                UUID.fromString(claims.getSubject()),
                UUID.fromString(claims.get("tid", String.class)),
                claims.get("email", String.class),
                roles);
    }

    public long accessTtlSeconds() {
        return properties.getAccessTtl().toSeconds();
    }

    public Instant refreshExpiry() {
        return Instant.now().plus(properties.getRefreshTtl());
    }

    private List<String> roles(Claims claims) {
        Object raw = claims.get("roles");
        if (raw instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }
}
