package com.campus.lostfound.config;

import com.campus.lostfound.dto.ApiResponse;
import com.campus.lostfound.model.AccountApprovalStatus;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import com.campus.lostfound.repository.UserRepository;
import com.campus.lostfound.security.CustomUserDetails;
import com.campus.lostfound.security.RateLimitFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final RateLimitFilter rateLimitFilter;

    public SecurityConfig(
            ObjectMapper objectMapper,
            UserRepository userRepository,
            RateLimitFilter rateLimitFilter) {
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.rateLimitFilter = rateLimitFilter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        RequestMatcher apiRequestMatcher = request -> {
            String uri = request.getRequestURI();
            return uri != null && uri.startsWith("/api/");
        };

        http
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/",
                                "/login",
                                "/register",
                                "/verify-email",
                                "/resend-otp",
                                "/browse",
                                "/items/*",
                                "/css/**",
                                "/js/**",
                                "/images/**",
                                "/error",
                                "/actuator/health"
                        ).permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/register",
                                "/api/auth/verify-email-otp",
                                "/api/auth/resend-otp"
                        ).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/items", "/api/items/*").permitAll()
                        .requestMatchers("/uploads/files/items/**").permitAll()
                        .requestMatchers("/uploads/files/evidence/**").authenticated()
                        .requestMatchers("/admin/users/**", "/api/admin/users/**",
                                "/admin/directory/**", "/api/admin/directory/**").hasRole("ADMIN")
                        .requestMatchers("/admin/**", "/api/admin/**").hasAnyRole("ADMIN", "CAMPUS_SECURITY")
                        .requestMatchers("/verify/**", "/api/items/*/qr/**").hasAnyRole("ADMIN", "CAMPUS_SECURITY")
                        .anyRequest().authenticated()
                )
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("email")
                        .passwordParameter("password")
                        .successHandler(authenticationSuccessHandler())
                        .failureHandler(authenticationFailureHandler())
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout=true")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID")
                        .permitAll()
                )
                .sessionManagement(session -> session
                        .maximumSessions(3)
                )
                .exceptionHandling(ex -> ex
                        .defaultAuthenticationEntryPointFor(
                                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), apiRequestMatcher)
                        .accessDeniedHandler(apiAwareAccessDeniedHandler())
                );

        return http.build();
    }

    @Bean
    public AccessDeniedHandler apiAwareAccessDeniedHandler() {
        return (request, response, accessDeniedException) -> {
            String uri = request.getRequestURI();
            String accept = request.getHeader("Accept");
            if ((uri != null && uri.startsWith("/api/")) || (accept != null && accept.contains("application/json"))) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                objectMapper.writeValue(response.getWriter(),
                        ApiResponse.error("Access denied: insufficient permissions."));
            } else {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                request.getRequestDispatcher("/access-denied").forward(request, response);
            }
        };
    }

    @Bean
    public AuthenticationSuccessHandler authenticationSuccessHandler() {
        return (request, response, authentication) -> {
            String next = request.getParameter("next");
            if (next != null && next.startsWith("/") && !next.startsWith("//") && !next.contains("://")) {
                response.sendRedirect(next);
                return;
            }
            Object principal = authentication.getPrincipal();
            if (principal instanceof CustomUserDetails userDetails
                    && (userDetails.getRole() == Role.ADMIN || userDetails.getRole() == Role.CAMPUS_SECURITY)) {
                response.sendRedirect("/admin/dashboard");
                return;
            }
            response.sendRedirect("/dashboard");
        };
    }

    @Bean
    public AuthenticationFailureHandler authenticationFailureHandler() {
        return (request, response, exception) -> {
            if (exception instanceof DisabledException) {
                String email = request.getParameter("email");
                if (email != null && !email.isBlank()) {
                    User user = userRepository.findByEmail(email.trim().toLowerCase()).orElse(null);
                    if (user != null) {
                        if (!user.isEmailVerified() || user.getApprovalStatus() == AccountApprovalStatus.PENDING_EMAIL_OTP) {
                            response.sendRedirect("/login?unverified=true");
                            return;
                        }
                        if (user.getApprovalStatus() == AccountApprovalStatus.PENDING_ADMIN_APPROVAL) {
                            response.sendRedirect("/login?pending_approval=true");
                            return;
                        }
                        if (user.getApprovalStatus() == AccountApprovalStatus.REJECTED) {
                            response.sendRedirect("/login?rejected=true");
                            return;
                        }
                    }
                }
                response.sendRedirect("/login?disabled=true");
            } else {
                response.sendRedirect("/login?error=true");
            }
        };
    }
}
