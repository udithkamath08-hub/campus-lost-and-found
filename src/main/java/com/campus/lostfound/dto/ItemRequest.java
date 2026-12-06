package com.campus.lostfound.dto;

import com.campus.lostfound.model.CustodyType;
import com.campus.lostfound.model.ItemCategory;
import com.campus.lostfound.model.ReportType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public class ItemRequest {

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
    private String location;

    @NotNull(message = "Date is required")
    @PastOrPresent(message = "Date cannot be in the future")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate reportDate;

    @Size(max = 60, message = "Approximate time must not exceed 60 characters")
    private String approximateTime;

    @Size(max = 1000, message = "Private identifying info must not exceed 1000 characters")
    private String privateIdentifyingInfo;

    private CustodyType custodyType;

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
}
