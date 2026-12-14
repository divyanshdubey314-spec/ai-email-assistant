package com.example.aiemailassistant.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Phase 1 baseline HTTP security configuration.
 *
 * <p>Permits the landing page and static assets while locking down all other endpoints.
 * Google OAuth2 login and refresh-token persistence will be wired here in Phase 2.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/health", "/css/**").permitAll()
                        .anyRequest().authenticated()
                );

        return http.build();
    }
}
