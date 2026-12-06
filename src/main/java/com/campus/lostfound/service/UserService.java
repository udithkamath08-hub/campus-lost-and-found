package com.campus.lostfound.service;

import com.campus.lostfound.dto.NotificationPreferencesRequest;
import com.campus.lostfound.dto.ProfileUpdateRequest;
import com.campus.lostfound.dto.RegisterRequest;
import com.campus.lostfound.dto.StaffAccountRequest;
import com.campus.lostfound.dto.UserResponse;
import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.DuplicateResourceException;
import com.campus.lostfound.exception.ResourceNotFoundException;
import com.campus.lostfound.exception.UnauthorizedException;
import com.campus.lostfound.model.AccountApprovalStatus;
import com.campus.lostfound.model.OtpPurpose;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.UserRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final InstitutionalDirectoryService directoryService;
    private final OtpService otpService;
    private final EmailNotificationService emailNotificationService;
    private final SmsNotificationService smsNotificationService;
    private final AuditLogService auditLogService;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            InstitutionalDirectoryService directoryService,
            OtpService otpService,
            EmailNotificationService emailNotificationService,
            SmsNotificationService smsNotificationService,
            AuditLogService auditLogService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.directoryService = directoryService;
        this.otpService = otpService;
        this.emailNotificationService = emailNotificationService;
        this.smsNotificationService = smsNotificationService;
        this.auditLogService = auditLogService;
    }

    public UserResponse register(RegisterRequest request) {
        if (request.getRole() != Role.STUDENT && request.getRole() != Role.FACULTY) {
            auditLogService.record("REGISTRATION_REJECTED", null, request.getEmail(), null,
                    "Attempted self-registration with restricted role: " + request.getRole(), true);
            throw new UnauthorizedException(InstitutionalDirectoryService.RESTRICTED_ACCESS_MSG);
        }

        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (!directoryService.isAllowedInstitutionalEmail(normalizedEmail)) {
            auditLogService.record("OUTSIDER_REGISTRATION_BLOCKED", null, normalizedEmail, null,
                    "Blocked non-BMSCE domain registration attempt", true);
            throw new UnauthorizedException(InstitutionalDirectoryService.RESTRICTED_ACCESS_MSG);
        }

        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Password and confirm password do not match.");
        }

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this BMSCE email address already exists.");
        }

        User user = new User();
        user.setName(request.getName().trim());
        user.setEmail(normalizedEmail);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole(request.getRole());
        user.setEnabled(true);
        user.setEmailVerified(false);
        user.setDirectoryVerified(false);
        user.setApprovalStatus(AccountApprovalStatus.PENDING_EMAIL_OTP);
        user.setEmailNotificationsEnabled(true);
        user.setSmsNotificationsEnabled(false);

        if (request.getDepartment() == null || request.getDepartment().isBlank()) {
            throw new BadRequestException("Department is required.");
        }
        user.setDepartment(request.getDepartment().trim());

        if (request.getRole() == Role.STUDENT) {
            String usn = directoryService.normalizeAndValidateUsn(request.getUsn());
            if (userRepository.existsByUsnIgnoreCase(usn)) {
                throw new DuplicateResourceException("An account is already registered for USN " + usn + ".");
            }
            if (request.getAcademicYear() == null || request.getAcademicYear().isBlank()) {
                throw new BadRequestException("Current academic year is required for student registration.");
            }
            user.setUsn(usn);
            user.setAcademicYear(request.getAcademicYear().trim());
        } else {
            String empId = directoryService.normalizeAndValidateEmployeeId(request.getEmployeeId());
            if (userRepository.existsByEmployeeIdIgnoreCase(empId)) {
                throw new DuplicateResourceException("An account is already registered for Employee ID " + empId + ".");
            }
            user.setEmployeeId(empId);
        }

        if (request.getPhone() != null && !request.getPhone().isBlank()) {
            user.setPhone(request.getPhone().trim());
        }

        User saved;
        try {
            saved = userRepository.save(user);
        } catch (DuplicateKeyException ex) {
            throw new DuplicateResourceException("An account with these institutional credentials already exists.");
        }

        String otp = otpService.issueOtp(saved.getId(), saved.getEmail(), OtpPurpose.EMAIL_VERIFICATION);
        emailNotificationService.sendVerificationOtpEmail(saved, otp);
        auditLogService.record("REGISTRATION_INITIATED", saved.getId(), saved.getEmail(), saved.getId(),
                "Registered " + saved.getRole() + "; Email OTP issued", false);

        return UserResponse.fromUser(saved);
    }

    public UserResponse verifyEmailOtp(String email, String otpCode) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Institutional email is required.");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found for email: " + normalizedEmail));

        otpService.verifyOtp(user.getId(), normalizedEmail, OtpPurpose.EMAIL_VERIFICATION, otpCode);
        user.setEmailVerified(true);

        String instId = user.getRole() == Role.STUDENT ? user.getUsn() : user.getEmployeeId();
        boolean inDirectory = directoryService.verifyAgainstAuthorizedDirectory(user.getRole(), instId, normalizedEmail);
        user.setDirectoryVerified(inDirectory);

        if (inDirectory) {
            user.setApprovalStatus(AccountApprovalStatus.APPROVED);
            user.setApprovalRemarks("Automatically verified against authorized BMSCE directory.");
            auditLogService.record("ACCOUNT_DIRECTORY_VERIFIED", user.getId(), user.getEmail(), user.getId(),
                    "Verified email OTP and matched authorized BMSCE directory (" + instId + ")", false);
        } else {
            user.setApprovalStatus(AccountApprovalStatus.PENDING_ADMIN_APPROVAL);
            user.setApprovalRemarks("Email verified. Awaiting manual administrator verification of institutional ID.");
            auditLogService.record("ACCOUNT_PENDING_APPROVAL", user.getId(), user.getEmail(), user.getId(),
                    "Email OTP verified; queued for manual admin approval (" + instId + ")", false);
        }

        return UserResponse.fromUser(userRepository.save(user));
    }

    public void resendEmailOtp(String email) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Institutional email is required.");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found."));
        if (user.isEmailVerified()) {
            throw new BadRequestException("Your email address is already verified.");
        }
        String otp = otpService.issueOtp(user.getId(), normalizedEmail, OtpPurpose.EMAIL_VERIFICATION);
        emailNotificationService.sendVerificationOtpEmail(user, otp);
    }

    public void sendMobileVerificationOtp(String userId, String rawPhone, boolean consentGiven) {
        if (!consentGiven) {
            throw new BadRequestException("Explicit consent is required before enabling SMS notifications.");
        }
        User user = getUserEntityById(userId);
        String normalizedPhone = smsNotificationService.normalizeIndianMobile(rawPhone);

        user.setPhone(normalizedPhone);
        user.setMobileVerified(false);
        user.setSmsConsentGiven(true);
        user.setSmsConsentAt(Instant.now());
        user.setSmsNotificationsEnabled(false);
        userRepository.save(user);

        String otp = otpService.issueOtp(user.getId(), normalizedPhone, OtpPurpose.MOBILE_VERIFICATION);
        boolean sent = smsNotificationService.sendTransactionalOtpSms(normalizedPhone, otp);
        if (!sent) {
            throw new BadRequestException("Could not dispatch mobile OTP SMS: "
                    + smsNotificationService.getConfigurationStatusMessage());
        }
    }

    public UserResponse verifyMobileOtp(String userId, String rawPhone, String otpCode) {
        User user = getUserEntityById(userId);
        String normalizedPhone = smsNotificationService.normalizeIndianMobile(rawPhone);
        if (!user.isSmsConsentGiven()) {
            throw new BadRequestException("Explicit SMS consent must be recorded before verifying mobile number.");
        }
        otpService.verifyOtp(user.getId(), normalizedPhone, OtpPurpose.MOBILE_VERIFICATION, otpCode);
        user.setPhone(normalizedPhone);
        user.setMobileVerified(true);
        user.setSmsNotificationsEnabled(true);
        auditLogService.record("MOBILE_OTP_VERIFIED", user.getId(), user.getEmail(), user.getId(),
                "Verified mobile number for SMS notifications", false);
        return UserResponse.fromUser(userRepository.save(user));
    }

    public UserResponse updateNotificationPreferences(String userId, NotificationPreferencesRequest req) {
        User user = getUserEntityById(userId);
        user.setEmailNotificationsEnabled(req.isEmailNotificationsEnabled());
        if (req.isSmsNotificationsEnabled()) {
            if (!user.isMobileVerified() || !user.isSmsConsentGiven()) {
                throw new BadRequestException("Verify your mobile number via OTP and provide SMS consent before enabling SMS alerts.");
            }
            user.setSmsNotificationsEnabled(true);
        } else {
            user.setSmsNotificationsEnabled(false);
        }
        return UserResponse.fromUser(userRepository.save(user));
    }

    public UserResponse approveAccount(String targetUserId, String remarks, User admin) {
        requireAdminOnly(admin);
        User user = getUserEntityById(targetUserId);
        user.setApprovalStatus(AccountApprovalStatus.APPROVED);
        user.setEnabled(true);
        user.setApprovalRemarks(remarks != null && !remarks.isBlank()
                ? remarks.trim()
                : "Approved by BMSCE administration.");
        auditLogService.record("ACCOUNT_APPROVED", admin.getId(), admin.getEmail(), user.getId(),
                "Approved account " + user.getEmail() + " (" + user.getRole() + ")", false);
        return UserResponse.fromUser(userRepository.save(user));
    }

    public UserResponse rejectAccount(String targetUserId, String remarks, User admin) {
        requireAdminOnly(admin);
        if (targetUserId.equals(admin.getId())) {
            throw new BadRequestException("Administrators cannot reject their own account.");
        }
        User user = getUserEntityById(targetUserId);
        user.setApprovalStatus(AccountApprovalStatus.REJECTED);
        user.setEnabled(false);
        user.setApprovalRemarks(remarks != null && !remarks.isBlank()
                ? remarks.trim()
                : "Institutional credentials could not be verified.");
        auditLogService.record("ACCOUNT_REJECTED", admin.getId(), admin.getEmail(), user.getId(),
                "Rejected account " + user.getEmail() + ": " + user.getApprovalRemarks(), true);
        return UserResponse.fromUser(userRepository.save(user));
    }

    public UserResponse createStaffAccount(StaffAccountRequest req, User admin) {
        requireAdminOnly(admin);
        if (req.getRole() != Role.CAMPUS_SECURITY && req.getRole() != Role.ADMIN) {
            throw new BadRequestException("Staff creation is for CAMPUS_SECURITY or ADMIN roles.");
        }
        String email = req.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("An account with this email already exists.");
        }
        User staff = new User(req.getName().trim(), email, passwordEncoder.encode(req.getPassword()), req.getRole());
        staff.setDepartment(req.getDepartment() != null && !req.getDepartment().isBlank()
                ? req.getDepartment().trim()
                : "Campus Security");
        staff.setEmailVerified(true);
        staff.setDirectoryVerified(true);
        staff.setApprovalStatus(AccountApprovalStatus.APPROVED);
        User saved = userRepository.save(staff);
        auditLogService.record("STAFF_ACCOUNT_CREATED", admin.getId(), admin.getEmail(), saved.getId(),
                "Created " + saved.getRole() + " account for " + saved.getEmail(), false);
        return UserResponse.fromUser(saved);
    }

    public User getUserEntityById(String id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    public User getUserEntityByEmail(String email) {
        return userRepository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    public UserResponse getProfile(String userId) {
        return UserResponse.fromUser(getUserEntityById(userId));
    }

    public UserResponse updateProfile(String userId, ProfileUpdateRequest request) {
        User user = getUserEntityById(userId);
        user.setName(request.getName().trim());
        user.setDepartment(request.getDepartment() != null ? request.getDepartment().trim() : null);
        if (request.getPhone() != null && !request.getPhone().isBlank()) {
            String trimmed = request.getPhone().trim();
            if (!trimmed.equals(user.getPhone())) {
                user.setPhone(trimmed);
                user.setMobileVerified(false);
                user.setSmsNotificationsEnabled(false);
            }
        }
        return UserResponse.fromUser(userRepository.save(user));
    }

    public List<UserResponse> getAllUsers() {
        return userRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(UserResponse::fromUser)
                .toList();
    }

    public List<UserResponse> getPendingApprovalUsers() {
        return userRepository.findByApprovalStatusOrderByCreatedAtDesc(AccountApprovalStatus.PENDING_ADMIN_APPROVAL)
                .stream()
                .map(UserResponse::fromUser)
                .toList();
    }

    public UserResponse setUserEnabled(String targetUserId, boolean enabled, String currentAdminId) {
        if (targetUserId.equals(currentAdminId) && !enabled) {
            throw new BadRequestException("Administrators cannot suspend their own account.");
        }
        User user = getUserEntityById(targetUserId);
        user.setEnabled(enabled);
        return UserResponse.fromUser(userRepository.save(user));
    }

    private void requireAdminOnly(User admin) {
        if (admin == null || admin.getRole() != Role.ADMIN) {
            throw new UnauthorizedException("Only administrators can manage accounts.");
        }
    }
}
