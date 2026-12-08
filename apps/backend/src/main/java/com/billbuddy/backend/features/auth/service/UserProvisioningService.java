package com.billbuddy.backend.features.auth.service;

import com.billbuddy.backend.features.auth.model.User;
import com.billbuddy.backend.features.auth.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Optional;

/**
 * Maps a Keycloak identity (the token's {@code sub}) to a BillBuddy user row, creating the row on
 * first login. Accounts that existed before Keycloak are linked by email, and only when Keycloak
 * says the email is verified, otherwise anyone could register someone else's address and take over
 * their data.
 *
 * <p>Deliberately not {@code @Transactional}: each repository call commits on its own, so the loser
 * of two simultaneous first requests can read the row the winner inserted.
 */
@Slf4j
@Service
public class UserProvisioningService {

    private final UserRepository userRepository;

    public UserProvisioningService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Long resolveUserId(Jwt jwt) {
        String subject = jwt.getSubject();
        String email = normalize(jwt.getClaimAsString("email"));
        if (subject == null || email == null || !Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified"))) {
            throw new InvalidBearerTokenException("A verified email is required");
        }

        Optional<User> known = userRepository.findByKeycloakSubject(subject);
        if (known.isPresent()) {
            return syncEmail(known.get(), email);
        }
        return linkOrCreate(subject, email, displayName(jwt, email));
    }

    private Long linkOrCreate(String subject, String email, String fullName) {
        Optional<User> sameEmail = userRepository.findByEmail(email);
        if (sameEmail.isPresent()) {
            return link(sameEmail.get(), subject);
        }
        try {
            User created = userRepository.save(User.register(subject, email, fullName, null));
            log.info("Created user on first login, userId={}", created.getId());
            return created.getId();
        } catch (DataIntegrityViolationException raceLost) {
            return userRepository.findByKeycloakSubject(subject)
                    .map(User::getId)
                    .orElseThrow(() -> raceLost);
        }
    }

    private Long link(User user, String subject) {
        if (subject.equals(user.getKeycloakSubject())) {
            return user.getId();
        }
        if (user.getKeycloakSubject() != null) {
            throw new InvalidBearerTokenException("This email belongs to a different account");
        }
        user.linkIdentity(subject);
        userRepository.save(user);
        log.info("Linked existing user to Keycloak, userId={}", user.getId());
        return user.getId();
    }

    // Email is owned by Keycloak, so follow a change made there (unless another row holds it).
    private Long syncEmail(User user, String email) {
        if (!email.equals(user.getEmail()) && !userRepository.existsByEmail(email)) {
            user.setEmail(email);
            userRepository.save(user);
            log.info("Email updated from Keycloak, userId={}", user.getId());
        }
        return user.getId();
    }

    private String displayName(Jwt jwt, String email) {
        String name = jwt.getClaimAsString("name");
        return name == null || name.isBlank() ? email.substring(0, email.indexOf('@')) : name.trim();
    }

    private String normalize(String email) {
        return email == null || !email.contains("@") ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
