package com.distributedsnippetservice.config;

import com.distributedsnippetservice.account.AuthService;
import com.distributedsnippetservice.security.RedisRateLimitFilter;
import com.distributedsnippetservice.security.SessionAuthenticationFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.time.Duration;

@Configuration
@EnableWebSecurity
public class SecurityConfiguration {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthService authService,
            StringRedisTemplate redis,
            ObjectMapper objectMapper,
            @Value("${app.rate-limit.window}") Duration rateLimitWindow,
            @Value("${app.cors.allowed-origin}") String allowedOrigin) throws Exception {
        SessionAuthenticationFilter sessionFilter = new SessionAuthenticationFilter(authService);
        RedisRateLimitFilter rateLimitFilter = new RedisRateLimitFilter(redis, objectMapper, rateLimitWindow);

        http
                .csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .requestCache(cache -> cache.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/api/health", "/actuator/health", "/actuator/health/**", "/error").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/snippets/favorites").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/snippets/mine", "/api/snippets/*/versions").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/snippets", "/api/snippets/*", "/api/snippets/*/raw").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> {
                            response.setStatus(401);
                            response.setContentType("application/json");
                            response.setCharacterEncoding("UTF-8");
                            objectMapper.writeValue(response.getOutputStream(),
                                    new com.distributedsnippetservice.common.ApiError("Authentication is required."));
                        })
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType("application/json");
                            response.setCharacterEncoding("UTF-8");
                            objectMapper.writeValue(response.getOutputStream(),
                                    new com.distributedsnippetservice.common.ApiError("You are not allowed to perform this action."));
                        }))
                .addFilterBefore(rateLimitFilter, org.springframework.security.web.context.SecurityContextHolderFilter.class)
                .addFilterBefore(sessionFilter, UsernamePasswordAuthenticationFilter.class);

        http.cors(cors -> cors.configurationSource(request -> {
            var configuration = new org.springframework.web.cors.CorsConfiguration();
            configuration.setAllowedOrigins(java.util.List.of(allowedOrigin));
            configuration.setAllowedMethods(java.util.List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
            configuration.setAllowedHeaders(java.util.List.of("Authorization", "Content-Type", "X-Snippet-Password"));
            configuration.setExposedHeaders(java.util.List.of("Retry-After"));
            configuration.setAllowCredentials(false);
            return configuration;
        }));
        return http.build();
    }
}
