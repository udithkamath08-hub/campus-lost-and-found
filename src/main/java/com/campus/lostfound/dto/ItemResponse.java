package com.campus.lostfound.dto;

import com.campus.lostfound.model.CustodyType;
import com.campus.lostfound.model.Item;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.ItemStatus;
import com.campus.lostfound.model.ReportType;

import java.time.Instant;
import java.time.LocalDate;

public class ItemResponse {

    private String id;
    private String reportCode;
    private String title;
    private String description;
    private ItemCategory category;
    private String categoryDisplay;
    private ReportType reportType;
    private String location;
    private LocalDate reportDate;
    private String approximateTime;
    private String imageUrl;
    private CustodyType custodyType;
    private String custodyDisplay;
    private String reportedBy;
    private String reportedByName;
    private ItemStatus status;
    private boolean qrEligible;
    private boolean qrActive;
    private Instant qrTokenExpiresAt;
    private String privateIdentifyingInfo;
    private Instant createdAt;
    private Instant updatedAt;

    public static ItemResponse fromItem(Item item, boolean includePrivateInfo) {
        ItemResponse res = new ItemResponse();
        res.setId(item.getId());
        res.setReportCode(item.getReportCode());
        res.setTitle(item.getTitle());
        res.setDescription(item.getDescription());
        res.setCategory(item.getCategory());
        res.setCategoryDisplay(item.getCategory() != null ? item.getCategory().getDisplayName() : "Other");
        res.setReportType(item.getReportType());
        res.setLocation(item.getLocation());
        res.setReportDate(item.getReportDate());
        res.setApproximateTime(item.getApproximateTime());
        res.setImageUrl(item.getImagePath() != null && !item.getImagePath().isBlank()
                ? "/uploads/files/" + item.getImagePath()
                : null);
        res.setCustodyType(item.getCustodyType());
        res.setCustodyDisplay(item.getCustodyType() != null ? item.getCustodyType().getDisplayName() : null);
        res.setReportedBy(item.getReportedBy());
        res.setReportedByName(item.getReportedByName());
        res.setStatus(item.getStatus());
        res.setQrEligible(item.isQrEligible());
        boolean activeQr = item.isQrEligible()
                && !item.isQrRevoked()
                && item.getQrTokenHash() != null
                && item.getQrTokenExpiresAt() != null
                && item.getQrTokenExpiresAt().isAfter(Instant.now());
        res.setQrActive(activeQr);
        res.setQrTokenExpiresAt(item.getQrTokenExpiresAt());
        if (includePrivateInfo) {
            res.setPrivateIdentifyingInfo(item.getPrivateIdentifyingInfo());
        }
        res.setCreatedAt(item.getCreatedAt());
        res.setUpdatedAt(item.getUpdatedAt());
        return res;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getReportCode() {
        return reportCode;
    }

    public void setReportCode(String reportCode) {
        this.reportCode = reportCode;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public ItemCategory getCategory() {
        return category;
    }

    public void setCategory(ItemCategory category) {
        this.category = category;
    }

    public String getCategoryDisplay() {
        return categoryDisplay;
    }

    public void setCategoryDisplay(String categoryDisplay) {
        this.categoryDisplay = categoryDisplay;
    }

    public ReportType getReportType() {
        return reportType;
    }

    public void setReportType(ReportType reportType) {
        this.reportType = reportType;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public LocalDate getReportDate() {
        return reportDate;
    }

    public void setReportDate(LocalDate reportDate) {
        this.reportDate = reportDate;
    }

    public String getApproximateTime() {
        return approximateTime;
    }

    public void setApproximateTime(String approximateTime) {
        this.approximateTime = approximateTime;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public CustodyType getCustodyType() {
        return custodyType;
    }

    public void setCustodyType(CustodyType custodyType) {
        this.custodyType = custodyType;
    }

    public String getCustodyDisplay() {
        return custodyDisplay;
    }

    public void setCustodyDisplay(String custodyDisplay) {
        this.custodyDisplay = custodyDisplay;
    }

    public String getReportedBy() {
        return reportedBy;
    }

    public void setReportedBy(String reportedBy) {
        this.reportedBy = reportedBy;
    }

    public String getReportedByName() {
        return reportedByName;
    }

    public void setReportedByName(String reportedByName) {
        this.reportedByName = reportedByName;
    }

    public ItemStatus getStatus() {
        return status;
    }

    public void setStatus(ItemStatus status) {
        this.status = status;
    }

    public boolean isQrEligible() {
        return qrEligible;
    }

    public void setQrEligible(boolean qrEligible) {
        this.qrEligible = qrEligible;
    }

    public boolean isQrActive() {
        return qrActive;
    }

    public void setQrActive(boolean qrActive) {
        this.qrActive = qrActive;
    }

    public Instant getQrTokenExpiresAt() {
        return qrTokenExpiresAt;
    }

    public void setQrTokenExpiresAt(Instant qrTokenExpiresAt) {
        this.qrTokenExpiresAt = qrTokenExpiresAt;
    }

    public String getPrivateIdentifyingInfo() {
        return privateIdentifyingInfo;
    }

    public void setPrivateIdentifyingInfo(String privateIdentifyingInfo) {
        this.privateIdentifyingInfo = privateIdentifyingInfo;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
