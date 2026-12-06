package com.campus.lostfound.controller;

import com.campus.lostfound.dto.DashboardStatsResponse;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.service.AdminService;
import com.campus.lostfound.service.ClaimService;
import com.campus.lostfound.service.ItemService;
import com.campus.lostfound.service.MatchingService;
import com.campus.lostfound.service.NotificationService;
import com.campus.lostfound.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {

    private final UserService userService;
    private final AdminService adminService;
    private final ItemService itemService;
    private final MatchingService matchingService;
    private final ClaimService claimService;
    private final NotificationService notificationService;

    public DashboardController(
            UserService userService,
            AdminService adminService,
            ItemService itemService,
            MatchingService matchingService,
            ClaimService claimService,
            NotificationService notificationService) {
        this.userService = userService;
        this.adminService = adminService;
        this.itemService = itemService;
        this.matchingService = matchingService;
        this.claimService = claimService;
        this.notificationService = notificationService;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        User user = userService.getUserEntityById(principal.getId());
        if (user.getRole() == Role.ADMIN || user.getRole() == Role.CAMPUS_SECURITY) {
            return "redirect:/admin/dashboard";
        }

        DashboardStatsResponse stats = adminService.getUserDashboardStats(user.getId());
        model.addAttribute("user", user);
        model.addAttribute("stats", stats);
        model.addAttribute("myReports", itemService.getMyReports(user.getId()).stream().limit(4).toList());
        model.addAttribute("recentItems", itemService.getRecentItems());
        model.addAttribute("topMatches", matchingService.getMatchesForUser(user.getId()).stream().limit(4).toList());
        model.addAttribute("myClaims", claimService.getMyClaims(user.getId()).stream().limit(4).toList());
        model.addAttribute("recentNotifications", notificationService.getRecentNotifications(user.getId()));

        if (user.getRole() == Role.FACULTY) {
            return "dashboard/faculty";
        }
        return "dashboard/student";
    }
}
