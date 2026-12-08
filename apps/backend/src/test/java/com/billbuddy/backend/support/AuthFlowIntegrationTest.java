package com.billbuddy.backend.support;

import com.billbuddy.backend.features.auth.dto.request.LoginRequest;
import com.billbuddy.backend.features.auth.dto.request.LogoutRequest;
import com.billbuddy.backend.features.auth.dto.request.RefreshTokenRequest;
import com.billbuddy.backend.features.auth.dto.request.SignupRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Runs against H2, not Postgres — this environment has no Docker for Testcontainers.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void signupLoginRefreshLogout_worksEndToEndAgainstRealStack() throws Exception {
        String email = "integration-" + System.nanoTime() + "@example.com";
        String deviceId = "integration-device-1";

        // ---- signup ----
        SignupRequest signupRequest = new SignupRequest();
        signupRequest.setFullName("Integration User");
        signupRequest.setEmail(email);
        signupRequest.setPassword("password123");

        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(signupRequest)))
                .andExpect(status().isCreated());

        // ---- login ----
        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setEmail(email);
        loginRequest.setPassword("password123");
        loginRequest.setDeviceId(deviceId);
        loginRequest.setDeviceName("Integration Test Runner");

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode loginBody = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String firstRefreshToken = loginBody.get("refreshToken").asText();

        // ---- only the access token authenticates; anonymous calls get 401 and no session ----
        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + loginBody.get("accessToken").asText()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + firstRefreshToken))
                .andExpect(status().isUnauthorized());

        MvcResult anonymous = mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andReturn();
        assertThat(anonymous.getRequest().getSession(false)).isNull();

        // ---- refresh (rotates the token) ----
        RefreshTokenRequest refreshRequest = new RefreshTokenRequest();
        refreshRequest.setRefreshToken(firstRefreshToken);
        refreshRequest.setDeviceId(deviceId);

        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refreshtoken")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshRequest)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode refreshBody = objectMapper.readTree(refreshResult.getResponse().getContentAsString());
        String secondAccessToken = refreshBody.get("accessToken").asText();
        String secondRefreshToken = refreshBody.get("refreshToken").asText();

        assertThat(secondRefreshToken).isNotEqualTo(firstRefreshToken);

        // ---- reusing the rotated-out (first) refresh token must now fail ----
        RefreshTokenRequest reuseRequest = new RefreshTokenRequest();
        reuseRequest.setRefreshToken(firstRefreshToken);
        reuseRequest.setDeviceId(deviceId);

        mockMvc.perform(post("/api/v1/auth/refreshtoken")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reuseRequest)))
                .andExpect(status().isUnauthorized());

        // ---- the replay also ends the session, so the newer token is dead too ----
        RefreshTokenRequest afterReuseRequest = new RefreshTokenRequest();
        afterReuseRequest.setRefreshToken(secondRefreshToken);
        afterReuseRequest.setDeviceId(deviceId);

        mockMvc.perform(post("/api/v1/auth/refreshtoken")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(afterReuseRequest)))
                .andExpect(status().isUnauthorized());

        // ---- logout using the current (second) refresh token ----
        LogoutRequest logoutRequest = new LogoutRequest();
        logoutRequest.setRefreshToken(secondRefreshToken);
        logoutRequest.setDeviceId(deviceId);

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + secondAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(logoutRequest)))
                .andExpect(status().isOk());

        // ---- session is gone, even though the access token itself hasn't expired yet ----
        mockMvc.perform(get("/api/v1/auth/sessions")
                        .header("Authorization", "Bearer " + secondAccessToken)
                        .header("X-Device-Id", deviceId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessions").isEmpty());
    }
}
