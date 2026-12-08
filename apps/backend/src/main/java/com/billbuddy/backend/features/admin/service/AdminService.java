package com.billbuddy.backend.features.admin.service;

import com.billbuddy.backend.features.admin.dto.AdminStatsResponse;
import com.billbuddy.backend.features.admin.dto.AdminUserResponse;
import com.billbuddy.backend.features.auth.repository.UserRepository;
import com.billbuddy.backend.features.expenses.repository.ExpenseRepository;
import com.billbuddy.backend.features.groups.repository.GroupRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AdminService {

    private static final int MAX_USERS = 100;

    private final UserRepository userRepository;
    private final GroupRepository groupRepository;
    private final ExpenseRepository expenseRepository;

    public AdminService(UserRepository userRepository, GroupRepository groupRepository,
                        ExpenseRepository expenseRepository) {
        this.userRepository = userRepository;
        this.groupRepository = groupRepository;
        this.expenseRepository = expenseRepository;
    }

    public List<AdminUserResponse> newestUsers() {
        return userRepository
                .findAll(PageRequest.of(0, MAX_USERS, Sort.by(Sort.Direction.DESC, "id")))
                .map(user -> new AdminUserResponse(user.getId(), user.getFullName(), user.getEmail(),
                        user.getKeycloakSubject() != null, user.getCreatedAt()))
                .getContent();
    }

    public AdminStatsResponse stats() {
        return new AdminStatsResponse(userRepository.count(), groupRepository.count(), expenseRepository.count());
    }
}
