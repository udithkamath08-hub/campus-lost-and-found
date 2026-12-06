package com.campus.lostfound.repository;

import com.campus.lostfound.model.AccountApprovalStatus;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends MongoRepository<User, String> {
    Optional<User> findByEmail(String email);
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmail(String email);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByUsnIgnoreCase(String usn);
    boolean existsByEmployeeIdIgnoreCase(String employeeId);
    Optional<User> findByUsnIgnoreCase(String usn);
    Optional<User> findByEmployeeIdIgnoreCase(String employeeId);
    List<User> findByRole(Role role);
    long countByRole(Role role);
    long countByApprovalStatus(AccountApprovalStatus status);
    List<User> findByApprovalStatusOrderByCreatedAtDesc(AccountApprovalStatus status);
    List<User> findAllByOrderByCreatedAtDesc();
}
