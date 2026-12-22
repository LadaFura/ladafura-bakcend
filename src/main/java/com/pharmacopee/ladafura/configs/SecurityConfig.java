package com.pharmacopee.ladafura.configs;

import java.util.Arrays;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.pharmacopee.ladafura.configs.security.CustomAccessDeniedHandler;
import com.pharmacopee.ladafura.configs.security.CustomAuthenticationEntryPoint;
import com.pharmacopee.ladafura.configs.security.FirebaseAuthenticationFilter;
import com.pharmacopee.ladafura.configs.security.SessionAuthenticationFilter;
//import com.pharmacopee.ladafura.configs.security.RateLimitFilter;

import lombok.RequiredArgsConstructor;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final FirebaseAuthenticationFilter firebaseAuthenticationFilter;
    private final SessionAuthenticationFilter sessionAuthenticationFilter;
    //private final RateLimitFilter rateLimitFilter;
    private final CustomAuthenticationEntryPoint customAuthenticationEntryPoint;
    private final CustomAccessDeniedHandler customAccessDeniedHandler;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Désactivation du CSRF (API REST stateless avec jetons)
                .csrf(AbstractHttpConfigurer::disable)

                // Configuration CORS
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                // Gestion des sessions sans état (Stateless)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // Gestion personnalisée des erreurs 401 et 403
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(customAuthenticationEntryPoint)
                        .accessDeniedHandler(customAccessDeniedHandler)
                )

                // Règles d'autorisation des requêtes HTTP
                .authorizeHttpRequests(auth -> auth
                        // 1. Documentation Swagger / OpenAPI (Accès public)
                        .requestMatchers(
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html"
                        ).permitAll()

                        // 1 bis. Sonde de santé en lecture seule : contrôle de santé Render et anti-veille.
                        // N'expose que le statut global (management.endpoint.health.show-details=never).
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()

                        // 2. Endpoints publics généraux, consultation et fichiers statiques (images)
                        .requestMatchers(
                                "/api/v1/public/**",
                                "/api/v1/auth/**",
                                "/uploads/**"
                        ).permitAll()

                        // 3. Autoriser les requêtes préliminaires CORS OPTIONS
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        // 4. Endpoints d'administration (Rôle ADMINISTRATEUR requis)
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMINISTRATEUR")

                        // 5. Endpoints des agents de collecte
                        .requestMatchers("/api/v1/agent/**").hasRole("AGENT_COLLECTE")
                        .requestMatchers("/api/v1/agent/**").hasRole("AGENT_COLLECTE")


                        // 6. Endpoints des pharmacopées
                        .requestMatchers(HttpMethod.POST, "/api/v1/pharmacopee/auth/register").permitAll()
                        .requestMatchers("/api/v1/pharmacopee/**").hasRole("PHARMACOPEE")

                        // 7. Endpoints de la population
                        .requestMatchers(
                                "/api/v1/population/auth/register",
                                "/api/v1/population/auth/sync",
                                "/api/v1/population/recherche/**",
                                "/api/v1/population/plantes/**",
                                "/api/v1/population/produits/**",
                                "/api/v1/population/pharmacopees/**",
                                "/api/v1/population/carte/**",
                                "/api/v1/population/retrait/**",
                                "/api/v1/population/paiements/methodes",
                                "/api/v1/population/avis/pharmacopee/**"
                        ).permitAll()
                        .requestMatchers("/api/v1/population/**").hasAnyRole("POPULATION", "USER")

                        // 8. Tout autre endpoint nécessite d'être authentifié
                        .anyRequest().authenticated()
                )

                // Sessions téléphone + code d'abord, puis jetons Firebase (acceptés pendant la transition).
                // Chaque filtre ne traite que son type de jeton.
                .addFilterBefore(sessionAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(firebaseAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
                // Rate limiting désactivé par défaut via rate-limit.enabled=false.
                // Le filtre n'est pas branché ici pour éviter tout blocage de requêtes API.

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        // Origines autorisées (Flutter Web, Angular en dev, production)
        configuration.setAllowedOriginPatterns(List.of("*"));

        // Méthodes HTTP autorisées
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));

        // En-têtes autorisés (notamment Authorization et X-Pharmacopee-Id)
        configuration.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type", "X-Requested-With", "Accept", "Origin", "X-Pharmacopee-Id"));
        configuration.setExposedHeaders(Arrays.asList(
                "Authorization",
                "X-Pharmacopee-Id",
                "X-RateLimit-Limit",
                "X-RateLimit-Remaining",
                "X-RateLimit-Reset",
                "Retry-After"
        ));

        // Autoriser l'envoi d'identifiants
        configuration.setAllowCredentials(true);

        // Durée de mise en cache du pre-flight CORS (1 heure)
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
