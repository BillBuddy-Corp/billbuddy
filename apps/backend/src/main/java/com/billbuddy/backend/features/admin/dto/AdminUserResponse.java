package com.billbuddy.backend.features.admin.dto;

import java.time.LocalDateTime;

public record AdminUserResponse(Long id, String fullName, String email, boolean linkedToKeycloak,
                                LocalDateTime createdAt) {
}
