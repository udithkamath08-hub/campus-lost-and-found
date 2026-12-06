package com.campus.lostfound.dto;

import com.campus.lostfound.model.ClaimStatus;
import jakarta.validation.constraints.Size;

public class ClaimDecisionRequest {

    @Size(max = 1000, message = "Remarks must not exceed 1000 characters")
    private String adminRemarks;

    private ClaimStatus status;

    public String getAdminRemarks() {
        return adminRemarks;
    }

    public void setAdminRemarks(String adminRemarks) {
        this.adminRemarks = adminRemarks;
    }

    public ClaimStatus getStatus() {
        return status;
    }

    public void setStatus(ClaimStatus status) {
        this.status = status;
    }
}
