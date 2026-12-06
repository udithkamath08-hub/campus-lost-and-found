package com.campus.lostfound.controller;

import com.campus.lostfound.dto.*;
import com.campus.lostfound.model.*;
import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.service.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
public class ApiController {

    private final UserService userService;
    private final ItemService itemService;
    private final MatchingService matchingService;
    private final ClaimService claimService;
    private final NotificationService notificationService;
    private final AdminService adminService;
    private final QRCodeService qrCodeService;

    public ApiController(
            UserService userService,
            ItemService itemService,
            MatchingService matchingService,
            ClaimService claimService,
            NotificationService notificationService,
            AdminService adminService,
            QRCodeService qrCodeService) {
        this.userService = userService;
        this.itemService = itemService;
        this.matchingService = matchingService;
        this.claimService = claimService;
        this.notificationService = notificationService;
        this.adminService = adminService;
        this.qrCodeService = qrCodeService;
    }

    @PostMapping("/auth/register")
    public ResponseEntity<ApiResponse<UserResponse>> register(@Valid @RequestBody RegisterRequest request) {
        UserResponse user = userService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Account registered successfully.", user));
    }

    @GetMapping("/auth/me")
    public ResponseEntity<ApiResponse<UserResponse>> currentUser(@AuthenticationPrincipal CustomUserDetails principal) {
        UserResponse profile = userService.getProfile(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok(profile));
    }

