package com.campus.lostfound.controller;

import com.campus.lostfound.dto.ClaimResponse;
import com.campus.lostfound.dto.ItemResponse;
import com.campus.lostfound.dto.StaffAccountRequest;
import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.DuplicateResourceException;
import com.campus.lostfound.model.ClaimStatus;
import com.campus.lostfound.model.EmailStatus;
import com.campus.lostfound.model.MatchConfidence;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.SmsStatus;
import com.campus.lostfound.model.User;
import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.service.AdminService;
import com.campus.lostfound.service.AuditLogService;
import com.campus.lostfound.service.ClaimService;
import com.campus.lostfound.service.EmailNotificationService;
import com.campus.lostfound.service.InstitutionalDirectoryService;
import com.campus.lostfound.service.ItemService;
import com.campus.lostfound.service.MatchingService;
import com.campus.lostfound.service.QRCodeService;
import com.campus.lostfound.service.SmsNotificationService;
import com.campus.lostfound.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Base64;
import java.util.List;

@Controller
@RequestMapping("/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'CAMPUS_SECURITY')")
public class AdminController {

    private final AdminService adminService;
    private final UserService userService;
    private final ItemService itemService;
    private final ClaimService claimService;
    private final QRCodeService qrCodeService;
    private final MatchingService matchingService;
    private final EmailNotificationService emailNotificationService;
    private final SmsNotificationService smsNotificationService;
    private final InstitutionalDirectoryService directoryService;
    private final AuditLogService auditLogService;

    public AdminController(
            AdminService adminService,
            UserService userService,
            ItemService itemService,
            ClaimService claimService,
            QRCodeService qrCodeService,
            MatchingService matchingService,
            EmailNotificationService emailNotificationService,
            SmsNotificationService smsNotificationService,
            InstitutionalDirectoryService directoryService,
            AuditLogService auditLogService) {
        this.adminService = adminService;
        this.userService = userService;
        this.itemService = itemService;
        this.claimService = claimService;
        this.qrCodeService = qrCodeService;
        this.matchingService = matchingService;
        this.emailNotificationService = emailNotificationService;
        this.smsNotificationService = smsNotificationService;
        this.directoryService = directoryService;
        this.auditLogService = auditLogService;
    }

    @GetMapping("/dashboard")
    public String adminDashboard(Model model) {
        model.addAttribute("stats", adminService.getAdminStats());
        model.addAttribute("recentClaims", claimService.getAllClaimsForAdmin(null).stream().limit(5).toList());
        model.addAttribute("recentReports", itemService.getAllReportsForAdmin().stream().limit(6).toList());
        model.addAttribute("emailConfigured", emailNotificationService.isConfigured());
        model.addAttribute("emailConfigStatus", emailNotificationService.getConfigurationStatusMessage());
        model.addAttribute("smsConfigured", smsNotificationService.isConfigured());
        model.addAttribute("smsConfigStatus", smsNotificationService.getConfigurationStatusMessage());
        model.addAttribute("failedEmailsCount", emailNotificationService.countByStatus(EmailStatus.FAILED));
        model.addAttribute("failedSmsCount", smsNotificationService.countByStatus(SmsStatus.FAILED));
        model.addAttribute("pendingApprovalsCount", userService.getPendingApprovalUsers().size());
        model.addAttribute("mediumMatchesCount", matchingService.getAllMatchesForAdmin(MatchConfidence.MEDIUM).size());
        return "admin/dashboard";
    }

    @GetMapping("/matches")
    public String reviewMatches(
            @RequestParam(value = "confidence", required = false) MatchConfidence confidence,
            Model model) {
        model.addAttribute("matches", matchingService.getAllMatchesForAdmin(confidence));
        model.addAttribute("selectedConfidence", confidence);
        model.addAttribute("confidenceLevels", new MatchConfidence[]{MatchConfidence.HIGH, MatchConfidence.MEDIUM});
        return "admin/matches";
    }

    @GetMapping("/emails")
    public String notificationLogsPage(Model model) {
        model.addAttribute("emailConfigured", emailNotificationService.isConfigured());
        model.addAttribute("emailConfigStatus", emailNotificationService.getConfigurationStatusMessage());
        model.addAttribute("smsConfigured", smsNotificationService.isConfigured());
        model.addAttribute("smsConfigStatus", smsNotificationService.getConfigurationStatusMessage());
        model.addAttribute("emailLogs", emailNotificationService.getAllEmailLogs());
        model.addAttribute("smsLogs", smsNotificationService.getAllSmsLogs());
        model.addAttribute("failedVerifications", auditLogService.getRecentFailedVerifications());
        model.addAttribute("auditLogs", auditLogService.getRecentAuditLogs());
        return "admin/emails";
    }

