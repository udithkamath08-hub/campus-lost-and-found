package com.campus.lostfound.service;

import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.model.AuthorizedDirectoryEntry;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.repository.AuthorizedDirectoryRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class InstitutionalDirectoryService {

    public static final String RESTRICTED_ACCESS_MSG =
            "Access restricted. BMSCE FINDIT is exclusively available to verified BMSCE students and faculty members.";

    private static final Logger log = LoggerFactory.getLogger(InstitutionalDirectoryService.class);
    private static final Pattern FACULTY_ID_PATTERN = Pattern.compile("^[A-Z0-9\\-]{4,30}$");

    private final AuthorizedDirectoryRepository directoryRepository;
    private final Set<String> allowedDomains;

    @Autowired(required = false)
    private MongoTemplate mongoTemplate;

    public InstitutionalDirectoryService(
            AuthorizedDirectoryRepository directoryRepository,
            @Value("${app.bmsce.allowed-domains:bmsce.ac.in}") String allowedDomainsCsv) {
        this.directoryRepository = directoryRepository;
        this.allowedDomains = Arrays.stream(allowedDomainsCsv.split(","))
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .filter(s -> !s.isBlank())
                .collect(Collectors.toSet());
    }

    @PostConstruct
    void dropLegacyNonSparseInstitutionalIdIndex() {
        if (mongoTemplate == null) {
            return;
        }
        try {
            IndexOperations indexOps = mongoTemplate.indexOps(AuthorizedDirectoryEntry.class);
            boolean hasLegacy = indexOps.getIndexInfo().stream()
                    .anyMatch(idx -> "institutionalId".equals(idx.getName()) && !idx.isSparse());
            if (hasLegacy) {
                indexOps.dropIndex("institutionalId");
                log.info("Dropped legacy non-sparse institutionalId index on authorized_directory.");
            }
        } catch (Exception ex) {
            log.debug("Legacy institutionalId index check skipped: {}", ex.getMessage());
        }
    }

    public boolean isAllowedInstitutionalEmail(String email) {
        if (email == null || !email.contains("@")) {
            return false;
        }
        String domain = email.substring(email.lastIndexOf('@') + 1).trim().toLowerCase(Locale.ROOT);
        return allowedDomains.contains(domain);
    }

    public String normalizeAndValidateEmployeeId(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            throw new BadRequestException("Employee ID is required for faculty registration.");
        }
        String normalized = employeeId.trim().toUpperCase(Locale.ROOT);
        if (!FACULTY_ID_PATTERN.matcher(normalized).matches()) {
            throw new BadRequestException("Invalid Employee ID format (4-30 alphanumeric characters).");
        }
        return normalized;
    }

    public boolean verifyAgainstAuthorizedDirectory(Role role, String institutionalId, String email) {
        if (role == null || email == null || email.isBlank()) {
            return false;
        }
        if (role == Role.STUDENT) {
            return directoryRepository
                    .findFirstByRoleAndEmailIgnoreCaseAndActiveTrue(Role.STUDENT, email.trim())
                    .isPresent();
        }
        if (institutionalId == null || institutionalId.isBlank()) {
            return false;
        }
        Optional<AuthorizedDirectoryEntry> entry = directoryRepository
                .findByRoleAndInstitutionalIdIgnoreCaseAndEmailIgnoreCaseAndActiveTrue(
                        role, institutionalId.trim(), email.trim());
        return entry.isPresent();
    }

    public AuthorizedDirectoryEntry addDirectoryEntry(Role role, String institutionalId, String email, String fullName, String department) {
        if (role != Role.STUDENT && role != Role.FACULTY) {
            throw new BadRequestException("Directory entries only apply to STUDENT or FACULTY roles.");
        }
        if (!isAllowedInstitutionalEmail(email)) {
            throw new BadRequestException("Directory email must belong to an approved BMSCE domain.");
        }
        String normId = null;
        if (role == Role.FACULTY) {
            normId = normalizeAndValidateEmployeeId(institutionalId);
        } else if (institutionalId != null && !institutionalId.isBlank()) {
            normId = institutionalId.trim().toUpperCase(Locale.ROOT);
        }

        AuthorizedDirectoryEntry entry = new AuthorizedDirectoryEntry();
        entry.setRole(role);
        entry.setInstitutionalId(normId);
        entry.setEmail(email.trim().toLowerCase(Locale.ROOT));
        entry.setFullName(fullName.trim());
        entry.setDepartment(department != null ? department.trim() : null);
        entry.setActive(true);
        return directoryRepository.save(entry);
    }

    public List<AuthorizedDirectoryEntry> getAllDirectoryEntries() {
        return directoryRepository.findAllByOrderByCreatedAtDesc();
    }
}
