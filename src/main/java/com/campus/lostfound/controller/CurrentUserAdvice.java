package com.campus.lostfound.controller;

import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.service.NotificationService;
import com.campus.lostfound.service.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class CurrentUserAdvice {

    private final UserService userService;
    private final NotificationService notificationService;

    public CurrentUserAdvice(UserService userService, NotificationService notificationService) {
        this.userService = userService;
        this.notificationService = notificationService;
    }

    @ModelAttribute("currentUser")
    public User currentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof CustomUserDetails details) {
            try {
                return userService.getUserEntityById(details.getId());
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    @ModelAttribute("unreadNotificationCount")
    public long unreadNotificationCount(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return 0L;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof CustomUserDetails details) {
            return notificationService.getUnreadCount(details.getId());
        }
        return 0L;
    }

    @ModelAttribute("isAdmin")
    public boolean isAdmin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        Object principal = authentication.getPrincipal();
        return principal instanceof CustomUserDetails details && details.getRole() == Role.ADMIN;
    }

    @ModelAttribute("isStaff")
    public boolean isStaff(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        Object principal = authentication.getPrincipal();
        return principal instanceof CustomUserDetails details
                && (details.getRole() == Role.ADMIN || details.getRole() == Role.CAMPUS_SECURITY);
    }
}
