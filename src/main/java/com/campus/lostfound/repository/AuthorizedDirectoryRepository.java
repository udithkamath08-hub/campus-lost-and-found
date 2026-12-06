package com.campus.lostfound.repository;

import com.campus.lostfound.model.AuthorizedDirectoryEntry;
import com.campus.lostfound.model.Role;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface AuthorizedDirectoryRepository extends MongoRepository<AuthorizedDirectoryEntry, String> {

    Optional<AuthorizedDirectoryEntry> findByRoleAndInstitutionalIdIgnoreCaseAndEmailIgnoreCaseAndActiveTrue(
            Role role, String institutionalId, String email);

    Optional<AuthorizedDirectoryEntry> findFirstByRoleAndEmailIgnoreCaseAndActiveTrue(Role role, String email);

    boolean existsByInstitutionalIdIgnoreCase(String institutionalId);

    boolean existsByEmailIgnoreCase(String email);

    List<AuthorizedDirectoryEntry> findAllByOrderByCreatedAtDesc();
}
