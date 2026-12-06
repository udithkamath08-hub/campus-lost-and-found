package com.campus.lostfound.controller;

import com.campus.lostfound.dto.ClaimResponse;
import com.campus.lostfound.dto.ItemResponse;
import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.model.ClaimStatus;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.model.User;
import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.service.AdminService;
import com.campus.lostfound.service.ClaimService;
import com.campus.lostfound.service.ItemService;
import com.campus.lostfound.service.QRCodeService;
import com.campus.lostfound.service.UserService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Base64;
import java.util.List;

@Controller
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;
    private final UserService userService;
    private final ItemService itemService;
    private final ClaimService claimService;
    private final QRCodeService qrCodeService;

    public AdminController(
            AdminService adminService,
            UserService userService,
            ItemService itemService,
            ClaimService claimService,
            QRCodeService qrCodeService) {
        this.adminService = adminService;
        this.userService = userService;
        this.itemService = itemService;
        this.claimService = claimService;
        this.qrCodeService = qrCodeService;
    }

    @GetMapping("/dashboard")
    public String adminDashboard(Model model) {
        model.addAttribute("stats", adminService.getAdminStats());
        model.addAttribute("recentClaims", claimService.getAllClaimsForAdmin(null).stream().limit(5).toList());
        model.addAttribute("recentReports", itemService.getAllReportsForAdmin().stream().limit(6).toList());
        return "admin/dashboard";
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
        User admin = userService.getUserEntityById(principal.getId());
        ClaimResponse claim = claimService.getClaimById(id, admin);
        ItemResponse item = itemService.getItemDetails(claim.getItemId(), admin);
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
            User admin = userService.getUserEntityById(principal.getId());
            claimService.markUnderReview(id, adminRemarks, admin);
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
            User admin = userService.getUserEntityById(principal.getId());
            claimService.approveClaim(id, adminRemarks, admin);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Claim approved! The claimant has been notified for pickup verification.");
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
            User admin = userService.getUserEntityById(principal.getId());
            claimService.rejectClaim(id, adminRemarks, admin);
            redirectAttributes.addFlashAttribute("successMessage", "Claim rejected and claimant notified.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/claims/" + id;
    }

    @PostMapping("/claims/{id}/complete")
    public String confirmItemReturn(
            @PathVariable String id,
            @RequestParam(value = "adminRemarks", required = false) String adminRemarks,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        try {
            User admin = userService.getUserEntityById(principal.getId());
            claimService.confirmItemReturn(id, adminRemarks, admin);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Item return confirmed! Report status updated to RECOVERED.");
        } catch (BadRequestException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/claims/" + id;
    }

    @GetMapping("/users")
    public String manageUsers(Model model) {
        model.addAttribute("users", userService.getAllUsers());
        return "admin/users";
    }

    @PostMapping("/users/{id}/toggle")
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
