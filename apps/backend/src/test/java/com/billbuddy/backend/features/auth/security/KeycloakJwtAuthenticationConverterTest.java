package com.billbuddy.backend.features.auth.security;

import com.billbuddy.backend.features.auth.service.UserProvisioningService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KeycloakJwtAuthenticationConverterTest {

    private final UserProvisioningService provisioning = mock(UserProvisioningService.class);
    private final KeycloakJwtAuthenticationConverter converter = new KeycloakJwtAuthenticationConverter(provisioning);

    @Test
    void principalIsTheBillBuddyUserId_andRealmRolesBecomeAuthorities() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("sub-1")
                .claim("realm_access", Map.of("roles", List.of("admin", "user")))
                .build();
        when(provisioning.resolveUserId(jwt)).thenReturn(42L);

        AbstractAuthenticationToken authentication = converter.convert(jwt);

        assertThat(authentication.getPrincipal()).isEqualTo(42L);
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_ADMIN", "ROLE_USER");
    }

    @Test
    void noRolesClaim_meansNoAuthorities() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("sub-1").build();
        when(provisioning.resolveUserId(jwt)).thenReturn(42L);

        assertThat(converter.convert(jwt).getAuthorities()).isEmpty();
    }
}
