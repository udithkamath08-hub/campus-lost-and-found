package com.campus.lostfound.controller;

import com.campus.lostfound.dto.NotificationPreferencesRequest;
import com.campus.lostfound.dto.ProfileUpdateRequest;
import com.campus.lostfound.dto.RegisterRequest;
import com.campus.lostfound.dto.UserResponse;
import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.DuplicateResourceException;
import com.campus.lostfound.exception.ResourceNotFoundException;
import com.campus.lostfound.exception.UnauthorizedException;
import com.campus.lostfound.model.AccountApprovalStatus;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.service.EmailNotificationService;
import com.campus.lostfound.service.SmsNotificationService;
import com.campus.lostfound.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final UserService userService;
    private final EmailNotificationService emailNotificationService;
    private final SmsNotificationService smsNotificationService;

    public AuthController(
            UserService userService,
            EmailNotificationService emailNotificationService,
            SmsNotificationService smsNotificationService) {
        this.userService = userService;
        this.emailNotificationService = emailNotificationService;
        this.smsNotificationService = smsNotificationService;
    }

    @GetMapping("/login")
    public String loginPage(@RequestParam(value = "next", required = false) String next, Model model) {
        model.addAttribute("next", next);
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerPage(
            @RequestParam(value = "type", defaultValue = "STUDENT") String type,
            Model model) {
        if (!model.containsAttribute("registerRequest")) {
            RegisterRequest req = new RegisterRequest();
            req.setRole("FACULTY".equalsIgnoreCase(type) ? Role.FACULTY : Role.STUDENT);
            model.addAttribute("registerRequest", req);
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
            UserResponse created = userService.register(registerRequest);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Registration submitted! Please enter the 6-digit OTP sent to " + created.getEmail() + ".");
            return "redirect:/verify-email?email=" + created.getEmail();
        } catch (DuplicateResourceException | BadRequestException | UnauthorizedException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            return "auth/register";
        }
    }

    @GetMapping("/verify-email")
    public String verifyEmailPage(@RequestParam(value = "email", required = false) String email, Model model) {
        model.addAttribute("email", email);
        model.addAttribute("emailConfigured", emailNotificationService.isConfigured());
        return "auth/verify-email";
    }

    @PostMapping("/verify-email")
    public String verifyEmailOtp(
            @RequestParam("email") String email,
            @RequestParam("otp") String otp,
            RedirectAttributes redirectAttributes) {
        try {
            UserResponse verified = userService.verifyEmailOtp(email, otp);
            if (verified.getApprovalStatus() == AccountApprovalStatus.APPROVED) {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Email & BMSCE directory verified! You can now sign in.");
                return "redirect:/login?verified=true";
            }
            redirectAttributes.addFlashAttribute("successMessage",
                    "Email verified! Your institutional ID is pending administrator approval before sign-in.");
            return "redirect:/login?pending_approval=true";
        } catch (BadRequestException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/verify-email?email=" + (email != null ? email.trim() : "");
        }
    }

    @PostMapping("/resend-otp")
    public String resendEmailOtp(
            @RequestParam("email") String email,
            RedirectAttributes redirectAttributes) {
        try {
            userService.resendEmailOtp(email);
            redirectAttributes.addFlashAttribute("successMessage",
                    "A new verification OTP has been issued for " + email.trim() + ".");
        } catch (BadRequestException | ResourceNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/verify-email?email=" + (email != null ? email.trim() : "");
    }

    @GetMapping("/profile")
    public String profilePage(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        User user = userService.getUserEntityById(principal.getId());
        ProfileUpdateRequest form = new ProfileUpdateRequest();
        form.setName(user.getName());
        form.setDepartment(user.getDepartment());
        form.setPhone(user.getPhone());

        NotificationPreferencesRequest prefsForm = new NotificationPreferencesRequest();
        prefsForm.setEmailNotificationsEnabled(user.isEmailNotificationsEnabled());
        prefsForm.setSmsNotificationsEnabled(user.isSmsNotificationsEnabled());

        model.addAttribute("profileForm", form);
        model.addAttribute("prefsForm", prefsForm);
        model.addAttribute("user", user);
        model.addAttribute("smsConfigured", smsNotificationService.isConfigured());
        model.addAttribute("smsConfigStatus", smsNotificationService.getConfigurationStatusMessage());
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
            model.addAttribute("prefsForm", new NotificationPreferencesRequest());
            model.addAttribute("smsConfigured", smsNotificationService.isConfigured());
            model.addAttribute("smsConfigStatus", smsNotificationService.getConfigurationStatusMessage());
            return "profile/profile";
        }
        userService.updateProfile(principal.getId(), profileForm);
        redirectAttributes.addFlashAttribute("successMessage", "Profile updated successfully.");
        return "redirect:/profile";
    }

    @PostMapping("/profile/preferences")
    public String updateNotificationPreferences(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(value = "emailNotificationsEnabled", defaultValue = "false") boolean emailOn,
            @RequestParam(value = "smsNotificationsEnabled", defaultValue = "false") boolean smsOn,
            RedirectAttributes redirectAttributes) {
        try {
            NotificationPreferencesRequest req = new NotificationPreferencesRequest();
            req.setEmailNotificationsEnabled(emailOn);
            req.setSmsNotificationsEnabled(smsOn);
            userService.updateNotificationPreferences(principal.getId(), req);
            redirectAttributes.addFlashAttribute("successMessage", "Notification preferences saved.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/profile";
    }

    @PostMapping("/profile/mobile/send-otp")
    public String sendMobileOtp(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam("phone") String phone,
            @RequestParam(value = "smsConsent", defaultValue = "false") boolean smsConsent,
            RedirectAttributes redirectAttributes) {
        try {
            userService.sendMobileVerificationOtp(principal.getId(), phone, smsConsent);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Mobile verification OTP sent. Enter the 6-digit code below to enable SMS match alerts.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/profile";
    }

    @PostMapping("/profile/mobile/verify-otp")
    public String verifyMobileOtp(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam("phone") String phone,
            @RequestParam("otp") String otp,
            RedirectAttributes redirectAttributes) {
        try {
            userService.verifyMobileOtp(principal.getId(), phone, otp);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Mobile number verified! SMS match alerts are now enabled.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/profile";
    }
}
