package com.campus.lostfound.config;

import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.name:Campus Administrator}")
    private String adminName;

    @Value("${app.admin.email:}")
    private String adminEmail;

    @Value("${app.admin.password:}")
    private String adminPassword;

    public AdminInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (userRepository.countByRole(Role.ADMIN) > 0) {
            return;
        }

        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            log.warn("No ADMIN account exists in MongoDB. To initialize the first admin account, "
                    + "set APP_ADMIN_EMAIL and APP_ADMIN_PASSWORD environment variables and restart.");
            return;
        }

        String normalizedEmail = adminEmail.trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            log.warn("Configured APP_ADMIN_EMAIL ({}) already belongs to an existing user.", normalizedEmail);
            return;
        }

        User admin = new User(
                adminName.trim(),
                normalizedEmail,
                passwordEncoder.encode(adminPassword),
                Role.ADMIN
        );
        admin.setDepartment("Campus Security & Administration");
        userRepository.save(admin);
        log.info("Initialized initial ADMIN account for {}", normalizedEmail);
    }
}
