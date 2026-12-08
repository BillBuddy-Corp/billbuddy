package com.billbuddy.backend.features.auth.security;

import com.billbuddy.backend.features.auth.util.TokenHashUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.UUID;


@Component
public class JwtService {

    // Both tokens are signed with the same key, so the type claim is what stops
    // a long-lived refresh token from being accepted as an access token.
    public static final String TYPE_CLAIM = "type";
    public static final String ACCESS_TYPE = "access";
    public static final String REFRESH_TYPE = "refresh";

    private final Key signingKey;
    private final long accessTokenExpiryMinutes;
    private final long refreshTokenExpiryDays;

    public JwtService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.access-token-expiry-minutes}") long accessTokenExpiryMinutes,
            @Value("${jwt.refresh-token-expiry-days}") long refreshTokenExpiryDays
    ) {
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenExpiryMinutes = accessTokenExpiryMinutes;
        this.refreshTokenExpiryDays = refreshTokenExpiryDays;
    }

    // ================= ACCESS TOKEN =================

    public String generateAccessToken(Long userId, String email) {
        return Jwts.builder()
                .setId(UUID.randomUUID().toString())
                .setSubject(userId.toString())
                .claim("email", email)
                .claim(TYPE_CLAIM, ACCESS_TYPE)
                .setIssuedAt(new Date())
                .setExpiration(toDate(LocalDateTime.now().plusMinutes(accessTokenExpiryMinutes)))
                .signWith(signingKey)
                .compact();
    }

    // ================= REFRESH TOKEN =================

    public String generateRefreshToken(Long userId) {
        return Jwts.builder()
                .setId(UUID.randomUUID().toString())
                .setSubject(userId.toString())
                .claim(TYPE_CLAIM, REFRESH_TYPE)
                .setIssuedAt(new Date())
                .setExpiration(toDate(LocalDateTime.now().plusDays(refreshTokenExpiryDays)))
                .signWith(signingKey)
                .compact();
    }

    // ================= VALIDATION =================

    public Claims parseAndValidate(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    public String hashToken(String rawToken) {
        return TokenHashUtil.sha256(rawToken);
    }


    // ================= HELPER =================

    private Date toDate(LocalDateTime time) {
        return Date.from(time.atZone(ZoneId.systemDefault()).toInstant());
    }
}
