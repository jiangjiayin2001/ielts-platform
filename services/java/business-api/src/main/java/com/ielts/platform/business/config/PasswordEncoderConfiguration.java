package com.ielts.platform.business.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Password hashing bean, independent of the web layer.
 *
 * <p>Deliberately NOT inside {@code SecurityConfig}: that class is
 * {@code @ConditionalOnWebApplication(SERVLET)} and is therefore absent in the {@code migrate}
 * profile (web application type {@code none}). The migration container still instantiates the
 * service layer, so keeping the bean here prevents {@code db-migrate} from failing after a
 * successful migration with "no PasswordEncoder bean".
 */
@Configuration
public class PasswordEncoderConfiguration {

    /** BCrypt cost 12 (D17 / ADR 0003); the cost is part of the stored hash, not a runtime knob. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
