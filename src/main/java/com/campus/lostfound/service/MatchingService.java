package com.campus.lostfound.service;

import com.campus.lostfound.dto.ItemResponse;
import com.campus.lostfound.dto.MatchResponse;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.Match;
import com.campus.lostfound.model.MatchStatus;
import com.campus.lostfound.model.NotificationType;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.repository.ItemRepository;
import com.campus.lostfound.repository.MatchRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class MatchingService {

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "and", "or", "but", "in", "on", "at", "to", "for", "of",
            "with", "by", "from", "up", "about", "into", "over", "after", "is", "are",
            "was", "were", "be", "been", "being", "have", "has", "had", "do", "does",
            "did", "my", "your", "his", "her", "its", "our", "their", "this", "that",
            "these", "those", "it", "i", "me", "we", "you", "they", "near", "around",
            "inside", "outside", "lost", "found", "item", "missing", "please", "college",
            "campus", "someone", "left", "dropped", "picked"
    );

    private static final Map<String, Set<String>> LOCATION_ZONES = Map.of(
            "LIBRARY", Set.of("library", "reading", "study", "archive", "periodical", "bookbank"),
            "ACADEMIC", Set.of("block", "building", "hall", "lecture", "classroom", "department", "science", "engineering", "cs", "it", "math", "physics", "chemistry", "lab", "laboratory", "seminar"),
            "DINING", Set.of("cafeteria", "canteen", "mess", "food", "dining", "cafe", "coffee", "tuck", "court"),
            "HOSTEL", Set.of("hostel", "dorm", "dormitory", "residence", "quarter", "warden", "common"),
            "SPORTS", Set.of("gym", "ground", "field", "stadium", "court", "sports", "pool", "track", "complex"),
            "ADMIN", Set.of("admin", "administration", "office", "registrar", "dean", "principal", "reception", "security", "desk"),
            "AUDITORIUM", Set.of("auditorium", "theatre", "theater", "stage", "amphitheatre", "convocation"),
            "TRANSIT", Set.of("gate", "parking", "bus", "stop", "lot", "entrance", "exit", "corridor", "lawn", "quad")
    );

    private static final Set<ItemStatus> ACTIVE_MATCHABLE_STATUSES = Set.of(ItemStatus.OPEN, ItemStatus.CLAIMED);

    private final ItemRepository itemRepository;
    private final MatchRepository matchRepository;
    private final NotificationService notificationService;

    private final int categoryWeight;
    private final int locationWeight;
    private final int dateWeight;
    private final int descriptionWeight;
    private final int minScore;
    private final int dateWindowDays;

    public MatchingService(
            ItemRepository itemRepository,
            MatchRepository matchRepository,
            NotificationService notificationService,
            @Value("${app.matching.weight.category:35}") int categoryWeight,
            @Value("${app.matching.weight.location:25}") int locationWeight,
            @Value("${app.matching.weight.date:15}") int dateWeight,
            @Value("${app.matching.weight.description:25}") int descriptionWeight,
            @Value("${app.matching.min-score:40}") int minScore,
            @Value("${app.matching.date-window-days:14}") int dateWindowDays) {
        this.itemRepository = itemRepository;
        this.matchRepository = matchRepository;
        this.notificationService = notificationService;
        this.categoryWeight = categoryWeight;
        this.locationWeight = locationWeight;
        this.dateWeight = dateWeight;
        this.descriptionWeight = descriptionWeight;
        this.minScore = minScore;
        this.dateWindowDays = dateWindowDays;
    }

    /**
     * Generates and persists match recommendations for a newly created or updated item.
     */
    public List<MatchResponse> generateAndSaveMatchesForItem(Item sourceItem) {
        if (sourceItem == null || !ACTIVE_MATCHABLE_STATUSES.contains(sourceItem.getStatus())) {
            return List.of();
        }

        ReportType oppositeType = sourceItem.getReportType() == ReportType.LOST
                ? ReportType.FOUND
                : ReportType.LOST;

        List<Item> candidates = itemRepository.findByReportTypeAndStatusIn(oppositeType, ACTIVE_MATCHABLE_STATUSES);
        List<MatchResponse> results = new ArrayList<>();

        for (Item candidate : candidates) {
            if (!isEligiblePair(sourceItem, candidate)) {
                continue;
            }

            ScoreResult scoreResult = evaluatePair(sourceItem, candidate);
            if (scoreResult.score() < minScore) {
                continue;
            }

            Item lostItem = sourceItem.getReportType() == ReportType.LOST ? sourceItem : candidate;
            Item foundItem = sourceItem.getReportType() == ReportType.FOUND ? sourceItem : candidate;

            Match savedMatch = upsertMatch(lostItem, foundItem, scoreResult, true);
            results.add(toResponse(savedMatch, sourceItem, candidate));
        }

        results.sort(Comparator.comparingInt(MatchResponse::getMatchScore).reversed());
        return results;
    }

    /**
     * Computes ranked match suggestions for an item dynamically without requiring pre-saved records,
     * while returning persisted status if available.
     */
    public List<MatchResponse> getMatchesForItem(Item sourceItem) {
        if (sourceItem == null || !ACTIVE_MATCHABLE_STATUSES.contains(sourceItem.getStatus())) {
            return List.of();
        }

        ReportType oppositeType = sourceItem.getReportType() == ReportType.LOST
                ? ReportType.FOUND
                : ReportType.LOST;

        List<Item> candidates = itemRepository.findByReportTypeAndStatusIn(oppositeType, ACTIVE_MATCHABLE_STATUSES);
        List<MatchResponse> results = new ArrayList<>();

        for (Item candidate : candidates) {
            if (!isEligiblePair(sourceItem, candidate)) {
                continue;
            }
            ScoreResult scoreResult = evaluatePair(sourceItem, candidate);
            if (scoreResult.score() < minScore) {
                continue;
            }

            String lostId = sourceItem.getReportType() == ReportType.LOST ? sourceItem.getId() : candidate.getId();
            String foundId = sourceItem.getReportType() == ReportType.FOUND ? sourceItem.getId() : candidate.getId();

            Match existing = matchRepository.findByLostItemIdAndFoundItemId(lostId, foundId).orElse(null);
            if (existing != null && existing.getStatus() == MatchStatus.DISMISSED) {
                continue;
            }

            Match matchView = existing != null ? existing
                    : new Match(lostId, foundId, scoreResult.score(), scoreResult.factors());
            matchView.setMatchScore(scoreResult.score());
            matchView.setMatchingFactors(scoreResult.factors());
            results.add(toResponse(matchView, sourceItem, candidate));
        }

        results.sort(Comparator.comparingInt(MatchResponse::getMatchScore).reversed());
        return results;
    }

    /**
     * Collects all active match suggestions across a user's open/claimed reports.
     */
    public List<MatchResponse> getMatchesForUser(String userId) {
        List<Item> userItems = itemRepository.findByReportedByOrderByCreatedAtDesc(userId)
                .stream()
                .filter(item -> ACTIVE_MATCHABLE_STATUSES.contains(item.getStatus()))
                .toList();

        List<MatchResponse> allMatches = new ArrayList<>();
        for (Item item : userItems) {
            allMatches.addAll(getMatchesForItem(item));
        }
        allMatches.sort(Comparator.comparingInt(MatchResponse::getMatchScore).reversed());
        return allMatches;
    }

    public boolean isEligiblePair(Item a, Item b) {
        if (a == null || b == null) {
            return false;
        }
        if (a.getId() != null && a.getId().equals(b.getId())) {
            return false;
        }
        if (a.getReportType() == null || b.getReportType() == null || a.getReportType() == b.getReportType()) {
            return false;
        }
        return ACTIVE_MATCHABLE_STATUSES.contains(a.getStatus())
                && ACTIVE_MATCHABLE_STATUSES.contains(b.getStatus());
    }

    public ScoreResult evaluatePair(Item first, Item second) {
        int totalScore = 0;
        List<String> factors = new ArrayList<>();

        // 1. Category Similarity (default 35)
        if (first.getCategory() != null && first.getCategory() == second.getCategory()) {
            totalScore += categoryWeight;
            factors.add("Exact category match (" + first.getCategory().getDisplayName() + ")");
        }

        // 2. Location Similarity (default 25)
        int locScore = computeLocationScore(first.getLocation(), second.getLocation(), factors);
        totalScore += locScore;

        // 3. Date Proximity (default 15)
        int dateScore = computeDateScore(first.getReportDate(), second.getReportDate(), factors);
        totalScore += dateScore;

        // 4. Description and Keyword Similarity (default 25)
        int descScore = computeKeywordScore(first, second, factors);
        totalScore += descScore;

        int boundedScore = Math.max(0, Math.min(100, totalScore));
        return new ScoreResult(boundedScore, factors);
    }

    private int computeLocationScore(String loc1, String loc2, List<String> factors) {
        if (loc1 == null || loc1.isBlank() || loc2 == null || loc2.isBlank()) {
            return 0;
        }

        String norm1 = normalizeLocationText(loc1);
        String norm2 = normalizeLocationText(loc2);

        if (norm1.equals(norm2)) {
            factors.add("Exact location match (" + loc1 + ")");
            return locationWeight;
        }

        if (norm1.contains(norm2) || norm2.contains(norm1)) {
            int score = (int) Math.round(locationWeight * 0.85);
            factors.add("Partial location match (" + loc1 + " / " + loc2 + ")");
            return score;
        }

        Set<String> tokens1 = tokenize(norm1);
        Set<String> tokens2 = tokenize(norm2);
        Set<String> sharedLocTokens = intersection(tokens1, tokens2);
        if (!sharedLocTokens.isEmpty()) {
            double overlapRatio = (2.0 * sharedLocTokens.size()) / (tokens1.size() + tokens2.size());
            int score = (int) Math.round(locationWeight * Math.max(0.65, overlapRatio));
            factors.add("Shared location keywords (" + String.join(", ", sharedLocTokens) + ")");
            return Math.min(locationWeight, score);
        }

        Set<String> zones1 = detectZones(tokens1);
        Set<String> zones2 = detectZones(tokens2);
        Set<String> sharedZones = intersection(zones1, zones2);
        if (!sharedZones.isEmpty()) {
            int score = (int) Math.round(locationWeight * 0.65);
            factors.add("Same campus zone (" + String.join(", ", sharedZones) + ")");
            return score;
        }

        return 0;
    }

    private int computeDateScore(LocalDate d1, LocalDate d2, List<String> factors) {
        if (d1 == null || d2 == null) {
            return 0;
        }
        long daysDiff = Math.abs(ChronoUnit.DAYS.between(d1, d2));
        if (daysDiff == 0) {
            factors.add("Reported on the same date (" + d1 + ")");
            return dateWeight;
        }
        if (daysDiff <= 2) {
            factors.add("Reported within " + daysDiff + " day(s)");
            return (int) Math.round(dateWeight * 0.80);
        }
        if (daysDiff <= 5) {
            factors.add("Reported within " + daysDiff + " days");
            return (int) Math.round(dateWeight * 0.60);
        }
        if (daysDiff <= 10) {
            factors.add("Reported within " + daysDiff + " days");
            return (int) Math.round(dateWeight * 0.35);
        }
        if (daysDiff <= dateWindowDays) {
            factors.add("Reported within " + dateWindowDays + "-day window");
            return (int) Math.round(dateWeight * 0.15);
        }
        return 0;
    }

    private int computeKeywordScore(Item first, Item second, List<String> factors) {
        String text1 = safeStr(first.getTitle()) + " " + safeStr(first.getDescription());
        String text2 = safeStr(second.getTitle()) + " " + safeStr(second.getDescription());

        Set<String> tokens1 = tokenizeWithoutStopWords(text1);
        Set<String> tokens2 = tokenizeWithoutStopWords(text2);

        if (tokens1.isEmpty() || tokens2.isEmpty()) {
            return 0;
        }

        Set<String> shared = intersection(tokens1, tokens2);
        if (shared.isEmpty()) {
            return 0;
        }

        Set<String> union = new HashSet<>(tokens1);
        union.addAll(tokens2);

        double jaccard = (double) shared.size() / union.size();
        double dice = (2.0 * shared.size()) / (tokens1.size() + tokens2.size());
        double combined = (0.4 * jaccard) + (0.6 * dice);

        int score = (int) Math.round(descriptionWeight * Math.min(1.0, combined));
        if (score > 0) {
            List<String> sortedKeywords = shared.stream().sorted().limit(6).toList();
            factors.add("Matching keywords: " + String.join(", ", sortedKeywords));
        }
        return score;
    }

    private Match upsertMatch(Item lostItem, Item foundItem, ScoreResult scoreResult, boolean sendNotifications) {
        Match existing = matchRepository.findByLostItemIdAndFoundItemId(lostItem.getId(), foundItem.getId())
                .orElse(null);
        boolean isNew = existing == null;
        Match match = isNew
                ? new Match(lostItem.getId(), foundItem.getId(), scoreResult.score(), scoreResult.factors())
                : existing;

        match.setMatchScore(scoreResult.score());
        match.setMatchingFactors(scoreResult.factors());

        Match saved;
        try {
            saved = matchRepository.save(match);
        } catch (DuplicateKeyException ex) {
            saved = matchRepository.findByLostItemIdAndFoundItemId(lostItem.getId(), foundItem.getId())
                    .orElse(match);
        }

        if (isNew && sendNotifications) {
            String confidence = MatchResponse.resolveConfidenceLabel(scoreResult.score());
            if (!lostItem.getReportedBy().equals(foundItem.getReportedBy())) {
                notificationService.notifyUser(
                        lostItem.getReportedBy(),
                        confidence + " (" + scoreResult.score() + "%) found for your lost item \""
                                + lostItem.getTitle() + "\": Found \"" + foundItem.getTitle() + "\" at " + foundItem.getLocation() + ".",
                        NotificationType.MATCH_FOUND,
                        foundItem.getId()
                );
                notificationService.notifyUser(
                        foundItem.getReportedBy(),
                        confidence + " (" + scoreResult.score() + "%) found for your found report \""
                                + foundItem.getTitle() + "\": Lost \"" + lostItem.getTitle() + "\".",
                        NotificationType.MATCH_FOUND,
                        lostItem.getId()
                );
            }
        }
        return saved;
    }

    private MatchResponse toResponse(Match match, Item sourceItem, Item candidateItem) {
        MatchResponse res = new MatchResponse();
        res.setId(match.getId());
        res.setLostItemId(match.getLostItemId());
        res.setFoundItemId(match.getFoundItemId());
        res.setMatchScore(match.getMatchScore());
        res.setMatchingFactors(match.getMatchingFactors());
        res.setStatus(match.getStatus());
        res.setSourceItem(ItemResponse.fromItem(sourceItem, false));
        res.setMatchedItem(ItemResponse.fromItem(candidateItem, false));
        res.setCreatedAt(match.getCreatedAt());
        return res;
    }

    public String normalizeText(String input) {
        if (input == null) {
            return "";
        }
        return input.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String normalizeLocationText(String input) {
        return normalizeText(input);
    }

    private Set<String> tokenize(String normalizedText) {
        if (normalizedText.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(normalizedText.split("\\s+"))
                .filter(t -> t.length() > 1)
                .collect(Collectors.toSet());
    }

    private Set<String> tokenizeWithoutStopWords(String rawText) {
        String norm = normalizeText(rawText);
        if (norm.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(norm.split("\\s+"))
                .map(this::simpleStem)
                .filter(t -> t.length() > 1 && !STOP_WORDS.contains(t))
                .collect(Collectors.toSet());
    }

    private String simpleStem(String token) {
        if (token.length() > 4 && token.endsWith("ies")) {
            return token.substring(0, token.length() - 3) + "y";
        }
        if (token.length() > 4 && token.endsWith("es") && !token.endsWith("ses")) {
            return token;
        }
        if (token.length() > 3 && token.endsWith("s") && !token.endsWith("ss")) {
            return token.substring(0, token.length() - 1);
        }
        return token;
    }

    private Set<String> detectZones(Set<String> tokens) {
        Set<String> zones = new HashSet<>();
        for (Map.Entry<String, Set<String>> entry : LOCATION_ZONES.entrySet()) {
            for (String token : tokens) {
                if (entry.getValue().contains(token)) {
                    zones.add(entry.getKey());
                    break;
                }
            }
        }
        return zones;
    }

    private Set<String> intersection(Set<String> a, Set<String> b) {
        Set<String> result = new HashSet<>(a);
        result.retainAll(b);
        return result;
    }

    private String safeStr(String s) {
        return s == null ? "" : s;
    }

    public record ScoreResult(int score, List<String> factors) {
    }
}
