package com.campus.lostfound.service;

import com.campus.lostfound.dto.MatchResponse;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.Match;
import com.campus.lostfound.model.MatchConfidence;
import com.campus.lostfound.model.MatchStatus;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.repository.ItemRepository;
import com.campus.lostfound.repository.MatchRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchingServiceTest {

    @Mock
    private ItemRepository itemRepository;

    @Mock
    private MatchRepository matchRepository;

    @Mock
    private NotificationService notificationService;

    @Mock
    private EmailNotificationService emailNotificationService;

    @Mock
    private SmsNotificationService smsNotificationService;

    private MatchingService matchingService;

    @BeforeEach
    void setUp() {
        matchingService = new MatchingService(
                itemRepository,
                matchRepository,
                notificationService,
                emailNotificationService,
                smsNotificationService,
                30,
                20,
                20,
                15,
                15,
                50,
                75,
                14,
                false
        );

        lenient().when(matchRepository.findByLostItemIdAndFoundItemId(anyString(), anyString()))
                .thenReturn(Optional.empty());
        lenient().when(matchRepository.save(any(Match.class))).thenAnswer(inv -> {
            Match m = inv.getArgument(0);
            if (m.getId() == null) {
                m.setId("match-1");
            }
            return m;
        });
    }

    @Test
    void evaluatePairScoresHighConfidenceForMatchingDetails() {
        LocalDate baseDate = LocalDate.now();
        Item lost = buildItem("lost-1", ReportType.LOST, "Black Sony Wireless Headphones",
                ItemCategory.ELECTRONICS,
                "Matte black Sony WH-1000XM5 over-ear wireless headphones in black travel case",
                "Main Library Reading Room 2nd Floor", baseDate.minusDays(1), "student-1");
        Item found = buildItem("found-1", ReportType.FOUND, "Sony Wireless Headphones Black",
                ItemCategory.ELECTRONICS,
                "Black Sony WH-1000XM5 wireless over-ear headphones found with black travel case",
                "Main Library Reading Hall", baseDate, "student-2");

        MatchingService.ScoreResult result = matchingService.evaluatePair(lost, found);

        assertThat(result.score()).isGreaterThanOrEqualTo(75);
        assertThat(result.factors()).anyMatch(f -> f.contains("Exact category match"));
        assertThat(result.factors()).anyMatch(f -> f.contains("Same day") || f.contains("1 day"));
    }

    @Test
    void evaluatePairScoresLowForUnrelatedItems() {
        LocalDate baseDate = LocalDate.now();
        Item lost = buildItem("lost-1", ReportType.LOST, "Blue Leather Wallet",
                ItemCategory.BAGS,
                "Contains student ID card and metro pass",
                "Main Cafeteria Counter", baseDate.minusDays(10), "student-1");
        Item found = buildItem("found-2", ReportType.FOUND, "Silver MacBook Pro Charger",
                ItemCategory.ELECTRONICS,
                "USB-C power adapter found plugged into wall",
                "Sports Complex", baseDate, "student-2");

        MatchingService.ScoreResult result = matchingService.evaluatePair(lost, found);

        assertThat(result.score()).isLessThan(50);
    }

    @Test
    void generateMatchesHighConfidenceTriggersEmailSmsAndInAppNotificationsBidirectionally() {
        LocalDate baseDate = LocalDate.now();
        Item lost = buildItem("lost-1", ReportType.LOST, "Apple MacBook Air 13 Silver",
                ItemCategory.ELECTRONICS,
                "Silver MacBook Air laptop with BMSCE sticker and USB-C sleeve",
                "PG Block Seminar Hall 3", baseDate.minusDays(1), "student-lost");
        Item found = buildItem("found-1", ReportType.FOUND, "Apple MacBook Air 13 Silver Laptop",
                ItemCategory.ELECTRONICS,
                "Silver MacBook Air laptop with BMSCE sticker in USB-C sleeve",
                "PG Block Seminar Hall", baseDate, "student-found");

        // Direction 1: Found report submitted -> matches existing Lost report
        when(itemRepository.findByReportTypeAndStatusIn(any(), any())).thenReturn(List.of(lost));

        List<MatchResponse> matchesFromFound = matchingService.generateAndSaveMatchesForItem(found);

        assertThat(matchesFromFound).hasSize(1);
        assertThat(matchesFromFound.get(0).getMatchScore()).isGreaterThanOrEqualTo(75);
        assertThat(matchesFromFound.get(0).getConfidence()).isEqualTo(MatchConfidence.HIGH);
        verify(notificationService).notifyHighConfidenceMatch(
                any(Match.class), any(Item.class), any(Item.class), anyBoolean(), anyBoolean());
        verify(emailNotificationService).sendHighConfidenceMatchEmail(any(Match.class), any(Item.class), any(Item.class));
        verify(smsNotificationService).sendHighConfidenceMatchSms(any(Match.class), any(Item.class), any(Item.class));

        // Direction 2: Lost report submitted -> matches existing Found report
        when(itemRepository.findByReportTypeAndStatusIn(any(), any())).thenReturn(List.of(found));
        List<MatchResponse> matchesFromLost = matchingService.generateAndSaveMatchesForItem(lost);
        assertThat(matchesFromLost).hasSize(1);
        assertThat(matchesFromLost.get(0).getConfidence()).isEqualTo(MatchConfidence.HIGH);
    }

    @Test
    void mediumConfidenceMatchDoesNotAutoNotifyStudent() {
        LocalDate baseDate = LocalDate.now();
        // Same category (+20) + partial name/location/date (~55-68), below 75 threshold
        Item lost = buildItem("lost-med", ReportType.LOST, "Black Leather Backpack",
                ItemCategory.BAGS,
                "Contains physics textbook and geometry kit",
                "Main Library", baseDate.minusDays(4), "student-lost");
        Item found = buildItem("found-med", ReportType.FOUND, "Black Backpack",
                ItemCategory.BAGS,
                "Found near entrance staircase with zip pocket",
                "Main Library Entrance", baseDate, "student-found");

        when(itemRepository.findByReportTypeAndStatusIn(any(), any())).thenReturn(List.of(lost));

        List<MatchResponse> matches = matchingService.generateAndSaveMatchesForItem(found);

        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).getMatchScore()).isBetween(50, 74);
        assertThat(matches.get(0).getConfidence()).isEqualTo(MatchConfidence.MEDIUM);

        verify(notificationService, never()).notifyHighConfidenceMatch(any(), any(), any(), anyBoolean(), anyBoolean());
        verify(emailNotificationService, never()).sendHighConfidenceMatchEmail(any(), any(), any());
        verify(smsNotificationService, never()).sendHighConfidenceMatchSms(any(), any(), any());
    }

    @Test
    void doesNotReNotifyWhenMatchAlreadyNotifiedOrDismissed() {
        LocalDate baseDate = LocalDate.now();
        Item lost = buildItem("lost-1", ReportType.LOST, "Apple MacBook Air 13 Silver",
                ItemCategory.ELECTRONICS,
                "Silver MacBook Air laptop with BMSCE sticker",
                "PG Block", baseDate.minusDays(1), "student-lost");
        Item found = buildItem("found-1", ReportType.FOUND, "Apple MacBook Air 13 Silver",
                ItemCategory.ELECTRONICS,
                "Silver MacBook Air laptop with BMSCE sticker",
                "PG Block", baseDate, "student-found");

        Match alreadyNotified = new Match(lost.getId(), found.getId(), 95, List.of("Score"));
        alreadyNotified.setId("existing-match");
        alreadyNotified.setStatus(MatchStatus.SUGGESTED);

        when(itemRepository.findByReportTypeAndStatusIn(any(), any())).thenReturn(List.of(lost));
        when(matchRepository.findByLostItemIdAndFoundItemId(lost.getId(), found.getId()))
                .thenReturn(Optional.of(alreadyNotified));

        matchingService.generateAndSaveMatchesForItem(found);

        verify(notificationService, never()).notifyHighConfidenceMatch(any(), any(), any(), anyBoolean(), anyBoolean());
        verify(emailNotificationService, never()).sendHighConfidenceMatchEmail(any(), any(), any());
        verify(smsNotificationService, never()).sendHighConfidenceMatchSms(any(), any(), any());
    }

    private Item buildItem(String id, ReportType type, String title, ItemCategory category,
                           String description, String location, LocalDate date, String reportedBy) {
        Item item = new Item();
        item.setId(id);
        item.setReportCode((type == ReportType.LOST ? "LST-" : "FND-") + id);
        item.setReportType(type);
        item.setTitle(title);
        item.setCategory(category);
        item.setDescription(description);
        item.setLocation(location);
        item.setReportDate(date);
        item.setReportedBy(reportedBy);
        item.setStatus(ItemStatus.OPEN);
        return item;
    }
}
