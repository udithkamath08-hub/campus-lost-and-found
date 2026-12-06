package com.campus.lostfound.controller;

import com.campus.lostfound.dto.ClaimRequest;
import com.campus.lostfound.dto.ItemRequest;
import com.campus.lostfound.dto.ItemResponse;
import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.UnauthorizedException;
import com.campus.lostfound.model.CustodyType;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.service.ClaimService;
import com.campus.lostfound.service.FileStorageService;
import com.campus.lostfound.service.ItemService;
import com.campus.lostfound.service.MatchingService;
import com.campus.lostfound.service.UserService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

@Controller
public class ItemController {

    private final ItemService itemService;
    private final UserService userService;
    private final MatchingService matchingService;
    private final FileStorageService fileStorageService;
    private final ClaimService claimService;

    public ItemController(
            ItemService itemService,
            UserService userService,
            MatchingService matchingService,
            FileStorageService fileStorageService,
            ClaimService claimService) {
        this.itemService = itemService;
        this.userService = userService;
        this.matchingService = matchingService;
        this.fileStorageService = fileStorageService;
        this.claimService = claimService;
    }

    @GetMapping("/report-lost")
    public String reportLostForm(Model model) {
        ItemRequest req = new ItemRequest();
        req.setReportType(ReportType.LOST);
        req.setReportDate(LocalDate.now());
        model.addAttribute("itemRequest", req);
        model.addAttribute("categories", ItemCategory.values());
        return "items/report-lost";
    }

    @PostMapping("/report-lost")
    public String submitLostItem(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @ModelAttribute("itemRequest") ItemRequest itemRequest,
            BindingResult bindingResult,
            @RequestParam(value = "image", required = false) MultipartFile image,
            Model model,
            RedirectAttributes redirectAttributes) {
        itemRequest.setReportType(ReportType.LOST);
        model.addAttribute("categories", ItemCategory.values());

        if (bindingResult.hasErrors()) {
            return "items/report-lost";
        }

        try {
            User user = userService.getUserEntityById(principal.getId());
            ItemResponse created = itemService.createItem(itemRequest, image, user);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Lost item report submitted! Report ID: " + created.getReportCode());
            return "redirect:/items/" + created.getId();
        } catch (BadRequestException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            return "items/report-lost";
        }
    }

    @GetMapping("/report-found")
    public String reportFoundForm(Model model) {
        ItemRequest req = new ItemRequest();
        req.setReportType(ReportType.FOUND);
        req.setReportDate(LocalDate.now());
        req.setCustodyType(CustodyType.HELD_BY_FINDER);
        model.addAttribute("itemRequest", req);
        model.addAttribute("categories", ItemCategory.values());
        model.addAttribute("custodyTypes", CustodyType.values());
        return "items/report-found";
    }

    @PostMapping("/report-found")
    public String submitFoundItem(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @ModelAttribute("itemRequest") ItemRequest itemRequest,
            BindingResult bindingResult,
            @RequestParam(value = "image", required = false) MultipartFile image,
            Model model,
            RedirectAttributes redirectAttributes) {
        itemRequest.setReportType(ReportType.FOUND);
        model.addAttribute("categories", ItemCategory.values());
        model.addAttribute("custodyTypes", CustodyType.values());

        if (bindingResult.hasErrors()) {
            return "items/report-found";
        }

        try {
            User user = userService.getUserEntityById(principal.getId());
            ItemResponse created = itemService.createItem(itemRequest, image, user);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Found item report submitted! Report ID: " + created.getReportCode());
            return "redirect:/items/" + created.getId();
        } catch (BadRequestException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            return "items/report-found";
        }
    }

