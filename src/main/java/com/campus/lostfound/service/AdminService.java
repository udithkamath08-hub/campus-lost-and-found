package com.campus.lostfound.service;

import com.campus.lostfound.dto.DashboardStatsResponse;
import com.campus.lostfound.model.ClaimStatus;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.repository.ClaimRepository;
import com.campus.lostfound.repository.ItemRepository;
import com.campus.lostfound.repository.NotificationRepository;
import com.campus.lostfound.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.Set;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final ItemRepository itemRepository;
    private final ClaimRepository claimRepository;
    private final NotificationRepository notificationRepository;
    private final MatchingService matchingService;

    public AdminService(
            UserRepository userRepository,
            ItemRepository itemRepository,
            ClaimRepository claimRepository,
            NotificationRepository notificationRepository,
            MatchingService matchingService) {
        this.userRepository = userRepository;
        this.itemRepository = itemRepository;
        this.claimRepository = claimRepository;
        this.notificationRepository = notificationRepository;
        this.matchingService = matchingService;
    }

    public DashboardStatsResponse getAdminStats() {
        DashboardStatsResponse stats = new DashboardStatsResponse();
        stats.setTotalUsers(userRepository.count());

        long lostCount = itemRepository.countByReportTypeAndStatusNot(ReportType.LOST, ItemStatus.REMOVED);
        long foundCount = itemRepository.countByReportTypeAndStatusNot(ReportType.FOUND, ItemStatus.REMOVED);
        long openCount = itemRepository.countByStatus(ItemStatus.OPEN);
        long recoveredCount = itemRepository.countByStatus(ItemStatus.RECOVERED);
        long pendingClaims = claimRepository.countByStatus(ClaimStatus.PENDING)
                + claimRepository.countByStatus(ClaimStatus.UNDER_REVIEW);
        long approvedClaims = claimRepository.countByStatus(ClaimStatus.APPROVED);

        stats.setTotalLostReports(lostCount);
        stats.setTotalFoundReports(foundCount);
        stats.setOpenReports(openCount);
        stats.setRecoveredItems(recoveredCount);
        stats.setPendingClaims(pendingClaims);
        stats.setApprovedClaims(approvedClaims);

        long totalReports = lostCount + foundCount;
        double recoveryPct = totalReports > 0
                ? Math.round((recoveredCount * 1000.0) / totalReports) / 10.0
                : 0.0;
        stats.setRecoveryPercentage(recoveryPct);
        return stats;
    }

    public DashboardStatsResponse getUserDashboardStats(String userId) {
        DashboardStatsResponse stats = new DashboardStatsResponse();
        stats.setTotalLostReports(itemRepository.countByReportedByAndReportType(userId, ReportType.LOST));
        stats.setTotalFoundReports(itemRepository.countByReportedByAndReportType(userId, ReportType.FOUND));
        stats.setPendingClaims(claimRepository.countByClaimantIdAndStatusIn(
                userId, Set.of(ClaimStatus.PENDING, ClaimStatus.UNDER_REVIEW, ClaimStatus.APPROVED)));
        stats.setPossibleMatches(matchingService.getMatchesForUser(userId).size());
        stats.setUnreadNotifications(notificationRepository.countByUserIdAndReadFalse(userId));
        return stats;
    }
}
