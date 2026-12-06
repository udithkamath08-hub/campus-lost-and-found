package com.campus.lostfound.controller;

import com.campus.lostfound.dto.ClaimRequest;
import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.DuplicateResourceException;
import com.campus.lostfound.model.User;
import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.service.ClaimService;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ClaimController {

    private final ClaimService claimService;
    private final UserService userService;

    public ClaimController(ClaimService claimService, UserService userService) {
        this.claimService = claimService;
        this.userService = userService;
    }

    @PostMapping("/claims")
    public String submitClaim(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @ModelAttribute("claimRequest") ClaimRequest claimRequest,
            BindingResult bindingResult,
            @RequestParam(value = "evidence", required = false) MultipartFile evidence,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getFieldErrors().stream()
                    .findFirst()
                    .map(e -> e.getDefaultMessage())
                    .orElse("Please provide valid ownership details.");
            redirectAttributes.addFlashAttribute("errorMessage", msg);
            return "redirect:/items/" + claimRequest.getItemId();
        }

        try {
            User user = userService.getUserEntityById(principal.getId());
            claimService.submitClaim(claimRequest, evidence, user);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Ownership claim submitted successfully. An administrator will verify your details.");
            return "redirect:/my-claims";
        } catch (BadRequestException | DuplicateResourceException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/items/" + claimRequest.getItemId();
        }
    }

    @GetMapping("/my-claims")
    public String myClaimsPage(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        model.addAttribute("claims", claimService.getMyClaims(principal.getId()));
        return "claims/my-claims";
    }
}
