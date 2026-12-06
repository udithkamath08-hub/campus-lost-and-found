package com.campus.lostfound.service;

import com.campus.lostfound.dto.MatchResponse;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.Match;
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
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchingServiceTest {

    @Mock
    private ItemRepository itemRepository;

    @Mock
    private MatchRepository matchRepository;

    @Mock
    private NotificationService notificationService;

    private MatchingService matchingService;

    @BeforeEach
    void setUp() {
        matchingService = new MatchingService(
                itemRepository,
                matchRepository,
                notificationService,
                35, 25, 15, 25, 40, 14
        );
    }

    private Item buildItem(String id, String title, ItemCategory category, ReportType type,
                           String location, LocalDate date, String desc, ItemStatus status) {
        Item item = new Item();
        item.setId(id);
        item.setReportCode(type.name().substring(0, 3) + "-" + id);
        item.setTitle(title);
        item.setCategory(category);
        item.setReportType(type);
        item.setLocation(location);
        item.setReportDate(date);
        item.setDescription(desc);
        item.setStatus(status);
        item.setReportedBy("user-" + id);
        return item;
    }

    @Test
    void exactCategoryLocationDateAndSimilarDescriptionScoresStrongMatch() {
        LocalDate dec5 = LocalDate.of(2026, 12, 5);
        Item lost = buildItem("1", "Black Laptop Bag", ItemCategory.BAGS, ReportType.LOST,
                "College Library", dec5, "Black bag with college stickers.", ItemStatus.OPEN);
        Item found = buildItem("2", "Laptop Bag", ItemCategory.BAGS, ReportType.FOUND,
                "college library", dec5, "BLACK laptop bag with stickers.", ItemStatus.OPEN);

        MatchingService.ScoreResult result = matchingService.evaluatePair(lost, found);

        assertThat(result.score()).isGreaterThanOrEqualTo(80);
        assertThat(result.factors()).anyMatch(f -> f.contains("Exact category match"));
        assertThat(result.factors()).anyMatch(f -> f.contains("Exact location match"));
        assertThat(result.factors()).anyMatch(f -> f.contains("same date"));
    }

    @Test
    void partialLocationAndCampusZoneMatchingWorkAcrossDifferentDates() {
        Item lost = buildItem("1", "Scientific Calculator", ItemCategory.ELECTRONICS, ReportType.LOST,
                "Main Library Reading Room", LocalDate.of(2026, 12, 1),
                "Casio grey calculator with initials AR", ItemStatus.OPEN);
        Item found = buildItem("2", "Casio Calculator", ItemCategory.ELECTRONICS, ReportType.FOUND,
                "Central Library Study Desk", LocalDate.of(2026, 12, 4),
                "Grey scientific calculator found on desk", ItemStatus.OPEN);

        MatchingService.ScoreResult result = matchingService.evaluatePair(lost, found);

        assertThat(result.score()).isBetween(60, 95);
        assertThat(result.factors()).anyMatch(f -> f.contains("Shared location") || f.contains("campus zone"));
    }

    @Test
    void sameReportTypeIsNeverEligibleForMatching() {
        Item lost1 = buildItem("1", "Blue Bottle", ItemCategory.WATER_BOTTLES, ReportType.LOST,
                "Cafeteria", LocalDate.now(), "Blue steel water bottle", ItemStatus.OPEN);
        Item lost2 = buildItem("2", "Blue Bottle", ItemCategory.WATER_BOTTLES, ReportType.LOST,
                "Cafeteria", LocalDate.now(), "Blue steel water bottle", ItemStatus.OPEN);

        assertThat(matchingService.isEligiblePair(lost1, lost2)).isFalse();
    }

    @Test
    void selfMatchingIsExcluded() {
        Item lost = buildItem("same-id", "Wallet", ItemCategory.ACCESSORIES, ReportType.LOST,
                "Gym", LocalDate.now(), "Leather wallet", ItemStatus.OPEN);

        assertThat(matchingService.isEligiblePair(lost, lost)).isFalse();
    }

    @Test
    void closedAndRecoveredReportsAreExcludedFromMatches() {
        Item lost = buildItem("1", "Leather Wallet", ItemCategory.ACCESSORIES, ReportType.LOST,
                "Cafeteria", LocalDate.now(), "Brown wallet", ItemStatus.OPEN);
        Item closedFound = buildItem("2", "Brown Wallet", ItemCategory.ACCESSORIES, ReportType.FOUND,
                "Cafeteria", LocalDate.now(), "Brown leather wallet", ItemStatus.CLOSED);
        Item recoveredFound = buildItem("3", "Brown Wallet", ItemCategory.ACCESSORIES, ReportType.FOUND,
                "Cafeteria", LocalDate.now(), "Brown leather wallet", ItemStatus.RECOVERED);

        assertThat(matchingService.isEligiblePair(lost, closedFound)).isFalse();
        assertThat(matchingService.isEligiblePair(lost, recoveredFound)).isFalse();
    }

    @Test
    void getMatchesReturnsRankedSuggestionsAndFiltersBelowMinimumScore() {
        LocalDate today = LocalDate.now();
        Item lost = buildItem("10", "Silver MacBook Charger", ItemCategory.ELECTRONICS, ReportType.LOST,
                "Engineering Block", today, "White USB-C MacBook charger cable", ItemStatus.OPEN);

        Item strongFound = buildItem("20", "MacBook Charger", ItemCategory.ELECTRONICS, ReportType.FOUND,
                "Engineering Block", today, "White USB-C charger for MacBook", ItemStatus.OPEN);
        Item weakUnrelated = buildItem("30", "Red Umbrella", ItemCategory.OTHER, ReportType.FOUND,
                "Sports Ground", today.minusDays(25), "Large red rain umbrella", ItemStatus.OPEN);

        when(itemRepository.findByReportTypeAndStatusIn(ReportType.FOUND, Set.of(ItemStatus.OPEN, ItemStatus.CLAIMED)))
                .thenReturn(List.of(weakUnrelated, strongFound));
        when(matchRepository.findByLostItemIdAndFoundItemId(any(), any())).thenReturn(Optional.empty());

        List<MatchResponse> matches = matchingService.getMatchesForItem(lost);

        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).getFoundItemId()).isEqualTo("20");
        assertThat(matches.get(0).getMatchScore()).isGreaterThanOrEqualTo(80);
    }
}
