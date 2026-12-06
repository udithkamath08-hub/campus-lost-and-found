package com.campus.lostfound.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ClaimRequest {

    @NotBlank(message = "Item ID is required")
    private String itemId;

    @NotBlank(message = "Ownership description is required")
    @Size(min = 10, max = 2000, message = "Ownership description must be between 10 and 2000 characters")
    private String proofDescription;

    @Size(max = 1500, message = "Private identifying details must not exceed 1500 characters")
    private String privateIdentifyingDetails;

    public String getItemId() {
        return itemId;
    }

    public void setItemId(String itemId) {
        this.itemId = itemId;
    }

    public String getProofDescription() {
        return proofDescription;
    }

    public void setProofDescription(String proofDescription) {
        this.proofDescription = proofDescription;
    }

    public String getPrivateIdentifyingDetails() {
        return privateIdentifyingDetails;
    }

    public void setPrivateIdentifyingDetails(String privateIdentifyingDetails) {
        this.privateIdentifyingDetails = privateIdentifyingDetails;
    }
}
