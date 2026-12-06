package com.campus.lostfound.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.LocalDate;

@Document(collection = "items")
@CompoundIndexes({
        @CompoundIndex(name = "type_status_idx", def = "{'reportType': 1, 'status': 1}"),
        @CompoundIndex(name = "category_status_idx", def = "{'category': 1, 'status': 1}")
})
public class Item {

    @Id
    private String id;

    @Indexed(unique = true)
    private String reportCode;

    @NotBlank(message = "Item name is required")
    @Size(min = 2, max = 120, message = "Item name must be between 2 and 120 characters")
    private String title;

    @NotBlank(message = "Description is required")
    @Size(min = 5, max = 2000, message = "Description must be between 5 and 2000 characters")
    private String description;

    @NotNull(message = "Category is required")
    private ItemCategory category;

    @NotNull(message = "Report type is required")
    private ReportType reportType;

    @NotBlank(message = "Location is required")
    @Size(max = 150, message = "Location must not exceed 150 characters")
    @Indexed
    private String location;

    @NotNull(message = "Date is required")
    private LocalDate reportDate;

    private String approximateTime;

    private String imagePath;

    /**
     * Private identifying details (e.g., serial numbers, contents, hidden markings).
     * Never exposed in public browse/details pages or unauthenticated API responses.
     */
    private String privateIdentifyingInfo;

    /**
     * Relevant for FOUND items: HELD_BY_FINDER or CAMPUS_SECURITY.
     */
    private CustodyType custodyType;

    @Indexed
    @NotBlank
    private String reportedBy;

    private String reportedByName;

    @NotNull
    private ItemStatus status = ItemStatus.OPEN;

    private boolean qrEligible = false;

    @Indexed(sparse = true)
    private String qrTokenHash;

    private Instant qrTokenExpiresAt;

    private boolean qrRevoked = false;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public Item() {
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

    public String getImagePath() {
        return imagePath;
    }

    public void setImagePath(String imagePath) {
        this.imagePath = imagePath;
    }

    public String getPrivateIdentifyingInfo() {
        return privateIdentifyingInfo;
    }

    public void setPrivateIdentifyingInfo(String privateIdentifyingInfo) {
        this.privateIdentifyingInfo = privateIdentifyingInfo;
    }

    public CustodyType getCustodyType() {
        return custodyType;
    }

    public void setCustodyType(CustodyType custodyType) {
        this.custodyType = custodyType;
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

    public String getQrTokenHash() {
        return qrTokenHash;
    }

    public void setQrTokenHash(String qrTokenHash) {
        this.qrTokenHash = qrTokenHash;
    }

    public Instant getQrTokenExpiresAt() {
        return qrTokenExpiresAt;
    }

    public void setQrTokenExpiresAt(Instant qrTokenExpiresAt) {
        this.qrTokenExpiresAt = qrTokenExpiresAt;
    }

    public boolean isQrRevoked() {
        return qrRevoked;
    }

    public void setQrRevoked(boolean qrRevoked) {
        this.qrRevoked = qrRevoked;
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
