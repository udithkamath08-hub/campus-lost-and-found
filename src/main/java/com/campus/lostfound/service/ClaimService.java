package com.campus.lostfound.service;

import com.campus.lostfound.dto.ClaimRequest;
import com.campus.lostfound.dto.ClaimResponse;
import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.DuplicateResourceException;
import com.campus.lostfound.exception.ResourceNotFoundException;
import com.campus.lostfound.exception.UnauthorizedException;
import com.campus.lostfound.model.Claim;
import com.campus.lostfound.model.ClaimStatus;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.Match;
import com.campus.lostfound.model.MatchStatus;
import com.campus.lostfound.model.NotificationLifecycleStatus;
import com.campus.lostfound.model.NotificationType;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.ClaimRepository;
import com.campus.lostfound.repository.ItemRepository;
import com.campus.lostfound.repository.MatchRepository;
import com.campus.lostfound.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ClaimService {

    private static final int MAX_HANDOVER_OTP_ATTEMPTS = 5;
    private static final Set<ClaimStatus> ACTIVE_CLAIM_STATUSES = Set.of(
            ClaimStatus.PENDING,
            ClaimStatus.UNDER_REVIEW,
            ClaimStatus.APPROVED
    );

    private final ClaimRepository claimRepository;
    private final ItemRepository itemRepository;
    private final MatchRepository matchRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;
    private final OtpService otpService;
    private final EmailNotificationService emailNotificationService;
    private final AuditLogService auditLogService;

    public ClaimService(
            ClaimRepository claimRepository,
            ItemRepository itemRepository,
            MatchRepository matchRepository,
            UserRepository userRepository,
            FileStorageService fileStorageService,
            NotificationService notificationService,
            OtpService otpService,
            EmailNotificationService emailNotificationService,
            AuditLogService auditLogService) {
        this.claimRepository = claimRepository;
        this.itemRepository = itemRepository;
        this.matchRepository = matchRepository;
        this.userRepository = userRepository;
        this.fileStorageService = fileStorageService;
        this.notificationService = notificationService;
        this.otpService = otpService;
        this.emailNotificationService = emailNotificationService;
        this.auditLogService = auditLogService;
    }

    public ClaimResponse submitClaim(ClaimRequest request, MultipartFile evidence, User claimant) {
        Item item = itemRepository.findById(request.getItemId())
                .orElseThrow(() -> new ResourceNotFoundException("Found item report not found."));

        if (item.getReportType() != ReportType.FOUND) {
            throw new BadRequestException("Ownership claims can only be submitted against FOUND item reports.");
        }
        if (item.getStatus() == ItemStatus.RECOVERED
                || item.getStatus() == ItemStatus.CLOSED
                || item.getStatus() == ItemStatus.REMOVED) {
            throw new BadRequestException("This item is no longer available for claims.");
        }
        if (item.getReportedBy().equals(claimant.getId())) {
            throw new BadRequestException("You cannot submit an ownership claim on your own found-item report.");
        }

        boolean duplicateExists = claimRepository.existsByItemIdAndClaimantIdAndStatusIn(
                item.getId(), claimant.getId(), ACTIVE_CLAIM_STATUSES);
        if (duplicateExists) {
            throw new DuplicateResourceException("You already have an active ownership claim for this item.");
        }

        Claim claim = new Claim();
        claim.setItemId(item.getId());
        claim.setClaimantId(claimant.getId());
        claim.setClaimantName(claimant.getName());
        claim.setProofDescription(request.getProofDescription().trim());
        if (request.getPrivateIdentifyingDetails() != null && !request.getPrivateIdentifyingDetails().isBlank()) {
            claim.setPrivateIdentifyingDetails(request.getPrivateIdentifyingDetails().trim());
        }
        if (evidence != null && !evidence.isEmpty()) {
            claim.setEvidencePath(fileStorageService.storeEvidenceImage(evidence));
        }
        claim.setStatus(ClaimStatus.PENDING);

        Claim savedClaim = claimRepository.save(claim);

        if (item.getStatus() == ItemStatus.OPEN) {
            item.setStatus(ItemStatus.CLAIMED);
            itemRepository.save(item);
        }

        notificationService.notifyUser(
                claimant.getId(),
                "Your ownership claim for \"" + item.getTitle() + "\" (" + item.getReportCode()
                        + ") has been submitted and is pending administrator review.",
                NotificationType.CLAIM_SUBMITTED,
                item.getId()
        );
        notificationService.updateLifecycleForUserAndItem(
                claimant.getId(), item.getId(), NotificationLifecycleStatus.CLAIM_SUBMITTED);

        notificationService.notifyUser(
                item.getReportedBy(),
                "An ownership claim has been submitted for the found item \"" + item.getTitle()
                        + "\" (" + item.getReportCode() + ") and is awaiting verification.",
                NotificationType.CLAIM_SUBMITTED,
                item.getId()
        );

        return ClaimResponse.fromClaim(savedClaim, item);
    }

    public List<ClaimResponse> getMyClaims(String userId) {
        List<Claim> claims = claimRepository.findByClaimantIdOrderByCreatedAtDesc(userId);
        return mapClaimsWithItems(claims);
    }

    public List<ClaimResponse> getAllClaimsForAdmin(ClaimStatus statusFilter) {
        List<Claim> claims = statusFilter != null
                ? claimRepository.findByStatusOrderByCreatedAtDesc(statusFilter)
                : claimRepository.findAllByOrderByCreatedAtDesc();
        return mapClaimsWithItems(claims);
    }

    public ClaimResponse getClaimById(String claimId, User currentUser) {
        Claim claim = getClaimEntity(claimId);
        boolean isStaff = isVerificationStaff(currentUser);
        boolean isOwner = claim.getClaimantId().equals(currentUser.getId());
        if (!isStaff && !isOwner) {
            throw new UnauthorizedException("You are not authorized to view this claim.");
        }
        Item item = itemRepository.findById(claim.getItemId()).orElse(null);
        return ClaimResponse.fromClaim(claim, item);
    }

    public ClaimResponse markUnderReview(String claimId, String adminRemarks, User staff) {
        requireVerificationStaff(staff);
        Claim claim = getClaimEntity(claimId);
        if (claim.getStatus() == ClaimStatus.COMPLETED || claim.getStatus() == ClaimStatus.REJECTED) {
            throw new BadRequestException("Cannot change status of a finalized claim.");
        }
        claim.setStatus(ClaimStatus.UNDER_REVIEW);
        if (adminRemarks != null && !adminRemarks.isBlank()) {
            claim.setAdminRemarks(adminRemarks.trim());
        }
        claim.setReviewedBy(staff.getId());
        Claim saved = claimRepository.save(claim);

        Item item = itemRepository.findById(claim.getItemId()).orElse(null);
        String itemTitle = item != null ? item.getTitle() : "the reported item";
        notificationService.notifyUser(
                claim.getClaimantId(),
                "Your claim for \"" + itemTitle + "\" is now UNDER VERIFICATION by campus staff.",
                NotificationType.CLAIM_STATUS_CHANGED,
                claim.getItemId()
        );
        notificationService.updateLifecycleForUserAndItem(
                claim.getClaimantId(), claim.getItemId(), NotificationLifecycleStatus.UNDER_VERIFICATION);
        return ClaimResponse.fromClaim(saved, item);
    }

    public ClaimResponse approveClaim(String claimId, String adminRemarks, User staff) {
        requireVerificationStaff(staff);
        Claim claim = getClaimEntity(claimId);
        if (claim.getStatus() != ClaimStatus.PENDING && claim.getStatus() != ClaimStatus.UNDER_REVIEW) {
            throw new BadRequestException("Only PENDING or UNDER_REVIEW claims can be approved.");
        }

        // Generate a one-time handover OTP only upon claim approval
        String rawHandoverOtp = otpService.generateNumericOtp();
        claim.setHandoverOtpHash(otpService.hashCode(rawHandoverOtp));
        claim.setHandoverOtpExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
        claim.setHandoverOtpAttempts(0);
        claim.setHandoverVerified(false);

        claim.setStatus(ClaimStatus.APPROVED);
        claim.setAdminRemarks(adminRemarks != null && !adminRemarks.isBlank()
                ? adminRemarks.trim()
                : "Ownership verified. Present your one-time Handover OTP at the BMSCE Lost & Found desk to collect your item.");
        claim.setReviewedBy(staff.getId());
        Claim saved = claimRepository.save(claim);

        Item item = itemRepository.findById(claim.getItemId()).orElse(null);
        if (item != null && item.getStatus() == ItemStatus.OPEN) {
            item.setStatus(ItemStatus.CLAIMED);
            itemRepository.save(item);
        }

        String itemTitle = item != null ? item.getTitle() : "the item";
        notificationService.notifyUser(
                claim.getClaimantId(),
                "Your ownership claim for \"" + itemTitle + "\" has been APPROVED! "
                        + "Your one-time Handover OTP for item collection is: " + rawHandoverOtp + " (valid 24 hours).",
                NotificationType.CLAIM_APPROVED,
                claim.getItemId()
        );
        notificationService.updateLifecycleForUserAndItem(
                claim.getClaimantId(), claim.getItemId(), NotificationLifecycleStatus.APPROVED);

        if (item != null) {
            userRepository.findById(claim.getClaimantId())
                    .ifPresent(claimant -> emailNotificationService.sendHandoverOtpEmail(claimant, item, rawHandoverOtp));
        }

        auditLogService.record("CLAIM_APPROVED", staff.getId(), staff.getEmail(), saved.getId(),
                "Approved claim " + saved.getId() + " and issued one-time handover OTP", false);

        return ClaimResponse.fromClaim(saved, item);
    }

    public ClaimResponse rejectClaim(String claimId, String adminRemarks, User staff) {
        requireVerificationStaff(staff);
        Claim claim = getClaimEntity(claimId);
        if (claim.getStatus() == ClaimStatus.COMPLETED) {
            throw new BadRequestException("Cannot reject a claim whose item return is already completed.");
        }
        if (adminRemarks == null || adminRemarks.isBlank()) {
            throw new BadRequestException("Please provide a reason when rejecting a claim.");
        }

        claim.setStatus(ClaimStatus.REJECTED);
        claim.setAdminRemarks(adminRemarks.trim());
        claim.setReviewedBy(staff.getId());
        Claim saved = claimRepository.save(claim);

        Item item = itemRepository.findById(claim.getItemId()).orElse(null);
        if (item != null && item.getStatus() == ItemStatus.CLAIMED) {
            List<Claim> otherClaims = claimRepository.findByItemIdOrderByCreatedAtDesc(item.getId());
            boolean hasOtherActive = otherClaims.stream()
                    .anyMatch(c -> !c.getId().equals(claim.getId()) && ACTIVE_CLAIM_STATUSES.contains(c.getStatus()));
            if (!hasOtherActive) {
                item.setStatus(ItemStatus.OPEN);
                itemRepository.save(item);
            }
        }

        String itemTitle = item != null ? item.getTitle() : "the item";
        notificationService.notifyUser(
                claim.getClaimantId(),
                "Your ownership claim for \"" + itemTitle + "\" was REJECTED. Reason: " + adminRemarks.trim(),
                NotificationType.CLAIM_REJECTED,
                claim.getItemId()
        );
        notificationService.updateLifecycleForUserAndItem(
                claim.getClaimantId(), claim.getItemId(), NotificationLifecycleStatus.REJECTED);

        auditLogService.record("CLAIM_REJECTED", staff.getId(), staff.getEmail(), saved.getId(),
                "Rejected claim " + saved.getId() + ": " + adminRemarks.trim(), false);

        return ClaimResponse.fromClaim(saved, item);
    }

    public ClaimResponse verifyHandoverOtpAndComplete(String claimId, String handoverOtp, String adminRemarks, User staff) {
        requireVerificationStaff(staff);
        Claim claim = getClaimEntity(claimId);
        if (claim.getStatus() != ClaimStatus.APPROVED) {
            throw new BadRequestException("Only APPROVED claims can complete handover verification.");
        }
        if (claim.getHandoverOtpHash() == null || claim.getHandoverOtpExpiresAt() == null) {
            throw new BadRequestException("No handover OTP was generated for this claim.");
        }
        if (claim.getHandoverOtpExpiresAt().isBefore(Instant.now())) {
            auditLogService.record("HANDOVER_OTP_EXPIRED", staff.getId(), staff.getEmail(), claimId,
                    "Expired handover OTP attempted for claim " + claimId, true);
            throw new BadRequestException("Handover OTP has expired. Re-approve or issue a new handover OTP.");
        }
        if (claim.getHandoverOtpAttempts() >= MAX_HANDOVER_OTP_ATTEMPTS) {
            auditLogService.record("HANDOVER_OTP_LOCKED", staff.getId(), staff.getEmail(), claimId,
                    "Exceeded maximum handover OTP attempts for claim " + claimId, true);
            throw new BadRequestException("Maximum handover OTP attempts exceeded.");
        }
        if (handoverOtp == null || handoverOtp.isBlank()) {
            throw new BadRequestException("Handover OTP is required to confirm physical item return.");
        }

        String submittedHash = otpService.hashCode(handoverOtp.trim());
        if (!MessageDigest.isEqual(
                submittedHash.getBytes(StandardCharsets.UTF_8),
                claim.getHandoverOtpHash().getBytes(StandardCharsets.UTF_8))) {
            claim.setHandoverOtpAttempts(claim.getHandoverOtpAttempts() + 1);
            claimRepository.save(claim);
            auditLogService.record("HANDOVER_OTP_FAILED", staff.getId(), staff.getEmail(), claimId,
                    "Invalid handover OTP entered for claim " + claimId + " (attempt " + claim.getHandoverOtpAttempts() + ")", true);
            throw new BadRequestException("Invalid handover OTP. Please verify the code with the claimant.");
        }

        claim.setHandoverVerified(true);
        claim.setHandoverVerifiedBy(staff.getId());
        claim.setHandoverVerifiedAt(Instant.now());
        return finalizeItemReturn(claim, adminRemarks, staff);
    }

    public ClaimResponse confirmItemReturn(String claimId, String adminRemarks, User staff) {
        requireVerificationStaff(staff);
        Claim claim = getClaimEntity(claimId);
        if (claim.getStatus() != ClaimStatus.APPROVED) {
            throw new BadRequestException("Only APPROVED claims can be marked as returned/completed.");
        }
        return finalizeItemReturn(claim, adminRemarks, staff);
    }

    private ClaimResponse finalizeItemReturn(Claim claim, String adminRemarks, User staff) {
        claim.setStatus(ClaimStatus.COMPLETED);
        if (adminRemarks != null && !adminRemarks.isBlank()) {
            claim.setAdminRemarks(adminRemarks.trim());
        }
        claim.setReviewedBy(staff.getId());
        Claim saved = claimRepository.save(claim);

        Item item = itemRepository.findById(claim.getItemId())
                .orElseThrow(() -> new ResourceNotFoundException("Associated item not found."));
        item.setStatus(ItemStatus.RECOVERED);
        itemRepository.save(item);

        List<Match> matches = matchRepository.findByFoundItemIdOrderByMatchScoreDesc(item.getId());
        for (Match match : matches) {
            match.setStatus(MatchStatus.CLAIMED);
        }
        if (!matches.isEmpty()) {
            matchRepository.saveAll(matches);
        }

        List<Claim> siblingClaims = claimRepository.findByItemIdOrderByCreatedAtDesc(item.getId());
        for (Claim other : siblingClaims) {
            if (!other.getId().equals(saved.getId())
                    && (other.getStatus() == ClaimStatus.PENDING || other.getStatus() == ClaimStatus.UNDER_REVIEW)) {
                other.setStatus(ClaimStatus.REJECTED);
                other.setAdminRemarks("Item has been verified and returned to another confirmed owner.");
                other.setReviewedBy(staff.getId());
                claimRepository.save(other);
                notificationService.notifyUser(
                        other.getClaimantId(),
                        "Your claim for \"" + item.getTitle() + "\" (" + item.getReportCode()
                                + ") was closed because the item was returned to a verified owner.",
                        NotificationType.CLAIM_REJECTED,
                        item.getId()
                );
            }
        }

        notificationService.notifyUser(
                claim.getClaimantId(),
                "Item return confirmed for \"" + item.getTitle() + "\" (" + item.getReportCode()
                        + "). Thank you for using BMSCE FINDIT!",
                NotificationType.ITEM_RETURNED,
                item.getId()
        );
        notificationService.updateLifecycleForUserAndItem(
                claim.getClaimantId(), item.getId(), NotificationLifecycleStatus.ITEM_RETURNED);

        notificationService.notifyUser(
                item.getReportedBy(),
                "The found item \"" + item.getTitle() + "\" (" + item.getReportCode()
                        + ") has been officially returned to its verified owner!",
                NotificationType.ITEM_RETURNED,
                item.getId()
        );

        auditLogService.record("HANDOVER_COMPLETED", staff.getId(), staff.getEmail(), saved.getId(),
                "Confirmed handover and marked item " + item.getReportCode() + " as RECOVERED", false);

        return ClaimResponse.fromClaim(saved, item);
    }

    public boolean canAccessEvidence(String evidenceRelativePath, User currentUser) {
        if (currentUser == null) {
            return false;
        }
        if (isVerificationStaff(currentUser)) {
            return true;
        }
        return claimRepository.findByClaimantIdOrderByCreatedAtDesc(currentUser.getId())
                .stream()
                .anyMatch(c -> evidenceRelativePath.equals(c.getEvidencePath()));
    }

    private Claim getClaimEntity(String claimId) {
        return claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found."));
    }

    private boolean isVerificationStaff(User user) {
        return user != null && (user.getRole() == Role.ADMIN || user.getRole() == Role.CAMPUS_SECURITY);
    }

    private void requireVerificationStaff(User user) {
        if (!isVerificationStaff(user)) {
            throw new UnauthorizedException("Only authorized administrators or campus security can perform this action.");
        }
    }

    private List<ClaimResponse> mapClaimsWithItems(List<Claim> claims) {
        Set<String> itemIds = claims.stream().map(Claim::getItemId).collect(Collectors.toSet());
        Map<String, Item> itemsById = itemRepository.findAllById(itemIds)
                .stream()
                .collect(Collectors.toMap(Item::getId, Function.identity()));

        return claims.stream()
                .map(c -> ClaimResponse.fromClaim(c, itemsById.get(c.getItemId())))
                .toList();
    }
}