    @PostMapping(value = "/items", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ItemResponse>> createItemJson(
            @Valid @RequestBody ItemRequest request,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User user = userService.getUserEntityById(principal.getId());
        ItemResponse created = itemService.createItem(request, null, user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Item report created successfully.", created));
    }

    @PostMapping(value = "/items", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ItemResponse>> createItemMultipart(
            @Valid @ModelAttribute ItemRequest request,
            @RequestParam(value = "image", required = false) MultipartFile image,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User user = userService.getUserEntityById(principal.getId());
        ItemResponse created = itemService.createItem(request, image, user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Item report created successfully.", created));
    }

    @GetMapping("/items")
    public ResponseEntity<ApiResponse<PagedResponse<ItemResponse>>> searchItems(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "category", required = false) ItemCategory category,
            @RequestParam(value = "location", required = false) String location,
            @RequestParam(value = "reportType", required = false) ReportType reportType,
            @RequestParam(value = "dateFrom", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(value = "dateTo", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(value = "status", required = false) ItemStatus status,
            @RequestParam(value = "sort", defaultValue = "newest") String sort,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        Page<ItemResponse> results = itemService.searchItems(
                keyword, category, location, reportType, dateFrom, dateTo, status, sort, page, size, false);
        return ResponseEntity.ok(ApiResponse.ok(PagedResponse.from(results)));
    }

    @GetMapping("/items/{id}")
    public ResponseEntity<ApiResponse<ItemResponse>> getItem(
            @PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User user = principal != null ? userService.getUserEntityById(principal.getId()) : null;
        return ResponseEntity.ok(ApiResponse.ok(itemService.getItemDetails(id, user)));
    }

    @PutMapping(value = "/items/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ItemResponse>> updateItemJson(
            @PathVariable String id,
            @Valid @RequestBody ItemRequest request,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User user = userService.getUserEntityById(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Report updated.", itemService.updateItem(id, request, null, user)));
    }

    @PutMapping(value = "/items/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ItemResponse>> updateItemMultipart(
            @PathVariable String id,
            @Valid @ModelAttribute ItemRequest request,
            @RequestParam(value = "image", required = false) MultipartFile image,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User user = userService.getUserEntityById(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Report updated.", itemService.updateItem(id, request, image, user)));
    }

    @DeleteMapping("/items/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteItem(
            @PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User user = userService.getUserEntityById(principal.getId());
        itemService.deleteOrCloseItem(id, user);
        return ResponseEntity.ok(ApiResponse.ok("Report closed/removed.", null));
    }

    @GetMapping("/items/{id}/matches")
    public ResponseEntity<ApiResponse<List<MatchResponse>>> getMatches(
            @PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User currentUser = userService.getUserEntityById(principal.getId());
        Item item = itemService.getItemEntityById(id);
        if (!itemService.canViewPrivateDetails(item, currentUser)) {
            throw new com.campus.lostfound.exception.UnauthorizedException(
                    "You are not authorized to view match suggestions for another user's report.");
        }
        return ResponseEntity.ok(ApiResponse.ok(matchingService.getMatchesForItem(item)));
    }

    @PostMapping(value = "/claims", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ClaimResponse>> submitClaimJson(
            @Valid @RequestBody ClaimRequest request,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User user = userService.getUserEntityById(principal.getId());
        ClaimResponse claim = claimService.submitClaim(request, null, user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Ownership claim submitted.", claim));
    }

    @PostMapping(value = "/claims", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ClaimResponse>> submitClaimMultipart(
            @Valid @ModelAttribute ClaimRequest request,
            @RequestParam(value = "evidence", required = false) MultipartFile evidence,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User user = userService.getUserEntityById(principal.getId());
        ClaimResponse claim = claimService.submitClaim(request, evidence, user);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Ownership claim submitted.", claim));
    }

    @GetMapping("/claims/my")
    public ResponseEntity<ApiResponse<List<ClaimResponse>>> myClaims(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(claimService.getMyClaims(principal.getId())));
    }

    @GetMapping("/notifications")
    public ResponseEntity<ApiResponse<List<NotificationResponse>>> myNotifications(
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(notificationService.getUserNotifications(principal.getId())));
    }

    @PatchMapping("/notifications/{id}/read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markNotificationRead(
            @PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok("Marked as read.",
                notificationService.markAsRead(id, principal.getId())));
    }

    @GetMapping("/admin/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<DashboardStatsResponse>> adminDashboard() {
        return ResponseEntity.ok(ApiResponse.ok(adminService.getAdminStats()));
    }

    @GetMapping("/admin/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<UserResponse>>> adminUsers() {
        return ResponseEntity.ok(ApiResponse.ok(userService.getAllUsers()));
    }

    @GetMapping("/admin/reports")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ItemResponse>>> adminReports() {
        return ResponseEntity.ok(ApiResponse.ok(itemService.getAllReportsForAdmin()));
    }

    @GetMapping("/admin/claims")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ClaimResponse>>> adminClaims(
            @RequestParam(value = "status", required = false) ClaimStatus status) {
        return ResponseEntity.ok(ApiResponse.ok(claimService.getAllClaimsForAdmin(status)));
    }

    @PostMapping("/admin/claims/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ClaimResponse>> approveClaim(
            @PathVariable String id,
            @RequestBody(required = false) ClaimDecisionRequest decision,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User admin = userService.getUserEntityById(principal.getId());
        String remarks = decision != null ? decision.getAdminRemarks() : null;
        return ResponseEntity.ok(ApiResponse.ok("Claim approved.", claimService.approveClaim(id, remarks, admin)));
    }

    @PostMapping("/admin/claims/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ClaimResponse>> rejectClaim(
            @PathVariable String id,
            @RequestBody(required = false) ClaimDecisionRequest decision,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User admin = userService.getUserEntityById(principal.getId());
        String remarks = decision != null ? decision.getAdminRemarks() : null;
        return ResponseEntity.ok(ApiResponse.ok("Claim rejected.", claimService.rejectClaim(id, remarks, admin)));
    }

    @PostMapping("/admin/claims/{id}/complete")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ClaimResponse>> completeClaim(
            @PathVariable String id,
            @RequestBody(required = false) ClaimDecisionRequest decision,
            @AuthenticationPrincipal CustomUserDetails principal) {
        User admin = userService.getUserEntityById(principal.getId());
        String remarks = decision != null ? decision.getAdminRemarks() : null;
        return ResponseEntity.ok(ApiResponse.ok("Item return confirmed.",
                claimService.confirmItemReturn(id, remarks, admin)));
    }

    @PostMapping("/admin/items/{id}/qr/revoke")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> revokeQr(@PathVariable String id) {
        qrCodeService.revokeQrToken(id);
        return ResponseEntity.ok(ApiResponse.ok("QR token revoked.", null));
    }
}
