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
import com.campus.lostfound.model.NotificationType;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.ClaimRepository;
import com.campus.lostfound.repository.ItemRepository;
import com.campus.lostfound.repository.MatchRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ClaimService {

    private static final Set<ClaimStatus> ACTIVE_CLAIM_STATUSES = Set.of(
            ClaimStatus.PENDING,
            ClaimStatus.UNDER_REVIEW,
            ClaimStatus.APPROVED
    );

    private final ClaimRepository claimRepository;
    private final ItemRepository itemRepository;
    private final MatchRepository matchRepository;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;

    public ClaimService(
            ClaimRepository claimRepository,
            ItemRepository itemRepository,
            MatchRepository matchRepository,
            FileStorageService fileStorageService,
            NotificationService notificationService) {
        this.claimRepository = claimRepository;
        this.itemRepository = itemRepository;
        this.matchRepository = matchRepository;
        this.fileStorageService = fileStorageService;
        this.notificationService = notificationService;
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

        notificationService.notifyUser(
                item.getReportedBy(),
                "An ownership claim has been submitted for the found item \"" + item.getTitle()
                        + "\" (" + item.getReportCode() + ") and is awaiting admin review.",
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
        boolean isAdmin = currentUser.getRole() == Role.ADMIN;
        boolean isOwner = claim.getClaimantId().equals(currentUser.getId());
        if (!isAdmin && !isOwner) {
            throw new UnauthorizedException("You are not authorized to view this claim.");
        }
        Item item = itemRepository.findById(claim.getItemId()).orElse(null);
        return ClaimResponse.fromClaim(claim, item);
    }

    public ClaimResponse markUnderReview(String claimId, String adminRemarks, User admin) {
        requireAdmin(admin);
        Claim claim = getClaimEntity(claimId);
        if (claim.getStatus() == ClaimStatus.COMPLETED || claim.getStatus() == ClaimStatus.REJECTED) {
            throw new BadRequestException("Cannot change status of a finalized claim.");
        }
        claim.setStatus(ClaimStatus.UNDER_REVIEW);
        if (adminRemarks != null && !adminRemarks.isBlank()) {
            claim.setAdminRemarks(adminRemarks.trim());
        }
        claim.setReviewedBy(admin.getId());
        Claim saved = claimRepository.save(claim);

        Item item = itemRepository.findById(claim.getItemId()).orElse(null);
        String itemTitle = item != null ? item.getTitle() : "the reported item";
        notificationService.notifyUser(
                claim.getClaimantId(),
                "Your claim for \"" + itemTitle + "\" is now UNDER REVIEW by campus administration.",
                NotificationType.CLAIM_STATUS_CHANGED,
                claim.getItemId()
        );
        return ClaimResponse.fromClaim(saved, item);
    }

    public ClaimResponse approveClaim(String claimId, String adminRemarks, User admin) {
        requireAdmin(admin);
        Claim claim = getClaimEntity(claimId);
        if (claim.getStatus() != ClaimStatus.PENDING && claim.getStatus() != ClaimStatus.UNDER_REVIEW) {
            throw new BadRequestException("Only PENDING or UNDER_REVIEW claims can be approved.");
        }

        claim.setStatus(ClaimStatus.APPROVED);
        claim.setAdminRemarks(adminRemarks != null && !adminRemarks.isBlank()
                ? adminRemarks.trim()
                : "Ownership verified. Please visit campus security/lost & found desk to collect your item.");
        claim.setReviewedBy(admin.getId());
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
                        + "Visit the Campus Lost & Found desk for final pickup verification.",
                NotificationType.CLAIM_APPROVED,
                claim.getItemId()
        );

        return ClaimResponse.fromClaim(saved, item);
    }

    public ClaimResponse rejectClaim(String claimId, String adminRemarks, User admin) {
        requireAdmin(admin);
        Claim claim = getClaimEntity(claimId);
        if (claim.getStatus() == ClaimStatus.COMPLETED) {
            throw new BadRequestException("Cannot reject a claim whose item return is already completed.");
        }
        if (adminRemarks == null || adminRemarks.isBlank()) {
            throw new BadRequestException("Please provide a reason when rejecting a claim.");
        }

        claim.setStatus(ClaimStatus.REJECTED);
        claim.setAdminRemarks(adminRemarks.trim());
        claim.setReviewedBy(admin.getId());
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

        return ClaimResponse.fromClaim(saved, item);
    }

    public ClaimResponse confirmItemReturn(String claimId, String adminRemarks, User admin) {
        requireAdmin(admin);
        Claim claim = getClaimEntity(claimId);
        if (claim.getStatus() != ClaimStatus.APPROVED) {
            throw new BadRequestException("Only APPROVED claims can be marked as returned/completed.");
        }

        claim.setStatus(ClaimStatus.COMPLETED);
        if (adminRemarks != null && !adminRemarks.isBlank()) {
            claim.setAdminRemarks(adminRemarks.trim());
        }
        claim.setReviewedBy(admin.getId());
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

        // Automatically close competing pending/under-review claims on the recovered item
        List<Claim> siblingClaims = claimRepository.findByItemIdOrderByCreatedAtDesc(item.getId());
        for (Claim other : siblingClaims) {
            if (!other.getId().equals(saved.getId())
                    && (other.getStatus() == ClaimStatus.PENDING || other.getStatus() == ClaimStatus.UNDER_REVIEW)) {
                other.setStatus(ClaimStatus.REJECTED);
                other.setAdminRemarks("Item has been verified and returned to another confirmed owner.");
                other.setReviewedBy(admin.getId());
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
                        + "). Thank you for using Campus Lost & Found!",
                NotificationType.ITEM_RETURNED,
                item.getId()
        );

        notificationService.notifyUser(
                item.getReportedBy(),
                "The found item \"" + item.getTitle() + "\" (" + item.getReportCode()
                        + ") has been officially returned to its verified owner!",
                NotificationType.ITEM_RETURNED,
                item.getId()
        );

        return ClaimResponse.fromClaim(saved, item);
    }

    public boolean canAccessEvidence(String evidenceRelativePath, User currentUser) {
        if (currentUser == null) {
            return false;
        }
        if (currentUser.getRole() == Role.ADMIN) {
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

    private void requireAdmin(User user) {
        if (user == null || user.getRole() != Role.ADMIN) {
            throw new UnauthorizedException("Only administrators can perform this action.");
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
