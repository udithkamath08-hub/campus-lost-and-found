package com.campus.lostfound.controller;

import com.campus.lostfound.service.AdminService;
import com.campus.lostfound.service.ItemService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    private final AdminService adminService;
    private final ItemService itemService;

    public HomeController(AdminService adminService, ItemService itemService) {
        this.adminService = adminService;
        this.itemService = itemService;
    }

    @GetMapping("/")
    public String landingPage(Model model) {
        model.addAttribute("stats", adminService.getAdminStats());
        model.addAttribute("recentItems", itemService.getRecentItems());
        return "index";
    }

    @GetMapping("/access-denied")
    public String accessDenied(Model model) {
        model.addAttribute("statusCode", 403);
        model.addAttribute("errorTitle", "Access Denied");
        model.addAttribute("errorMessage", "You do not have permission to access this area.");
        return "error/error";
    }
}
