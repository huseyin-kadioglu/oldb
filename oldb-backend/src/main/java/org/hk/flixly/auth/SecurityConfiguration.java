package org.hk.flixly.auth;

import jakarta.servlet.http.HttpServletResponse;
import org.hk.flixly.config.CorsProperties;
import org.hk.flixly.security.RateLimitFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfiguration {
    private final AuthenticationProvider authenticationProvider;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RateLimitFilter rateLimitFilter;
    private final CorsProperties corsProperties;

    public SecurityConfiguration(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            AuthenticationProvider authenticationProvider,
            RateLimitFilter rateLimitFilter,
            CorsProperties corsProperties
    ) {
        this.authenticationProvider = authenticationProvider;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.rateLimitFilter = rateLimitFilter;
        this.corsProperties = corsProperties;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeHttpRequests(auth -> auth
                        // Explicit anonymous whitelist
                        .requestMatchers(SecurityPaths.AUTH_PUBLIC).permitAll()
                        .requestMatchers(HttpMethod.GET, SecurityPaths.PUBLIC_GET).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        // Author rating is a write — never public
                        .requestMatchers(HttpMethod.POST, "/authors/*/rate").authenticated()

                        // Own-profile / mutation surfaces before public /profile/{username}
                        .requestMatchers(
                                "/profile/",
                                "/profile",
                                "/profile/me/**",
                                "/profile/edit",
                                "/profile/avatar",
                                "/profile/change-password",
                                "/profile/account",
                                "/profile/showcases/**",
                                "/profile/featured-badge"
                        ).authenticated()
                        .requestMatchers(HttpMethod.GET, SecurityPaths.PUBLIC_PROFILE_GET).permitAll()

                        // Staff surfaces
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .requestMatchers("/book-approvals/approve", "/book-approvals/reject/**").hasAnyRole("ADMIN", "MODERATOR")
                        .requestMatchers("/author-approvals/approve", "/author-approvals/reject/**").hasAnyRole("ADMIN", "MODERATOR")
                        .requestMatchers(HttpMethod.GET, "/book-approvals", "/book-approvals/**").hasAnyRole("ADMIN", "MODERATOR")
                        .requestMatchers(HttpMethod.GET, "/author-approvals", "/author-approvals/**").hasAnyRole("ADMIN", "MODERATOR")
                        .requestMatchers("/send-email", "/send-email/**").hasRole("ADMIN")

                        // Authenticated app surfaces
                        .requestMatchers(
                                "/genres/preferences/**",
                                "/profile/**",
                                "/userActivity/**",
                                "/comments/**",
                                "/activity/**",
                                "/notifications/**",
                                "/blocks/**",
                                "/reports/**",
                                "/book-approvals/**",
                                "/author-approvals/**",
                                "/gamification/**",
                                "/actuator/**"
                        ).authenticated()

                        // Deny by default
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                            // AnonymousAuthenticationFilter makes role checks look like "forbidden"
                            // instead of "unauthenticated"; map that to 401 for API clients.
                            // Use setStatus, not sendError: sendError triggers /error and can rewrite 403 to 401.
                            if (auth == null
                                    || !auth.isAuthenticated()
                                    || auth instanceof AnonymousAuthenticationToken) {
                                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            } else {
                                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            }
                        })
                )
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationProvider(authenticationProvider)
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> patterns = Arrays.stream(
                        (corsProperties.getAllowedOriginPatterns() == null
                                ? ""
                                : corsProperties.getAllowedOriginPatterns()).split(",")
                )
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        if (patterns.isEmpty()) {
            patterns = List.of("http://localhost:*");
        }
        configuration.setAllowedOriginPatterns(patterns);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
