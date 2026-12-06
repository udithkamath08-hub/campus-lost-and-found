package com.campus.lostfound.service;

import com.campus.lostfound.dto.ItemRequest;
import com.campus.lostfound.dto.ItemResponse;
import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.ResourceNotFoundException;
import com.campus.lostfound.exception.UnauthorizedException;
import com.campus.lostfound.model.CustodyType;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.NotificationType;
import com.campus.lostfound.model.ReportType;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.ItemRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class ItemService {

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();

    private final ItemRepository itemRepository;
    private final MongoTemplate mongoTemplate;
    private final FileStorageService fileStorageService;
    private final MatchingService matchingService;
    private final NotificationService notificationService;

    public ItemService(
            ItemRepository itemRepository,
            MongoTemplate mongoTemplate,
            FileStorageService fileStorageService,
            MatchingService matchingService,
            NotificationService notificationService) {
        this.itemRepository = itemRepository;
        this.mongoTemplate = mongoTemplate;
        this.fileStorageService = fileStorageService;
        this.matchingService = matchingService;
        this.notificationService = notificationService;
    }

    public ItemResponse createItem(ItemRequest request, MultipartFile image, User reporter) {
        Item item = new Item();
        item.setReportCode(generateUniqueReportCode(request.getReportType()));
        item.setTitle(request.getTitle().trim());
        item.setDescription(request.getDescription().trim());
        item.setCategory(request.getCategory());
        item.setReportType(request.getReportType());
        item.setLocation(request.getLocation().trim());
        item.setReportDate(request.getReportDate());
        item.setApproximateTime(trimToNull(request.getApproximateTime()));
        item.setPrivateIdentifyingInfo(trimToNull(request.getPrivateIdentifyingInfo()));

        if (request.getReportType() == ReportType.FOUND) {
            item.setCustodyType(request.getCustodyType() != null
                    ? request.getCustodyType()
                    : CustodyType.HELD_BY_FINDER);
        } else {
            item.setCustodyType(null);
        }

        if (image != null && !image.isEmpty()) {
            String storedPath = fileStorageService.storeItemImage(image);
            item.setImagePath(storedPath);
        }

        item.setReportedBy(reporter.getId());
        item.setReportedByName(reporter.getName());
        item.setStatus(ItemStatus.OPEN);

        Item saved = itemRepository.save(item);
        matchingService.generateAndSaveMatchesForItem(saved);

        return ItemResponse.fromItem(saved, true);
    }

    public ItemResponse updateItem(String id, ItemRequest request, MultipartFile image, User currentUser) {
        Item existing = getItemEntityById(id);
        boolean isAdmin = currentUser.getRole() == Role.ADMIN;
        boolean isOwner = existing.getReportedBy().equals(currentUser.getId());

        if (!isOwner && !isAdmin) {
            throw new UnauthorizedException("You are not authorized to update this report.");
        }
        if (existing.getStatus() == ItemStatus.RECOVERED || existing.getStatus() == ItemStatus.REMOVED) {
            throw new BadRequestException("Cannot edit a report that is already recovered or removed.");
        }

        existing.setTitle(request.getTitle().trim());
        existing.setDescription(request.getDescription().trim());
        existing.setCategory(request.getCategory());
        existing.setLocation(request.getLocation().trim());
        existing.setReportDate(request.getReportDate());
        existing.setApproximateTime(trimToNull(request.getApproximateTime()));
        existing.setPrivateIdentifyingInfo(trimToNull(request.getPrivateIdentifyingInfo()));

        if (existing.getReportType() == ReportType.FOUND && request.getCustodyType() != null) {
            existing.setCustodyType(request.getCustodyType());
        }

        if (image != null && !image.isEmpty()) {
            String storedPath = fileStorageService.storeItemImage(image);
            existing.setImagePath(storedPath);
        }

        Item updated = itemRepository.save(existing);
        matchingService.generateAndSaveMatchesForItem(updated);

        notificationService.notifyUser(
                existing.getReportedBy(),
                "Your " + existing.getReportType().name().toLowerCase(Locale.ROOT)
                        + " report \"" + existing.getTitle() + "\" (" + existing.getReportCode() + ") was updated.",
                NotificationType.REPORT_UPDATED,
                updated.getId()
        );

        return ItemResponse.fromItem(updated, true);
    }

    public void deleteOrCloseItem(String id, User currentUser) {
        Item existing = getItemEntityById(id);
        boolean isAdmin = currentUser.getRole() == Role.ADMIN;
        boolean isOwner = existing.getReportedBy().equals(currentUser.getId());

        if (!isOwner && !isAdmin) {
            throw new UnauthorizedException("You are not authorized to delete or remove this report.");
        }

        if (isAdmin && !isOwner) {
            existing.setStatus(ItemStatus.REMOVED);
            itemRepository.save(existing);
            notificationService.notifyUser(
                    existing.getReportedBy(),
                    "Your report \"" + existing.getTitle() + "\" (" + existing.getReportCode() + ") was removed by an administrator.",
                    NotificationType.REPORT_UPDATED,
                    existing.getId()
            );
        } else {
            existing.setStatus(ItemStatus.CLOSED);
            itemRepository.save(existing);
        }
    }

    public Item getItemEntityById(String id) {
        return itemRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Item report not found."));
    }

    public ItemResponse getItemDetails(String id, User currentUser) {
        Item item = getItemEntityById(id);
        boolean includePrivate = canViewPrivateDetails(item, currentUser);
        return ItemResponse.fromItem(item, includePrivate);
    }

    public boolean canViewPrivateDetails(Item item, User currentUser) {
        if (currentUser == null) {
            return false;
        }
        return currentUser.getRole() == Role.ADMIN
                || currentUser.getRole() == Role.CAMPUS_SECURITY
                || item.getReportedBy().equals(currentUser.getId());
    }

    public Page<ItemResponse> searchItems(
            String keyword,
            ItemCategory category,
            String location,
            ReportType reportType,
            LocalDate dateFrom,
            LocalDate dateTo,
            ItemStatus status,
            String sortOrder,
            int page,
            int size,
            boolean includeRemoved) {

        List<Criteria> criteriaList = new ArrayList<>();

        if (!includeRemoved && status == null) {
            criteriaList.add(Criteria.where("status").ne(ItemStatus.REMOVED));
        }
        if (status != null) {
            criteriaList.add(Criteria.where("status").is(status));
        }
        if (reportType != null) {
            criteriaList.add(Criteria.where("reportType").is(reportType));
        }
        if (category != null) {
            criteriaList.add(Criteria.where("category").is(category));
        }
        if (location != null && !location.isBlank()) {
            String safeLoc = Pattern.quote(location.trim());
            criteriaList.add(Criteria.where("location").regex(safeLoc, "i"));
        }
        if (dateFrom != null && dateTo != null) {
            criteriaList.add(Criteria.where("reportDate").gte(dateFrom).lte(dateTo));
        } else if (dateFrom != null) {
            criteriaList.add(Criteria.where("reportDate").gte(dateFrom));
        } else if (dateTo != null) {
            criteriaList.add(Criteria.where("reportDate").lte(dateTo));
        }

        if (keyword != null && !keyword.isBlank()) {
            String safeKeyword = Pattern.quote(keyword.trim());
            criteriaList.add(new Criteria().orOperator(
                    Criteria.where("title").regex(safeKeyword, "i"),
                    Criteria.where("description").regex(safeKeyword, "i"),
                    Criteria.where("reportCode").regex(safeKeyword, "i")
            ));
        }

        Query query = new Query();
        if (!criteriaList.isEmpty()) {
            query.addCriteria(new Criteria().andOperator(criteriaList.toArray(new Criteria[0])));
        }

        long total = mongoTemplate.count(query, Item.class);

        Sort.Direction direction = "oldest".equalsIgnoreCase(sortOrder)
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(50, Math.max(1, size)), Sort.by(direction, "createdAt"));
        query.with(pageable);

        List<ItemResponse> items = mongoTemplate.find(query, Item.class)
                .stream()
                .map(item -> ItemResponse.fromItem(item, false))
                .toList();

        return new PageImpl<>(items, pageable, total);
    }

    public List<ItemResponse> getMyReports(String userId) {
        return itemRepository.findByReportedByOrderByCreatedAtDesc(userId)
                .stream()
                .map(item -> ItemResponse.fromItem(item, true))
                .toList();
    }

    public List<ItemResponse> getRecentItems() {
        return itemRepository.findTop6ByStatusNotOrderByCreatedAtDesc(ItemStatus.REMOVED)
                .stream()
                .map(item -> ItemResponse.fromItem(item, false))
                .toList();
    }

    public List<ItemResponse> getAllReportsForAdmin() {
        return itemRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(item -> ItemResponse.fromItem(item, true))
                .toList();
    }

    private String generateUniqueReportCode(ReportType reportType) {
        String prefix = reportType == ReportType.LOST ? "LST" : "FND";
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder(prefix).append("-");
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
            }
            String code = sb.toString();
            if (itemRepository.findByReportCode(code).isEmpty()) {
                return code;
            }
        }
        return prefix + "-" + System.currentTimeMillis();
    }

    private String trimToNull(String val) {
        if (val == null || val.isBlank()) {
            return null;
        }
        return val.trim();
    }
}