    @PostMapping("/emails/{id}/retry")
    public String retryEmail(@PathVariable String id, RedirectAttributes redirectAttributes) {
        try {
            var updated = emailNotificationService.retryEmailNotification(id);
            if ("SENT".equals(updated.getStatus().name())) {
                redirectAttributes.addFlashAttribute("successMessage", "Email delivered successfully.");
            } else {
                redirectAttributes.addFlashAttribute("errorMessage", "Retry failed: " + updated.getErrorMessage());
            }
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/emails";
    }

    @PostMapping("/sms/{id}/retry")
    public String retrySms(@PathVariable String id, RedirectAttributes redirectAttributes) {
        try {
            var updated = smsNotificationService.retrySmsNotification(id);
            if ("SENT".equals(updated.getStatus().name())) {
                redirectAttributes.addFlashAttribute("successMessage", "SMS delivered successfully.");
            } else {
                redirectAttributes.addFlashAttribute("errorMessage", "SMS retry failed: " + updated.getErrorMessage());
            }
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/emails";
    }

    @GetMapping("/claims")
    public String manageClaims(
            @RequestParam(value = "status", required = false) ClaimStatus status,
            Model model) {
        model.addAttribute("claims", claimService.getAllClaimsForAdmin(status));
        model.addAttribute("selectedStatus", status);
        model.addAttribute("claimStatuses", ClaimStatus.values());
        return "admin/claims";
    }

    @GetMapping("/claims/{id}")
    public String reviewClaimPage(
            @PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal,
            Model model) {
        User staff = userService.getUserEntityById(principal.getId());
        ClaimResponse claim = claimService.getClaimById(id, staff);
        ItemResponse item = itemService.getItemDetails(claim.getItemId(), staff);
        model.addAttribute("claim", claim);
        model.addAttribute("item", item);
        return "admin/claim-review";
    }

    @PostMapping("/claims/{id}/review")
    public String markUnderReview(
            @PathVariable String id,
            @RequestParam(value = "adminRemarks", required = false) String adminRemarks,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            User staff = userService.getUserEntityById(principal.getId());
            claimService.markUnderReview(id, adminRemarks, staff);
            redirectAttributes.addFlashAttribute("successMessage", "Claim marked as Under Review.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/claims/" + id;
    }

    @PostMapping("/claims/{id}/approve")
    public String approveClaim(
            @PathVariable String id,
            @RequestParam(value = "adminRemarks", required = false) String adminRemarks,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            User staff = userService.getUserEntityById(principal.getId());
            claimService.approveClaim(id, adminRemarks, staff);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Claim approved! A one-time Handover OTP has been generated and sent to the claimant.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/claims/" + id;
    }

    @PostMapping("/claims/{id}/reject")
    public String rejectClaim(
            @PathVariable String id,
            @RequestParam(value = "adminRemarks", required = false) String adminRemarks,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            User staff = userService.getUserEntityById(principal.getId());
            claimService.rejectClaim(id, adminRemarks, staff);
            redirectAttributes.addFlashAttribute("successMessage", "Claim rejected and claimant notified.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/claims/" + id;
    }

    @PostMapping("/claims/{id}/verify-handover")
    public String verifyHandoverOtp(
            @PathVariable String id,
            @RequestParam("handoverOtp") String handoverOtp,
            @RequestParam(value = "adminRemarks", required = false) String adminRemarks,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            User staff = userService.getUserEntityById(principal.getId());
            claimService.verifyHandoverOtpAndComplete(id, handoverOtp, adminRemarks, staff);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Handover OTP verified! Item return completed and status marked RECOVERED.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/claims/" + id;
    }

    @PostMapping("/claims/{id}/complete")
    public String confirmItemReturn(
            @PathVariable String id,
            @RequestParam(value = "handoverOtp", required = false) String handoverOtp,
            @RequestParam(value = "adminRemarks", required = false) String adminRemarks,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            User staff = userService.getUserEntityById(principal.getId());
            if (handoverOtp != null && !handoverOtp.isBlank()) {
                claimService.verifyHandoverOtpAndComplete(id, handoverOtp, adminRemarks, staff);
            } else {
                claimService.confirmItemReturn(id, adminRemarks, staff);
            }
            redirectAttributes.addFlashAttribute("successMessage",
                    "Item return confirmed! Report status updated to RECOVERED.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/claims/" + id;
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public String manageUsers(Model model) {
        model.addAttribute("users", userService.getAllUsers());
        model.addAttribute("pendingUsers", userService.getPendingApprovalUsers());
        model.addAttribute("directoryEntries", directoryService.getAllDirectoryEntries());
        model.addAttribute("staffForm", new StaffAccountRequest());
        return "admin/users";
    }

    @PostMapping("/users/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public String approveUserAccount(
            @PathVariable String id,
            @RequestParam(value = "remarks", required = false) String remarks,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        User admin = userService.getUserEntityById(principal.getId());
        userService.approveAccount(id, remarks, admin);
        redirectAttributes.addFlashAttribute("successMessage", "User account verified and approved.");
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public String rejectUserAccount(
            @PathVariable String id,
            @RequestParam(value = "remarks", required = false) String remarks,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            User admin = userService.getUserEntityById(principal.getId());
            userService.rejectAccount(id, remarks, admin);
            redirectAttributes.addFlashAttribute("successMessage", "User account rejected.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/create-staff")
    @PreAuthorize("hasRole('ADMIN')")
    public String createStaffAccount(
            @Valid @ModelAttribute("staffForm") StaffAccountRequest staffForm,
            BindingResult bindingResult,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please fill valid staff account details.");
            return "redirect:/admin/users";
        }
        try {
            User admin = userService.getUserEntityById(principal.getId());
            userService.createStaffAccount(staffForm, admin);
            redirectAttributes.addFlashAttribute("successMessage", "Staff account created.");
        } catch (BadRequestException | DuplicateResourceException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/directory/add")
    @PreAuthorize("hasRole('ADMIN')")
    public String addDirectoryEntry(
            @RequestParam("role") Role role,
            @RequestParam(value = "institutionalId", required = false) String institutionalId,
            @RequestParam("email") String email,
            @RequestParam("fullName") String fullName,
            @RequestParam(value = "department", required = false) String department,
            RedirectAttributes redirectAttributes) {
        try {
            directoryService.addDirectoryEntry(role, institutionalId, email, fullName, department);
            redirectAttributes.addFlashAttribute("successMessage", "Authorized BMSCE directory entry added.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/toggle")
    @PreAuthorize("hasRole('ADMIN')")
    public String toggleUserStatus(
            @PathVariable String id,
            @RequestParam("enabled") boolean enabled,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            userService.setUserEnabled(id, enabled, principal.getId());
            redirectAttributes.addFlashAttribute("successMessage",
                    enabled ? "User account activated." : "User account suspended.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @GetMapping("/reports")
    public String manageReports(
            @RequestParam(value = "type", required = false) ReportType type,
            Model model) {
        List<ItemResponse> reports = itemService.getAllReportsForAdmin();
        if (type != null) {
            reports = reports.stream().filter(r -> r.getReportType() == type).toList();
        }
        model.addAttribute("reports", reports);
        model.addAttribute("selectedType", type);
        return "admin/reports";
    }

    @PostMapping("/reports/{id}/remove")
    public String removeReport(
            @PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            User admin = userService.getUserEntityById(principal.getId());
            itemService.deleteOrCloseItem(id, admin);
            redirectAttributes.addFlashAttribute("successMessage", "Report removed from public listings.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/reports";
    }

    @GetMapping("/qr")
    public String qrManagementPage(Model model) {
        List<ItemResponse> foundReports = itemService.getAllReportsForAdmin().stream()
                .filter(r -> r.getReportType() == ReportType.FOUND)
                .toList();
        model.addAttribute("foundReports", foundReports);
        return "admin/qr-management";
    }

    @PostMapping("/qr/{id}/generate")
    public String generateQrForItem(
            @PathVariable String id,
            RedirectAttributes redirectAttributes) {
        QRCodeService.GeneratedQrResult qrResult = qrCodeService.generateQrForFoundItem(id);
        redirectAttributes.addFlashAttribute("generatedQrBase64", Base64.getEncoder().encodeToString(qrResult.pngBytes()));
        redirectAttributes.addFlashAttribute("generatedQrReportCode", qrResult.reportCode());
        redirectAttributes.addFlashAttribute("generatedQrUrl", qrResult.verificationUrl());
        redirectAttributes.addFlashAttribute("generatedQrExpiresAt", qrResult.expiresAt());
        redirectAttributes.addFlashAttribute("successMessage",
                "QR verification tag generated for " + qrResult.reportCode() + ".");
        return "redirect:/admin/qr";
    }

    @PostMapping("/qr/{id}/revoke")
    public String revokeQrForItem(
            @PathVariable String id,
            RedirectAttributes redirectAttributes) {
        qrCodeService.revokeQrToken(id);
        redirectAttributes.addFlashAttribute("successMessage", "QR verification token revoked.");
        return "redirect:/admin/qr";
    }
}
