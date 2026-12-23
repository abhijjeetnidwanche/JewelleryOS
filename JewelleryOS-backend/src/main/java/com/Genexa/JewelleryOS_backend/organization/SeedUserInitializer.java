package com.Genexa.JewelleryOS_backend.organization;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ensures default users exist with valid BCrypt password hashes on initial startup.
 */
@Component
public class SeedUserInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;

    public SeedUserInitializer(
        UserRepository userRepository,
        OrganizationRepository organizationRepository,
        PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (organizationRepository.existsById(1L)) {
            createIfMissing("admin", "Showroom Admin", 1L, 1L, "ADMIN", "Admin@123");
            createIfMissing("cashier", "Billing Cashier", 1L, 1L, "CASHIER", "Cashier@123");
        }
        if (organizationRepository.existsById(2L)) {
            createIfMissing("royal_admin", "Royal Gems Admin", 2L, 2L, "ADMIN", "Admin@123");
        }
    }

    private void createIfMissing(String username, String fullName, Long orgId, Long branchId, String role, String rawPassword) {
        if (userRepository.findByUsernameAndActiveTrue(username).isEmpty()) {
            User u = new User();
            u.setOrganizationId(orgId);
            u.setBranchId(branchId);
            u.setUsername(username);
            u.setFullName(fullName);
            u.setRole(role);
            u.setPasswordHash(passwordEncoder.encode(rawPassword));
            u.setActive(true);
            userRepository.save(u);
        }
    }
}
