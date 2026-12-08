package com.billbuddy.backend.features.auth.controller;

import com.billbuddy.backend.features.auth.dto.request.VerifyMobileRequest;
import com.billbuddy.backend.features.auth.service.MobileOtpService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/users/me/mobile")
@Tag(name = "Mobile verification", description = "Verify the mobile number on your profile")
@SecurityRequirement(name = "bearerAuth")
public class MobileVerificationController {

    private final MobileOtpService mobileOtpService;

    public MobileVerificationController(MobileOtpService mobileOtpService) {
        this.mobileOtpService = mobileOtpService;
    }

    @PostMapping("/verify")
    @Operation(summary = "Confirm the code sent by SMS")
    public ResponseEntity<Map<String, String>> verify(@AuthenticationPrincipal Long userId,
                                                      @Valid @RequestBody VerifyMobileRequest request) {
        mobileOtpService.verifyMobile(userId, request.getCode());
        return ResponseEntity.ok(Map.of("message", "Mobile number verified"));
    }

    @PostMapping("/verify/resend")
    @Operation(summary = "Send a new code")
    public ResponseEntity<Map<String, String>> resend(@AuthenticationPrincipal Long userId) {
        return ResponseEntity.ok(Map.of("message", mobileOtpService.resendOtp(userId)));
    }
}
