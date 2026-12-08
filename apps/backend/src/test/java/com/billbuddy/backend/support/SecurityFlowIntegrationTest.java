package com.billbuddy.backend.support;

import com.billbuddy.backend.features.auth.model.User;
import com.billbuddy.backend.features.auth.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The production resource-server configuration against real signed tokens (see TestIdentityProvider).
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @DynamicPropertySource
    static void identityProvider(DynamicPropertyRegistry registry) {
        TestIdentityProvider.register(registry);
    }

    @Test
    void anonymousRequest_gets401WithBearerChallenge_andNoSession() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andReturn();

        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    void tokenNotMeantForThisApi_isRefused() throws Exception {
        me(TestIdentityProvider.tokenWith(claims -> claims.issuer("http://evil.test/realms/billbuddy")))
                .andExpect(status().isUnauthorized());
        me(TestIdentityProvider.tokenWith(claims -> claims.audience("some-other-api")))
                .andExpect(status().isUnauthorized());
        me(TestIdentityProvider.tokenWith(claims -> claims.expirationTime(Date.from(Instant.now().minusSeconds(300)))))
                .andExpect(status().isUnauthorized());
        me(TestIdentityProvider.tokenSignedByStranger())
                .andExpect(status().isUnauthorized());
    }

    @Test
    void firstLoginCreatesTheUser_andLaterLoginsReuseIt() throws Exception {
        String email = unique("new") + "@example.com";
        String token = TestIdentityProvider.token(unique("sub"), email, "New Person");

        long firstId = idOf(me(token).andExpect(status().isOk()));
        long secondId = idOf(me(token).andExpect(status().isOk()));

        assertThat(secondId).isEqualTo(firstId);
        assertThat(userRepository.findByEmail(email)).get()
                .satisfies(user -> assertThat(user.getFullName()).isEqualTo("New Person"));
    }

    @Test
    void accountFromBeforeKeycloak_isLinkedByVerifiedEmail() throws Exception {
        String email = unique("old") + "@example.com";
        User existing = userRepository.save(User.register(null, email, "Old Timer", null));

        long id = idOf(me(TestIdentityProvider.token(unique("sub"), email, "Old Timer")).andExpect(status().isOk()));

        assertThat(id).isEqualTo(existing.getId());
        assertThat(userRepository.findById(id).orElseThrow().getKeycloakSubject()).isNotNull();
    }

    @Test
    void unverifiedEmail_cannotClaimAnExistingAccount() throws Exception {
        String email = unique("victim") + "@example.com";
        User victim = userRepository.save(User.register(null, email, "Victim", null));

        me(TestIdentityProvider.tokenWith(claims -> claims
                .subject(unique("attacker")).claim("email", email).claim("email_verified", false)))
                .andExpect(status().isUnauthorized());

        assertThat(userRepository.findById(victim.getId()).orElseThrow().getKeycloakSubject()).isNull();
    }

    @Test
    void emailAlreadyLinkedToAnotherIdentity_isRefused() throws Exception {
        String email = unique("taken") + "@example.com";
        me(TestIdentityProvider.token(unique("first"), email, "First")).andExpect(status().isOk());

        me(TestIdentityProvider.token(unique("second"), email, "Second")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminEndpoints_needTheAdminRealmRole() throws Exception {
        String user = TestIdentityProvider.token(unique("u"), unique("u") + "@example.com", "User", "user");
        String admin = TestIdentityProvider.token(unique("a"), unique("a") + "@example.com", "Admin", "user", "admin");

        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + user))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/stats").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
    }

    private ResultActions me(String token) throws Exception {
        return mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token));
    }

    private long idOf(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private static String unique(String prefix) {
        return prefix + "-" + System.nanoTime();
    }
}
