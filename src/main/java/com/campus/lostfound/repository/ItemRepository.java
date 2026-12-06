package com.campus.lostfound.repository;

import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.ReportType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ItemRepository extends MongoRepository<Item, String> {

    Optional<Item> findByReportCode(String reportCode);

    Optional<Item> findByReportCodeIgnoreCase(String reportCode);

    Optional<Item> findByQrTokenHash(String qrTokenHash);

    List<Item> findByReportedByOrderByCreatedAtDesc(String reportedBy);

    Page<Item> findByReportedBy(String reportedBy, Pageable pageable);

    List<Item> findByReportTypeAndStatusIn(ReportType reportType, Collection<ItemStatus> statuses);

    List<Item> findByStatusNotOrderByCreatedAtDesc(ItemStatus excludedStatus);

    List<Item> findAllByOrderByCreatedAtDesc();

    long countByReportType(ReportType reportType);

    long countByReportTypeAndStatusNot(ReportType reportType, ItemStatus excludedStatus);

    long countByStatus(ItemStatus status);

    long countByReportedByAndReportType(String reportedBy, ReportType reportType);

    long countByCategoryAndStatus(ItemCategory category, ItemStatus status);

    List<Item> findTop6ByStatusNotOrderByCreatedAtDesc(ItemStatus excludedStatus);
}
