package com.Genexa.JewelleryOS_backend.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final SecretKey key;
    private final long expirationMs;

    public JwtService(
        @Value("${app.jwt.secret}") String secret,
        @Value("${app.jwt.expiration-ms:86400000}") long expirationMs
    ) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT secret must be at least 32 bytes long");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.expirationMs = expirationMs;
    }

    public String generateToken(TenantPrincipal principal) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);
        return Jwts.builder()
            .subject(principal.username())
            .claim("uid", principal.userId())
            .claim("name", principal.fullName())
            .claim("orgId", principal.organizationId())
            .claim("branchId", principal.branchId())
            .claim("role", principal.role())
            .issuedAt(now)
            .expiration(expiry)
            .signWith(key)
            .compact();
    }

    public TenantPrincipal parseToken(String token) {
        Claims claims = Jwts.parser()
            .verifyWith(key)
            .build()
            .parseSignedClaims(token)
            .getPayload();

        return new TenantPrincipal(
            claims.get("uid", Number.class).longValue(),
            claims.getSubject(),
            claims.get("name", String.class),
            claims.get("orgId", Number.class).longValue(),
            claims.get("branchId", Number.class).longValue(),
            claims.get("role", String.class)
        );
    }
}
