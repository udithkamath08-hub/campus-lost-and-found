package com.campus.lostfound.controller;

import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.service.NotificationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping("/notifications")
    public String notificationsPage(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        model.addAttribute("notifications", notificationService.getUserNotifications(principal.getId()));
        return "notifications/list";
    }

    @PostMapping("/notifications/{id}/read")
    public String markRead(
            @PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal) {
        notificationService.markAsRead(id, principal.getId());
        return "redirect:/notifications";
    }

    @PostMapping("/notifications/read-all")
    public String markAllRead(@AuthenticationPrincipal CustomUserDetails principal) {
        notificationService.markAllAsRead(principal.getId());
        return "redirect:/notifications";
    }
}
