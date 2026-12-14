package com.hadee.crowdfunding_platform.config;

import java.io.IOException;
import java.time.Instant;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.hadee.crowdfunding_platform.security.JwtAuthenticationFilter;

import jakarta.servlet.http.HttpServletResponse;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtAuthenticationFilter jwtFilter) throws Exception {
        http
                // CSRF protects cookie-based browser sessions. We use tokens in a header instead.
                .csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())

                // No server-side sessions: every request must carry its token
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth
                        // Signing up, logging in and verifying email need no token
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/register",
                                "/api/auth/login",
                                "/api/auth/verify-email",
                                "/api/auth/resend-code",
                                "/api/auth/forgot-password",
                                "/api/auth/reset-password").permitAll()
                        .requestMatchers("/error").permitAll()

                        // Swagger documentation page and the API description it reads
                        .requestMatchers(HttpMethod.GET,
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs",
                                "/v3/api-docs/**").permitAll()

                        // Website pages, styles, scripts and pictures
                        .requestMatchers(HttpMethod.GET,
                                "/", "/*.html", "/*.css", "/*.js", "/images/**").permitAll()

                        // Payment gateway calls this without a login token; the signature protects it
                        .requestMatchers(HttpMethod.POST, "/api/webhooks/razorpay").permitAll()

                        // "my" is listed FIRST so it stays private: Spring uses the first rule that matches.
                        .requestMatchers(HttpMethod.GET, "/api/campaigns/my").authenticated()

                        // Public viewing of campaigns and their supporters
                        .requestMatchers(HttpMethod.GET,
                                "/api/campaigns",
                                "/api/campaigns/*",
                                "/api/campaigns/*/donations").permitAll()

                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())

                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) ->
                                writeError(response, 401, "Authentication required"))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeError(response, 403, "You do not have permission to do this")))

                // Our guard runs before Spring's own login filter
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    private static void writeError(HttpServletResponse response, int status, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(
                "{\"timestamp\":\"" + Instant.now() + "\","
                        + "\"status\":" + status + ","
                        + "\"error\":\"" + message + "\"}");
    }
}