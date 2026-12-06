package com.campus.lostfound.controller;

import com.campus.lostfound.dto.ProfileUpdateRequest;
import com.campus.lostfound.dto.RegisterRequest;
import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.DuplicateResourceException;
import com.campus.lostfound.exception.UnauthorizedException;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/login")
    public String loginPage() {
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerPage(Model model) {
        if (!model.containsAttribute("registerRequest")) {
            model.addAttribute("registerRequest", new RegisterRequest());
        }
        model.addAttribute("allowedRoles", new Role[]{Role.STUDENT, Role.FACULTY});
        return "auth/register";
    }

    @PostMapping("/register")
    public String handleRegister(
            @Valid @ModelAttribute("registerRequest") RegisterRequest registerRequest,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {

        model.addAttribute("allowedRoles", new Role[]{Role.STUDENT, Role.FACULTY});
        if (bindingResult.hasErrors()) {
            return "auth/register";
        }

        try {
            userService.register(registerRequest);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Account created successfully! Please sign in with your college email.");
            return "redirect:/login?registered=true";
        } catch (DuplicateResourceException | BadRequestException | UnauthorizedException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            return "auth/register";
        }
    }

    @GetMapping("/profile")
    public String profilePage(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        User user = userService.getUserEntityById(principal.getId());
        ProfileUpdateRequest form = new ProfileUpdateRequest();
        form.setName(user.getName());
        form.setDepartment(user.getDepartment());
        form.setPhone(user.getPhone());

        model.addAttribute("profileForm", form);
        model.addAttribute("user", user);
        return "profile/profile";
    }

    @PostMapping("/profile")
    public String updateProfile(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @ModelAttribute("profileForm") ProfileUpdateRequest profileForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        User user = userService.getUserEntityById(principal.getId());
        if (bindingResult.hasErrors()) {
            model.addAttribute("user", user);
            return "profile/profile";
        }
        userService.updateProfile(principal.getId(), profileForm);
        redirectAttributes.addFlashAttribute("successMessage", "Profile updated successfully.");
        return "redirect:/profile";
    }
}
