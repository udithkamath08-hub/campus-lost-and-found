package com.campus.lostfound.dto;

import com.campus.lostfound.model.AccountApprovalStatus;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;

import java.time.Instant;

public class UserResponse {

    private String id;
    private String name;
    private String email;
    private Role role;
    private boolean enabled;
    private String department;
    private String phone;
    private String usn;
    private String academicYear;
    private String employeeId;
    private boolean emailVerified;
    private boolean directoryVerified;
    private AccountApprovalStatus approvalStatus;
    private String approvalRemarks;
    private boolean mobileVerified;
    private boolean smsConsentGiven;
    private boolean emailNotificationsEnabled;
    private boolean smsNotificationsEnabled;
    private Instant createdAt;

    public static UserResponse fromUser(User user) {
        UserResponse res = new UserResponse();
        res.setId(user.getId());
        res.setName(user.getName());
        res.setEmail(user.getEmail());
        res.setRole(user.getRole());
        res.setEnabled(user.isEnabled());
        res.setDepartment(user.getDepartment());
        res.setPhone(user.getPhone());
        res.setUsn(user.getUsn());
        res.setAcademicYear(user.getAcademicYear());
        res.setEmployeeId(user.getEmployeeId());
        res.setEmailVerified(user.isEmailVerified());
        res.setDirectoryVerified(user.isDirectoryVerified());
        res.setApprovalStatus(user.getApprovalStatus());
        res.setApprovalRemarks(user.getApprovalRemarks());
        res.setMobileVerified(user.isMobileVerified());
        res.setSmsConsentGiven(user.isSmsConsentGiven());
        res.setEmailNotificationsEnabled(user.isEmailNotificationsEnabled());
        res.setSmsNotificationsEnabled(user.isSmsNotificationsEnabled());
        res.setCreatedAt(user.getCreatedAt());
        return res;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getUsn() {
        return usn;
    }

    public void setUsn(String usn) {
        this.usn = usn;
    }

    public String getAcademicYear() {
        return academicYear;
    }

    public void setAcademicYear(String academicYear) {
        this.academicYear = academicYear;
    }

    public String getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(String employeeId) {
        this.employeeId = employeeId;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    public boolean isDirectoryVerified() {
        return directoryVerified;
    }

    public void setDirectoryVerified(boolean directoryVerified) {
        this.directoryVerified = directoryVerified;
    }

    public AccountApprovalStatus getApprovalStatus() {
        return approvalStatus;
    }

    public void setApprovalStatus(AccountApprovalStatus approvalStatus) {
        this.approvalStatus = approvalStatus;
    }

    public String getApprovalRemarks() {
        return approvalRemarks;
    }

    public void setApprovalRemarks(String approvalRemarks) {
        this.approvalRemarks = approvalRemarks;
    }

    public boolean isMobileVerified() {
        return mobileVerified;
    }

    public void setMobileVerified(boolean mobileVerified) {
        this.mobileVerified = mobileVerified;
    }

    public boolean isSmsConsentGiven() {
        return smsConsentGiven;
    }

    public void setSmsConsentGiven(boolean smsConsentGiven) {
        this.smsConsentGiven = smsConsentGiven;
    }

    public boolean isEmailNotificationsEnabled() {
        return emailNotificationsEnabled;
    }

    public void setEmailNotificationsEnabled(boolean emailNotificationsEnabled) {
        this.emailNotificationsEnabled = emailNotificationsEnabled;
    }

    public boolean isSmsNotificationsEnabled() {
        return smsNotificationsEnabled;
    }

    public void setSmsNotificationsEnabled(boolean smsNotificationsEnabled) {
        this.smsNotificationsEnabled = smsNotificationsEnabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
