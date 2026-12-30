package com.johnprice.dispatch.security;

import com.johnprice.dispatch.domain.AppUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * Access tokens are short-lived; refresh tokens (typ=refresh) rotate on
 * every use and are only accepted by POST /api/auth/refresh. Refresh tokens
 * are stateless, so server-side revocation needs a denylist (Redis) — noted
 * in docs/commercialization-audit.md as follow-up hardening.
 */
@Service
public class JwtService {

    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";

    private final SecretKey key;
    private final long accessTtlMillis;
    private final long refreshTtlMillis;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.ttl-hours:12}") long ttlHours,
                      @Value("${app.security.refresh-ttl-days:30}") long refreshTtlDays) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException(
                    "app.jwt.secret must be at least 32 characters; set APP_JWT_SECRET in production");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTtlMillis = ttlHours * 3600_000L;
        this.refreshTtlMillis = refreshTtlDays * 24 * 3600_000L;
    }

    public String issue(AppUser user) {
        return issue(user, TYPE_ACCESS, accessTtlMillis);
    }

    public String issueRefresh(AppUser user) {
        return issue(user, TYPE_REFRESH, refreshTtlMillis);
    }

    private String issue(AppUser user, String type, long ttlMillis) {
        Date now = new Date();
        return Jwts.builder()
                .subject(user.getUsername())
                .claim("uid", user.getId())
                .claim("tid", user.getTenantId())
                .claim("role", user.getRole())
                .claim("typ", type)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttlMillis))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getPayload();
    }

    public boolean isRefreshToken(Claims claims) {
        return TYPE_REFRESH.equals(claims.get("typ", String.class));
    }
}
