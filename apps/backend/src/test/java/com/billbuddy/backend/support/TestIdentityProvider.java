package com.billbuddy.backend.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A stand-in for Keycloak in integration tests: it serves a real JWKS over HTTP and signs RS256
 * tokens shaped like Keycloak's, so the production resource-server configuration is exercised
 * unchanged (signature, issuer, audience and expiry checks included).
 */
public final class TestIdentityProvider {

    public static final String ISSUER = "http://keycloak.test/realms/billbuddy";
    public static final String AUDIENCE = "billbuddy-api";

    private static final RSAKey KEY = generateKey("test-key");
    private static final HttpServer SERVER = startServer();

    private TestIdentityProvider() {
    }

    public static void register(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> "http://localhost:" + SERVER.getAddress().getPort() + "/certs");
    }

    public static String token(String subject, String email, String name, String... roles) {
        return sign(KEY, claims(subject, email, name, roles), builder -> {
        });
    }

    /** A token with some claim deliberately changed, for the negative cases. */
    public static String tokenWith(Consumer<JWTClaimsSet.Builder> change) {
        return sign(KEY, claims("kc-x", "x@example.com", "X"), change);
    }

    /** Same claims, signed by a key this "Keycloak" never published. */
    public static String tokenSignedByStranger() {
        return sign(generateKey("test-key"), claims("kc-x", "x@example.com", "X"), builder -> {
        });
    }

    private static JWTClaimsSet.Builder claims(String subject, String email, String name, String... roles) {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .subject(subject)
                .claim("email", email)
                .claim("email_verified", true)
                .claim("name", name)
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)));
    }

    private static String sign(RSAKey key, JWTClaimsSet.Builder claims, Consumer<JWTClaimsSet.Builder> change) {
        change.accept(claims);
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims.build());
        try {
            jwt.sign(new RSASSASigner(key));
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
        return jwt.serialize();
    }

    private static RSAKey generateKey(String keyId) {
        try {
            return new RSAKeyGenerator(2048).keyID(keyId).generate();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static HttpServer startServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            byte[] body = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/certs", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