    @GetMapping("/browse")
    public String browseItems(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "category", required = false) ItemCategory category,
            @RequestParam(value = "location", required = false) String location,
            @RequestParam(value = "reportType", required = false) ReportType reportType,
            @RequestParam(value = "dateFrom", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(value = "dateTo", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(value = "status", required = false) ItemStatus status,
            @RequestParam(value = "sort", defaultValue = "newest") String sort,
            @RequestParam(value = "page", defaultValue = "0") int page,
            Model model) {

        Page<ItemResponse> itemsPage = itemService.searchItems(
                keyword, category, location, reportType, dateFrom, dateTo, status, sort, page, 9, false);

        model.addAttribute("itemsPage", itemsPage);
        model.addAttribute("categories", ItemCategory.values());
        model.addAttribute("reportTypes", ReportType.values());
        model.addAttribute("statuses", new ItemStatus[]{ItemStatus.OPEN, ItemStatus.CLAIMED, ItemStatus.RECOVERED, ItemStatus.CLOSED});
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedCategory", category);
        model.addAttribute("location", location);
        model.addAttribute("selectedType", reportType);
        model.addAttribute("dateFrom", dateFrom);
        model.addAttribute("dateTo", dateTo);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("sort", sort);
        return "items/browse";
    }

    @GetMapping("/items/{id}")
    public String itemDetails(
            @PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal,
            Model model) {
        User currentUser = principal != null ? userService.getUserEntityById(principal.getId()) : null;
        Item item = itemService.getItemEntityById(id);
        boolean isOwnerOrAdmin = itemService.canViewPrivateDetails(item, currentUser);
        ItemResponse itemResponse = ItemResponse.fromItem(item, isOwnerOrAdmin);

        model.addAttribute("item", itemResponse);
        model.addAttribute("isOwnerOrAdmin", isOwnerOrAdmin);
        model.addAttribute("isOwner", currentUser != null && item.getReportedBy().equals(currentUser.getId()));
        model.addAttribute("isAdmin", currentUser != null && currentUser.getRole() == Role.ADMIN);

        boolean canClaim = currentUser != null
                && item.getReportType() == ReportType.FOUND
                && (item.getStatus() == ItemStatus.OPEN || item.getStatus() == ItemStatus.CLAIMED)
                && !item.getReportedBy().equals(currentUser.getId());
        model.addAttribute("canClaim", canClaim);

        ClaimRequest claimRequest = new ClaimRequest();
        claimRequest.setItemId(id);
        model.addAttribute("claimRequest", claimRequest);

        if (isOwnerOrAdmin) {
            model.addAttribute("matches", matchingService.getMatchesForItem(item));
        }

        return "items/details";
    }

    @GetMapping("/items/{id}/edit")
    public String editItemForm(
            @PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal,
            Model model) {
        User currentUser = userService.getUserEntityById(principal.getId());
        Item item = itemService.getItemEntityById(id);
        if (!itemService.canViewPrivateDetails(item, currentUser)) {
            throw new UnauthorizedException("You are not authorized to edit this report.");
        }

        ItemRequest req = new ItemRequest();
        req.setTitle(item.getTitle());
        req.setDescription(item.getDescription());
        req.setCategory(item.getCategory());
        req.setReportType(item.getReportType());
        req.setLocation(item.getLocation());
        req.setReportDate(item.getReportDate());
        req.setApproximateTime(item.getApproximateTime());
        req.setPrivateIdentifyingInfo(item.getPrivateIdentifyingInfo());
        req.setCustodyType(item.getCustodyType());

        model.addAttribute("itemId", id);
        model.addAttribute("reportCode", item.getReportCode());
        model.addAttribute("itemRequest", req);
        model.addAttribute("categories", ItemCategory.values());
        model.addAttribute("custodyTypes", CustodyType.values());
        return "items/edit";
    }

    @PostMapping("/items/{id}/edit")
    public String updateItem(
            @PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @ModelAttribute("itemRequest") ItemRequest itemRequest,
            BindingResult bindingResult,
            @RequestParam(value = "image", required = false) MultipartFile image,
            Model model,
            RedirectAttributes redirectAttributes) {

        Item existing = itemService.getItemEntityById(id);
        itemRequest.setReportType(existing.getReportType());
        model.addAttribute("itemId", id);
        model.addAttribute("reportCode", existing.getReportCode());
        model.addAttribute("categories", ItemCategory.values());
        model.addAttribute("custodyTypes", CustodyType.values());

        if (bindingResult.hasErrors()) {
            return "items/edit";
        }

        try {
            User currentUser = userService.getUserEntityById(principal.getId());
            itemService.updateItem(id, itemRequest, image, currentUser);
            redirectAttributes.addFlashAttribute("successMessage", "Report updated successfully.");
            return "redirect:/items/" + id;
        } catch (BadRequestException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            return "items/edit";
        }
    }

    @PostMapping("/items/{id}/close")
    public String closeOrRemoveItem(
            @PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirectAttributes) {
        User currentUser = userService.getUserEntityById(principal.getId());
        itemService.deleteOrCloseItem(id, currentUser);
        redirectAttributes.addFlashAttribute("successMessage", "Report status updated.");
        return currentUser.getRole() == Role.ADMIN ? "redirect:/admin/reports" : "redirect:/my-reports";
    }

    @GetMapping("/matches")
    public String smartMatchesPage(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        model.addAttribute("matches", matchingService.getMatchesForUser(principal.getId()));
        return "items/matches";
    }

    @GetMapping("/my-reports")
    public String myReportsPage(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        model.addAttribute("reports", itemService.getMyReports(principal.getId()));
        return "items/my-reports";
    }

    @GetMapping("/uploads/files/{folder}/{filename:.+}")
    public ResponseEntity<Resource> serveUploadedFile(
            @PathVariable String folder,
            @PathVariable String filename,
            @AuthenticationPrincipal CustomUserDetails principal) {
        if ("evidence".equals(folder)) {
            User currentUser = principal != null ? userService.getUserEntityById(principal.getId()) : null;
            if (!claimService.canAccessEvidence("evidence/" + filename, currentUser)) {
                throw new UnauthorizedException("You are not authorized to view this evidence file.");
            }
        }

        Resource file = fileStorageService.loadAsResource(folder, filename);
        String mimeType = fileStorageService.detectMimeType(filename);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(mimeType))
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'")
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600")
                .body(file);
    }
}
