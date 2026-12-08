package com.billbuddy.backend.features.admin.controller;

import com.billbuddy.backend.features.admin.dto.AdminStatsResponse;
import com.billbuddy.backend.features.admin.dto.AdminUserResponse;
import com.billbuddy.backend.features.admin.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Access is restricted to the "admin" realm role in SecurityConfig.
@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin", description = "Platform administration (admin role only)")
@SecurityRequirement(name = "bearerAuth")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/users")
    @Operation(summary = "Newest 100 users")
    public List<AdminUserResponse> users() {
        return adminService.newestUsers();
    }

    @GetMapping("/stats")
    @Operation(summary = "Totals")
    public AdminStatsResponse stats() {
        return adminService.stats();
    }
}
