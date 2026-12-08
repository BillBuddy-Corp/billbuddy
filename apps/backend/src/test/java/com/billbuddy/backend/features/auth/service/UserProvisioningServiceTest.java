package com.billbuddy.backend.features.auth.service;

import com.billbuddy.backend.features.auth.model.User;
import com.billbuddy.backend.features.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserProvisioningServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserProvisioningService service;

    private static Jwt.Builder jwt() {
        return Jwt.withTokenValue("t")
                .header("alg", "RS256")
                .subject("sub-1")
                .claim("email", "Jane@Example.com")
                .claim("email_verified", true);
    }

    private static User user(Long id, String subject, String email) {
        User user = User.register(subject, email, "Jane", null);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    @Test
    void newUser_getsNormalisedEmail_andNameFallsBackToTheEmailPrefix() {
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        when(userRepository.save(saved.capture())).thenReturn(user(7L, "sub-1", "jane@example.com"));

        assertThat(service.resolveUserId(jwt().build())).isEqualTo(7L);
        assertThat(saved.getValue().getEmail()).isEqualTo("jane@example.com");
        assertThat(saved.getValue().getFullName()).isEqualTo("jane");
        assertThat(saved.getValue().getKeycloakSubject()).isEqualTo("sub-1");
    }

    @Test
    void parallelFirstRequests_loserReusesTheWinnersRow() {
        when(userRepository.findByKeycloakSubject("sub-1"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(user(7L, "sub-1", "jane@example.com")));
        when(userRepository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThat(service.resolveUserId(jwt().build())).isEqualTo(7L);
    }

    @Test
    void emailChangedInKeycloak_isCopiedAcross() {
        User existing = user(7L, "sub-1", "old@example.com");
        when(userRepository.findByKeycloakSubject("sub-1")).thenReturn(Optional.of(existing));

        service.resolveUserId(jwt().build());

        assertThat(existing.getEmail()).isEqualTo("jane@example.com");
        verify(userRepository).save(existing);
    }

    @Test
    void tokenWithoutAVerifiedEmail_isRejected() {
        assertThatThrownBy(() -> service.resolveUserId(jwt().claim("email_verified", false).build()))
                .isInstanceOf(InvalidBearerTokenException.class);
        verify(userRepository, never()).save(any());
    }
}
