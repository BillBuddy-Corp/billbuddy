package com.billbuddy.backend.features.auth.security;

import com.billbuddy.backend.features.auth.service.UserProvisioningService;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns an already validated Keycloak access token (signature, issuer, audience and expiry are
 * checked by Spring before this runs) into the application's idea of the caller.
 */
public class KeycloakJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserProvisioningService userProvisioningService;

    public KeycloakJwtAuthenticationConverter(UserProvisioningService userProvisioningService) {
        this.userProvisioningService = userProvisioningService;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Long userId = userProvisioningService.resolveUserId(jwt);
        return new BillBuddyAuthentication(userId, jwt, realmRoles(jwt));
    }

    // Keycloak puts realm roles in {"realm_access": {"roles": [...]}}; "admin" becomes ROLE_ADMIN.
    private Collection<GrantedAuthority> realmRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return roles.stream()
                .map(String::valueOf)
                .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role.toUpperCase(Locale.ROOT)))
                .toList();
    }
}
