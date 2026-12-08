package com.billbuddy.backend.support;

import com.billbuddy.backend.features.auth.service.UserProvisioningService;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import static org.mockito.Mockito.when;

/** For controller slice tests: makes {@code token} authenticate as {@code userId}. */
public final class TestTokens {

    private TestTokens() {
    }

    public static void stub(JwtDecoder jwtDecoder, UserProvisioningService provisioning, String token, Long userId) {
        Jwt jwt = Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject("kc-" + userId)
                .build();
        when(jwtDecoder.decode(token)).thenReturn(jwt);
        when(provisioning.resolveUserId(jwt)).thenReturn(userId);
    }
}
