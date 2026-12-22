package com.pharmacopee.ladafura.configs.security;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pharmacopee.ladafura.enums.StatutMembre;
import com.pharmacopee.ladafura.repository.MembrePharmacopeeRepository;
import com.pharmacopee.ladafura.services.interfaces.ISessionUtilisateurService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Authentifie les requêtes portant un jeton de session (connexion téléphone + code secret).
 * Les jetons Firebase, sans le préfixe de session, sont laissés au {@link FirebaseAuthenticationFilter}
 * pendant la transition. Le rôle vient toujours de la base, jamais de la requête.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class SessionAuthenticationFilter extends OncePerRequestFilter {

    static final String PREFIXE_BEARER_SESSION = "Bearer " + ISessionUtilisateurService.PREFIXE_JETON;
    private static final String PREFIXE_BEARER = "Bearer ";
    private static final String PREFIXE_ESPACE_PHARMACOPEE = "/api/v1/pharmacopee/";
    /** Seul espace ouvert tant que le code provisoire n'a pas été remplacé (changement de code, déconnexion, profil). */
    private static final String PREFIXE_ESPACE_AUTH = "/api/v1/auth/";
    private static final String ROLE_PHARMACOPEE = "ROLE_PHARMACOPEE";
    private static final List<StatutMembre> STATUTS_ADHESION_EN_COURS = List.of(StatutMembre.ACTIF, StatutMembre.INVITE);

    private final ObjectProvider<ISessionUtilisateurService> sessionServiceProvider;
    private final ObjectProvider<MembrePharmacopeeRepository> membreRepositoryProvider;
    private final ObjectMapper objectMapper = new ObjectMapper();

    static boolean porteUnJetonDeSession(HttpServletRequest request) {
        String enTete = request.getHeader("Authorization");
        return enTete != null && enTete.startsWith(PREFIXE_BEARER_SESSION);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !porteUnJetonDeSession(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String jeton = request.getHeader("Authorization").substring(PREFIXE_BEARER.length()).trim();

        Optional<UtilisateurConnecte> compte = authentifier(jeton);
        if (compte.isEmpty()) {
            SecurityContextHolder.clearContext();
            refuser(request, response, HttpStatus.UNAUTHORIZED, "Votre session a expiré. Reconnectez-vous.");
            return;
        }
        UtilisateurConnecte connecte = compte.get();
        if (connecte.codeProvisoire() && !request.getRequestURI().startsWith(PREFIXE_ESPACE_AUTH)) {
            refuser(request, response, HttpStatus.FORBIDDEN, "Choisissez d'abord votre propre code secret.");
            return;
        }

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(connecte, jeton, autorites(connecte, request));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);

        filterChain.doFilter(request, response);
    }

    private Optional<UtilisateurConnecte> authentifier(String jeton) {
        ISessionUtilisateurService sessionService = sessionServiceProvider.getIfAvailable();
        if (sessionService == null) {
            return Optional.empty();
        }
        try {
            return sessionService.authentifier(jeton);
        } catch (RuntimeException e) {
            log.error("Vérification de session impossible : {}", e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Rôle plateforme du compte, plus l'accès à l'espace pharmacopée pour un compte qui y a une adhésion
     * (un citoyen invité doit pouvoir accepter puis travailler). Le détail des droits reste vérifié par les services.
     */
    private List<GrantedAuthority> autorites(UtilisateurConnecte connecte, HttpServletRequest request) {
        List<GrantedAuthority> autorites = new ArrayList<>();
        autorites.add(new SimpleGrantedAuthority("ROLE_" + connecte.role().name()));

        boolean dejaAutorise = ROLE_PHARMACOPEE.equals(autorites.get(0).getAuthority());
        if (!dejaAutorise && request.getRequestURI().startsWith(PREFIXE_ESPACE_PHARMACOPEE) && aUneAdhesionEnCours(connecte)) {
            autorites.add(new SimpleGrantedAuthority(ROLE_PHARMACOPEE));
        }
        return autorites;
    }

    private boolean aUneAdhesionEnCours(UtilisateurConnecte connecte) {
        MembrePharmacopeeRepository repository = membreRepositoryProvider.getIfAvailable();
        if (repository == null) {
            return false;
        }
        try {
            return repository.existsByUtilisateurIdAndStatutIn(connecte.utilisateurId(), STATUTS_ADHESION_EN_COURS);
        } catch (RuntimeException e) {
            log.warn("Impossible de vérifier les adhésions du compte {} : {}", connecte.utilisateurId(), e.getMessage());
            return false;
        }
    }

    private void refuser(HttpServletRequest request, HttpServletResponse response, HttpStatus statut, String message)
            throws IOException {
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.setStatus(statut.value());

        Map<String, Object> erreur = new LinkedHashMap<>();
        erreur.put("timestamp", LocalDateTime.now().toString());
        erreur.put("status", statut.value());
        erreur.put("error", statut.getReasonPhrase());
        erreur.put("message", message);
        erreur.put("path", request.getRequestURI());
        objectMapper.writeValue(response.getOutputStream(), erreur);
    }
}
