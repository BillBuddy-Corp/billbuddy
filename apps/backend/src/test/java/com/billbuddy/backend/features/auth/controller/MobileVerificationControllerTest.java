package com.billbuddy.backend.features.auth.controller;

import com.billbuddy.backend.config.SecurityConfig;
import com.billbuddy.backend.exception.InvalidOtpException;
import com.billbuddy.backend.exception.MobileNumberNotSetException;
import com.billbuddy.backend.features.auth.dto.request.VerifyMobileRequest;
import com.billbuddy.backend.features.auth.service.MobileOtpService;
import com.billbuddy.backend.features.auth.service.UserProvisioningService;
import com.billbuddy.backend.support.TestTokens;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MobileVerificationController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class MobileVerificationControllerTest {

    private static final String VALID_TOKEN = "valid-access-token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private MobileOtpService mobileOtpService;

    @MockBean
    private JwtDecoder jwtDecoder;

    @MockBean
    private UserProvisioningService userProvisioningService;

    private void stubValidAccessToken(Long userId) {
        TestTokens.stub(jwtDecoder, userProvisioningService, VALID_TOKEN, userId);
    }

    @Test
    void verifyMobile_returns200_whenCodeValid() throws Exception {
        stubValidAccessToken(1L);
        VerifyMobileRequest request = new VerifyMobileRequest();
        request.setCode("123456");

        mockMvc.perform(post("/api/v1/users/me/mobile/verify")
                        .header("Authorization", "Bearer " + VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        verify(mobileOtpService).verifyMobile(1L, "123456");
    }

    @Test
    void verifyMobile_returns400_whenCodeIncorrect() throws Exception {
        stubValidAccessToken(1L);
        VerifyMobileRequest request = new VerifyMobileRequest();
        request.setCode("999999");

        doThrow(new InvalidOtpException("Incorrect code"))
                .when(mobileOtpService).verifyMobile(1L, "999999");

        mockMvc.perform(post("/api/v1/users/me/mobile/verify")
                        .header("Authorization", "Bearer " + VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_OTP"));
    }

    @Test
    void verifyMobile_returns400_whenCodeIsNotSixDigits() throws Exception {
        stubValidAccessToken(1L);
        VerifyMobileRequest request = new VerifyMobileRequest();
        request.setCode("123");

        mockMvc.perform(post("/api/v1/users/me/mobile/verify")
                        .header("Authorization", "Bearer " + VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void verifyMobile_returns401_whenNoAuthorizationHeader() throws Exception {
        VerifyMobileRequest request = new VerifyMobileRequest();
        request.setCode("123456");

        mockMvc.perform(post("/api/v1/users/me/mobile/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void resendMobileVerification_returns200_whenAuthorized() throws Exception {
        stubValidAccessToken(1L);
        when(mobileOtpService.resendOtp(1L)).thenReturn("Verification code sent");

        mockMvc.perform(post("/api/v1/users/me/mobile/verify/resend")
                        .header("Authorization", "Bearer " + VALID_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Verification code sent"));
    }

    @Test
    void resendMobileVerification_returns400_whenNoMobileNumberOnFile() throws Exception {
        stubValidAccessToken(1L);
        when(mobileOtpService.resendOtp(1L))
                .thenThrow(new MobileNumberNotSetException("Add a mobile number to your profile first"));

        mockMvc.perform(post("/api/v1/users/me/mobile/verify/resend")
                        .header("Authorization", "Bearer " + VALID_TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MOBILE_NUMBER_NOT_SET"));
    }

    @Test
    void resendMobileVerification_returns401_whenNoAuthorizationHeader() throws Exception {
        mockMvc.perform(post("/api/v1/users/me/mobile/verify/resend"))
                .andExpect(status().isUnauthorized());
    }
}
