package com.vandank.wallet.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.vandank.wallet.user.Role;
import com.vandank.wallet.user.User;
import com.vandank.wallet.user.UserRepository;

/**
 * Creates the first ADMIN user at startup from app.admin.email / app.admin.password
 * (environment variables APP_ADMIN_EMAIL / APP_ADMIN_PASSWORD), if both are set and the user
 * does not exist yet. This keeps admin credentials out of SQL migrations and out of git.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public AdminBootstrap(UserRepository userRepository, PasswordEncoder passwordEncoder,
                          @Value("${app.admin.email:}") String email,
                          @Value("${app.admin.password:}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email.trim().toLowerCase();
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            log.info("No app.admin.email/password configured: skipping admin bootstrap");
            return;
        }
        if (userRepository.existsByEmail(email)) {
            return;
        }
        userRepository.save(new User(email, passwordEncoder.encode(password), "Administrator", Role.ADMIN));
        log.info("Created ADMIN user {}", email);
    }
}
