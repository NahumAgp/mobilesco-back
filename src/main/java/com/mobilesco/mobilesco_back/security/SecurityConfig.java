package com.mobilesco.mobilesco_back.security;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

import jakarta.servlet.DispatcherType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Value("${app.openapi.public-access:false}")
    private boolean openApiPublicAccess;

    @Bean
public CorsConfigurationSource corsConfigurationSource(
        @Value("${security.cors.allowed-origins}") String allowedOrigins) {
    CorsConfiguration config = new CorsConfiguration();

    config.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
        .map(String::trim)
        .filter(origin -> !origin.isEmpty())
        .toList());

    config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-CSRF-TOKEN"));
    config.setAllowCredentials(true);
    config.setMaxAge(3600L);

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);

    return source;
}

    @Bean
public SecurityFilterChain filterChain(
        HttpSecurity http,
        JwtAuthFilter jwtAuthFilter,
        PermissionEnforcementFilter permissionEnforcementFilter) throws Exception {

    http
        .cors(cors -> {})
        // Access uses a bearer token. Refresh/logout perform a double-submit
        // CSRF check in AuthController because their credential is a cookie.
        .csrf(csrf -> csrf.disable())
        .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(auth -> {
            // La peticion original ya se autorizo; los despachos ASYNC (cierre de
            // SseEmitter en /eventos) y ERROR no traen el JWT procesado.
            auth.dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll();
            auth.requestMatchers(
                    "/api/v1/auth/login",
                    "/api/v1/auth/google",
                    "/api/v1/auth/password-recovery",
                    "/api/v1/auth/password-recovery/google",
                    "/api/v1/auth/password-reset",
                    "/api/v1/auth/refresh",
                    "/api/v1/auth/logout",
                    "/api/v1/auth/invitation",
                    "/api/v1/auth/register").permitAll();
            if (openApiPublicAccess) {
                auth.requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll();
            } else {
                auth.requestMatchers("/swagger-ui/**", "/v3/api-docs/**")
                        .hasAnyRole("ADMIN", "SUPER_ADMIN");
            }
            auth
                // Solo los recursos que forman parte del catalogo son publicos.
                .requestMatchers(HttpMethod.GET,
                        "/uploads/modelos/**",
                        "/uploads/colores/**",
                        "/uploads/productos/catalogo/**",
                        "/uploads/empresa/logos/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/configuracion/sistema/publica").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/public/**").permitAll()
                // Las demas cargas, incluidas fotos de empleados, requieren autenticacion.
                .requestMatchers("/uploads/**").authenticated()
                .anyRequest().authenticated();
        })
        // 👇 Aquí agregamos el filtro JWT
        .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

    http.addFilterAfter(permissionEnforcementFilter, JwtAuthFilter.class);

    return http.build();
}

    // Esto nos permite usar AuthenticationManager en nuestro controller/service
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
    
}
