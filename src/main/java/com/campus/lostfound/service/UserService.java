package com.campus.lostfound.service;

import com.campus.lostfound.dto.ProfileUpdateRequest;
import com.campus.lostfound.dto.RegisterRequest;
import com.campus.lostfound.dto.UserResponse;
import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.DuplicateResourceException;
import com.campus.lostfound.exception.ResourceNotFoundException;
import com.campus.lostfound.exception.UnauthorizedException;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.UserRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public UserResponse register(RegisterRequest request) {
        if (request.getRole() == Role.ADMIN) {
            throw new UnauthorizedException("Self-registration as an administrator is not permitted.");
        }
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Password and confirm password do not match.");
        }

        String normalizedEmail = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email address already exists.");
        }

        User user = new User();
        user.setName(request.getName().trim());
        user.setEmail(normalizedEmail);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole(request.getRole());
        user.setEnabled(true);
        if (request.getDepartment() != null && !request.getDepartment().isBlank()) {
            user.setDepartment(request.getDepartment().trim());
        }
        if (request.getPhone() != null && !request.getPhone().isBlank()) {
            user.setPhone(request.getPhone().trim());
        }

        try {
            User saved = userRepository.save(user);
            return UserResponse.fromUser(saved);
        } catch (DuplicateKeyException ex) {
            throw new DuplicateResourceException("An account with this email address already exists.");
        }
    }

    public User getUserEntityById(String id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    public User getUserEntityByEmail(String email) {
        return userRepository.findByEmail(email.trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    public UserResponse getProfile(String userId) {
        return UserResponse.fromUser(getUserEntityById(userId));
    }

    public UserResponse updateProfile(String userId, ProfileUpdateRequest request) {
        User user = getUserEntityById(userId);
        user.setName(request.getName().trim());
        user.setDepartment(request.getDepartment() != null ? request.getDepartment().trim() : null);
        user.setPhone(request.getPhone() != null ? request.getPhone().trim() : null);
        return UserResponse.fromUser(userRepository.save(user));
    }

    public List<UserResponse> getAllUsers() {
        return userRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(UserResponse::fromUser)
                .toList();
    }

    public UserResponse setUserEnabled(String targetUserId, boolean enabled, String currentAdminId) {
        if (targetUserId.equals(currentAdminId) && !enabled) {
            throw new BadRequestException("Administrators cannot suspend their own account.");
        }
        User user = getUserEntityById(targetUserId);
        user.setEnabled(enabled);
        return UserResponse.fromUser(userRepository.save(user));
    }
}
