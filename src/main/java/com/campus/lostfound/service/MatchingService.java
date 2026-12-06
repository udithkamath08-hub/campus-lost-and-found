package com.campus.lostfound.service;

import com.campus.lostfound.dto.ItemResponse;
import com.campus.lostfound.dto.MatchResponse;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.Match;
import com.campus.lostfound.model.MatchConfidence;
import com.campus.lostfound.model.MatchStatus;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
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
            "campus", "someone", "left", "dropped", "picked", "bmsce"
    );

    private static final Map<String, Set<String>> LOCATION_ZONES = Map.of(
            "LIBRARY", Set.of("library", "reading", "study", "archive", "periodical", "bookbank"),
            "ACADEMIC", Set.of("block", "building", "hall", "lecture", "classroom", "department", "science", "engineering", "cs", "it", "math", "physics", "chemistry", "lab", "laboratory", "seminar", "pg", "platinum", "jubilee"),
            "DINING", Set.of("cafeteria", "canteen", "mess", "food", "dining", "cafe", "coffee", "tuck", "court", "vidyarthi"),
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
    private final EmailNotificationService emailNotificationService;
    private final SmsNotificationService smsNotificationService;

    private final int nameWeight;
    private final int categoryWeight;
    private final int descriptionWeight;
    private final int locationWeight;
    private final int dateWeight;
    private final int minScore;
    private final int highConfidenceThreshold;
    private final int dateWindowDays;
    private final boolean asyncNotifications;

    public MatchingService(
            ItemRepository itemRepository,
            MatchRepository matchRepository,
            NotificationService notificationService,
            EmailNotificationService emailNotificationService,
            SmsNotificationService smsNotificationService,
            @Value("${app.matching.weight.name:30}") int nameWeight,
            @Value("${app.matching.weight.category:20}") int categoryWeight,
            @Value("${app.matching.weight.description:20}") int descriptionWeight,
            @Value("${app.matching.weight.location:15}") int locationWeight,
            @Value("${app.matching.weight.date:15}") int dateWeight,
            @Value("${app.matching.min-score:50}") int minScore,
            @Value("${app.matching.high-confidence-score:75}") int highConfidenceThreshold,
            @Value("${app.matching.date-window-days:14}") int dateWindowDays,
            @Value("${app.notifications.async:false}") boolean asyncNotifications) {
        this.itemRepository = itemRepository;
        this.matchRepository = matchRepository;
        this.notificationService = notificationService;
        this.emailNotificationService = emailNotificationService;
        this.smsNotificationService = smsNotificationService;
        this.nameWeight = nameWeight;
        this.categoryWeight = categoryWeight;
        this.descriptionWeight = descriptionWeight;
        this.locationWeight = locationWeight;
        this.dateWeight = dateWeight;
        this.minScore = minScore;
        this.highConfidenceThreshold = highConfidenceThreshold;
        this.dateWindowDays = dateWindowDays;
        this.asyncNotifications = asyncNotifications;
    }

    /**
     * Generates and persists match recommendations bidirectionally when a report is created or updated.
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

    public List<MatchResponse> getAllMatchesForAdmin(MatchConfidence confidenceFilter) {
        List<Match> matches = confidenceFilter != null
                ? matchRepository.findByConfidenceOrderByMatchScoreDescCreatedAtDesc(confidenceFilter)
                : matchRepository.findAllByOrderByMatchScoreDescCreatedAtDesc();

        Set<String> itemIds = new HashSet<>();
        matches.forEach(m -> {
            itemIds.add(m.getLostItemId());
            itemIds.add(m.getFoundItemId());
        });
        Map<String, Item> itemsById = itemRepository.findAllById(itemIds).stream()
                .collect(Collectors.toMap(Item::getId, Function.identity()));

        List<MatchResponse> responses = new ArrayList<>();
        for (Match m : matches) {
            Item lost = itemsById.get(m.getLostItemId());
            Item found = itemsById.get(m.getFoundItemId());
            if (lost == null || found == null) {
                continue;
            }
            responses.add(toResponse(m, lost, found));
        }
        return responses;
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

        // 1. Item Name & Keywords Similarity (30%)
        totalScore += computeTextSimilarityScore(
                first.getTitle(), second.getTitle(), nameWeight, "Item name/keywords", factors);

        // 2. Category Similarity (20%)
        if (first.getCategory() != null && first.getCategory() == second.getCategory()) {
            totalScore += categoryWeight;
            factors.add("Exact category match (" + first.getCategory().getDisplayName() + ")");
        }

        // 3. Description Similarity (20%)
        totalScore += computeTextSimilarityScore(
                first.getDescription(), second.getDescription(), descriptionWeight, "Description keywords", factors);

        // 4. Location Similarity (15%)
        totalScore += computeLocationScore(first.getLocation(), second.getLocation(), factors);

        // 5. Date Proximity (15%)
        totalScore += computeDateScore(first.getReportDate(), second.getReportDate(), factors);

        int boundedScore = Math.max(0, Math.min(100, totalScore));
        return new ScoreResult(boundedScore, factors);
    }

    private int computeTextSimilarityScore(String raw1, String raw2, int weight, String label, List<String> factors) {
        Set<String> tokens1 = tokenizeWithoutStopWords(safeStr(raw1));
        Set<String> tokens2 = tokenizeWithoutStopWords(safeStr(raw2));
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
        double combined = (0.35 * jaccard) + (0.65 * dice);

        int score = (int) Math.round(weight * Math.min(1.0, combined));
        if (score > 0) {
            List<String> sortedKeywords = shared.stream().sorted().limit(6).toList();
            factors.add(label + ": " + String.join(", ", sortedKeywords));
        }
        return score;
    }

    private int computeLocationScore(String loc1, String loc2, List<String> factors) {
        if (loc1 == null || loc1.isBlank() || loc2 == null || loc2.isBlank()) {
            return 0;
        }
        String norm1 = normalizeText(loc1);
        String norm2 = normalizeText(loc2);

        if (norm1.equals(norm2)) {
            factors.add("Exact location match (" + loc1 + ")");
            return locationWeight;
        }
        if (norm1.contains(norm2) || norm2.contains(norm1)) {
            factors.add("Partial location match (" + loc1 + " / " + loc2 + ")");
            return (int) Math.round(locationWeight * 0.85);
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
            factors.add("Same campus zone (" + String.join(", ", sharedZones) + ")");
            return (int) Math.round(locationWeight * 0.65);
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

    private Match upsertMatch(Item lostItem, Item foundItem, ScoreResult scoreResult, boolean triggerNotifications) {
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

        // Only HIGH-confidence matches (>= 75) trigger student notifications (Email + SMS + In-App)
        if (isNew && triggerNotifications
                && saved.getMatchScore() >= highConfidenceThreshold
                && !lostItem.getReportedBy().equals(foundItem.getReportedBy())) {
            final Match finalSaved = saved;
            Runnable dispatchTask = () -> dispatchHighConfidenceNotifications(finalSaved, lostItem, foundItem);
            if (asyncNotifications) {
                CompletableFuture.runAsync(dispatchTask);
            } else {
                dispatchTask.run();
            }
        }
        return saved;
    }

    private void dispatchHighConfidenceNotifications(Match saved, Item lostItem, Item foundItem) {
        var emailRecord = emailNotificationService.sendHighConfidenceMatchEmail(saved, lostItem, foundItem);
        var smsRecord = smsNotificationService.sendHighConfidenceMatchSms(saved, lostItem, foundItem);
        notificationService.notifyHighConfidenceMatch(
                saved, lostItem, foundItem,
                emailRecord != null,
                smsRecord != null
        );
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
