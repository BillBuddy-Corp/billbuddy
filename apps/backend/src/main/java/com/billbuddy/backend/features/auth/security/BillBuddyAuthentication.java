package com.billbuddy.backend.features.auth.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;

/**
 * The logged-in caller. The principal is the BillBuddy user id, not the Keycloak subject,
 * so controllers keep using {@code @AuthenticationPrincipal Long userId}.
 */
public class BillBuddyAuthentication extends AbstractAuthenticationToken {

    private final Long userId;
    private final Jwt jwt;

    public BillBuddyAuthentication(Long userId, Jwt jwt, Collection<? extends GrantedAuthority> authorities) {
        super(authorities);
        this.userId = userId;
        this.jwt = jwt;
        setAuthenticated(true);
    }

    @Override
    public Long getPrincipal() {
        return userId;
    }

    @Override
    public Jwt getCredentials() {
        return jwt;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof BillBuddyAuthentication that
                && super.equals(other)
                && userId.equals(that.userId);
    }

    @Override
    public int hashCode() {
        return 31 * super.hashCode() + userId.hashCode();
    }
}
