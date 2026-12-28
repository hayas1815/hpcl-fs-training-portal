package com.hpcl.fs.training.config;

import com.hpcl.fs.training.domain.AppUser;
import com.hpcl.fs.training.domain.TrainingType;
import com.hpcl.fs.training.repository.AppUserRepository;
import com.hpcl.fs.training.repository.EmployeeRepository;
import com.hpcl.fs.training.repository.TrainingTypeRepository;
import com.hpcl.fs.training.service.TrainingCatalog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Runs once at start-up and makes the application usable without any manual SQL:
 *  - creates the designated F&S officer login (only if it does not exist yet),
 *  - inserts / aligns the 18 standard training programmes and their validity (frequency),
 *  - seeds synthetic demo data when app.seed-demo=true (demo profile) and the database is empty.
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final AppUserRepository userRepository;
    private final TrainingTypeRepository trainingTypeRepository;
    private final EmployeeRepository employeeRepository;
    private final DemoDataSeeder demoDataSeeder;
    private final PasswordEncoder passwordEncoder;

    private final String officerUsername;
    private final String officerPassword;
    private final String officerFullName;
    private final String officerEmail;
    private final boolean seedDemo;

    public DataInitializer(AppUserRepository userRepository,
                           TrainingTypeRepository trainingTypeRepository,
                           EmployeeRepository employeeRepository,
                           DemoDataSeeder demoDataSeeder,
                           PasswordEncoder passwordEncoder,
                           @Value("${app.officer.username:fs.officer}") String officerUsername,
                           @Value("${app.officer.password:Fs@12345}") String officerPassword,
                           @Value("${app.officer.full-name:F&S Nodal Officer}") String officerFullName,
                           @Value("${app.officer.email:fs.officer@hpcl.in}") String officerEmail,
                           @Value("${app.seed-demo:false}") boolean seedDemo) {
        this.userRepository = userRepository;
        this.trainingTypeRepository = trainingTypeRepository;
        this.employeeRepository = employeeRepository;
        this.demoDataSeeder = demoDataSeeder;
        this.passwordEncoder = passwordEncoder;
        this.officerUsername = officerUsername;
        this.officerPassword = officerPassword;
        this.officerFullName = officerFullName;
        this.officerEmail = officerEmail;
        this.seedDemo = seedDemo;
    }

    @Override
    @Transactional
    public void run(String... args) {
        seedOfficer();
        seedTrainingTypes();
        if (seedDemo) {
            if (employeeRepository.count() == 0) {
                log.info("Demo profile: database is empty - seeding synthetic demo data (this happens only once)...");
                demoDataSeeder.seed();
                log.info("Demo data ready. Officer login: {} / {}   Live participant link: /participant/wpr-live-demo",
                        officerUsername, officerPassword);
            } else {
                log.info("Demo profile: existing data found ({} employees) - skipping demo seed.", employeeRepository.count());
            }
        }
    }

    private void seedOfficer() {
        Optional<AppUser> existing = userRepository.findByUsernameIgnoreCase(officerUsername);
        if (existing.isPresent()) {
            AppUser user = existing.get();
            // Backfill the recovery email for accounts created before the forgot-password feature.
            if (officerEmail != null && !officerEmail.isBlank()
                    && (user.getEmail() == null || user.getEmail().isBlank())) {
                user.setEmail(officerEmail.trim());
                userRepository.save(user);
            }
            return;
        }
        AppUser user = new AppUser();
        user.setUsername(officerUsername);
        user.setPasswordHash(passwordEncoder.encode(officerPassword));
        user.setFullName(officerFullName);
        user.setEmail(officerEmail == null ? null : officerEmail.trim());
        user.setRole("OFFICER");
        user.setActive(true);
        user.setCreatedAt(LocalDateTime.now());
        userRepository.save(user);
        log.info("Created F&S officer account '{}'.", officerUsername);
    }

    private void seedTrainingTypes() {
        int order = 0;
        for (TrainingCatalog.StandardType std : TrainingCatalog.STANDARD_TYPES) {
            order++;
            Optional<TrainingType> existing = trainingTypeRepository.findByNameIgnoreCase(std.name());
            TrainingType type = existing.orElseGet(TrainingType::new);
            boolean changed = existing.isEmpty();
            if (existing.isEmpty()) {
                type.setName(std.name());
                type.setCustom(false);
                type.setActive(true);
                type.setCreatedAt(LocalDateTime.now());
            }
            // Frequency and pending-list configuration are kept in line with the specification.
            if (type.getFrequencyMonths() == null ? std.frequencyMonths() != null
                    : !type.getFrequencyMonths().equals(std.frequencyMonths())) {
                type.setFrequencyMonths(std.frequencyMonths());
                changed = true;
            }
            if (type.isRecurringReport() != std.recurringReport()) {
                type.setRecurringReport(std.recurringReport());
                changed = true;
            }
            if (type.getSortOrder() != order) {
                type.setSortOrder(order);
                changed = true;
            }
            String depts = std.applicableDepartments();
            if (type.getApplicableDepartments() == null ? depts != null : !type.getApplicableDepartments().equals(depts)) {
                type.setApplicableDepartments(depts);
                changed = true;
            }
            if (changed) {
                trainingTypeRepository.save(type);
            }
        }
    }
}
