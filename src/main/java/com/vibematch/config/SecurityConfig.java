package com.vibematch.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Web security configuration for the VibeMatch backend.
 * <p>
 * The platform does not yet have an authentication system, so this configuration
 * opens the campaign-builder API to the React frontend rather than letting Spring
 * Security's defaults lock every request behind HTTP Basic auth.
 * </p>
 * <p>
 * <strong>Development-stage configuration.</strong> {@code /api/v1/**} is currently
 * open and CSRF is disabled (the API is stateless and token-less). This must be
 * revisited and hardened once real authentication is introduced.
 * </p>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * Defines the security filter chain.
     * <ul>
     *   <li>CORS is enabled using {@link #corsConfigurationSource()}.</li>
     *   <li>CSRF is disabled — the API is stateless and consumed by a SPA via fetch/XHR.</li>
     *   <li>The campaign-builder API and basic actuator endpoints are public; everything
     *       else still requires authentication.</li>
     * </ul>
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        // the error dispatch must be reachable, otherwise 404/500 responses
                        // from permitted endpoints are masked as 403 by the security filter
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated()
                );
        return http.build();
    }

        /**
     * CORS policy: local dev servers, the hosted Vercel frontend, and the
     * Capacitor mobile app's WebView origins.
     * <p>
     * This bean is the single source of truth for CORS. Controllers must not
     * declare their own {@code @CrossOrigin} annotations, or the two lists drift.
     * </p>
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(
                "http://localhost:5173",              // vite dev server
                "http://localhost:3000",
                "http://localhost:4173",              // vite preview
                "https://vibematch-rosy.vercel.app",  // hosted frontend
                "https://getvibematch.web.app",       // hosted frontend (firebase)
                "https://getvibematch.firebaseapp.com", // same firebase site, its other address
                "https://localhost",                  // capacitor android webview
                "capacitor://localhost"               // capacitor ios webview
        ));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
