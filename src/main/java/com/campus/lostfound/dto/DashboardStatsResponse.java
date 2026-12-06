package com.campus.lostfound.dto;

public class DashboardStatsResponse {

    private long totalUsers;
    private long totalLostReports;
    private long totalFoundReports;
    private long openReports;
    private long pendingClaims;
    private long approvedClaims;
    private long recoveredItems;
    private double recoveryPercentage;
    private long possibleMatches;
    private long unreadNotifications;

    public long getTotalUsers() {
        return totalUsers;
    }

    public void setTotalUsers(long totalUsers) {
        this.totalUsers = totalUsers;
    }

    public long getTotalLostReports() {
        return totalLostReports;
    }

    public void setTotalLostReports(long totalLostReports) {
        this.totalLostReports = totalLostReports;
    }

    public long getTotalFoundReports() {
        return totalFoundReports;
    }

    public void setTotalFoundReports(long totalFoundReports) {
        this.totalFoundReports = totalFoundReports;
    }

    public long getOpenReports() {
        return openReports;
    }

    public void setOpenReports(long openReports) {
        this.openReports = openReports;
    }

    public long getPendingClaims() {
        return pendingClaims;
    }

    public void setPendingClaims(long pendingClaims) {
        this.pendingClaims = pendingClaims;
    }

    public long getApprovedClaims() {
        return approvedClaims;
    }

    public void setApprovedClaims(long approvedClaims) {
        this.approvedClaims = approvedClaims;
    }

    public long getRecoveredItems() {
        return recoveredItems;
    }

    public void setRecoveredItems(long recoveredItems) {
        this.recoveredItems = recoveredItems;
    }

    public double getRecoveryPercentage() {
        return recoveryPercentage;
    }

    public void setRecoveryPercentage(double recoveryPercentage) {
        this.recoveryPercentage = recoveryPercentage;
    }

    public long getPossibleMatches() {
        return possibleMatches;
    }

    public void setPossibleMatches(long possibleMatches) {
        this.possibleMatches = possibleMatches;
    }

    public long getUnreadNotifications() {
        return unreadNotifications;
    }

    public void setUnreadNotifications(long unreadNotifications) {
        this.unreadNotifications = unreadNotifications;
    }
}
