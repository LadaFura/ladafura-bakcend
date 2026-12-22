package com.pharmacopee.ladafura.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.pharmacopee.ladafura.configs.security.FirebaseAuthenticationFilter;
import com.pharmacopee.ladafura.configs.security.SessionAuthenticationFilter;
import com.pharmacopee.ladafura.configs.security.UtilisateurConnecte;
import com.pharmacopee.ladafura.enums.Role;
import com.pharmacopee.ladafura.repository.MembrePharmacopeeRepository;
import com.pharmacopee.ladafura.repository.UtilisateurRepository;
import com.pharmacopee.ladafura.services.interfaces.IFirebaseAuthService;
import com.pharmacopee.ladafura.services.interfaces.ISessionUtilisateurService;

@ExtendWith(MockitoExtension.class)
class SessionAuthenticationFilterTest {

    private static final String JETON = "lds_jeton-de-test";
    private static final String URI_PHARMACOPEE = "/api/v1/pharmacopee/ventes";

    @Mock private ObjectProvider<ISessionUtilisateurService> sessionServiceProvider;
    @Mock private ObjectProvider<MembrePharmacopeeRepository> membreRepositoryProvider;
    @Mock private ISessionUtilisateurService sessionService;
    @Mock private MembrePharmacopeeRepository membreRepository;

    private SessionAuthenticationFilter filtre;
    private MockHttpServletResponse reponse;
    private MockFilterChain chaine;

    @BeforeEach
    void preparer() {
        // Construction explicite : Mockito ne distingue pas les deux ObjectProvider par leur type générique.
        filtre = new SessionAuthenticationFilter(sessionServiceProvider, membreRepositoryProvider);
        lenient().when(sessionServiceProvider.getIfAvailable()).thenReturn(sessionService);
        lenient().when(membreRepositoryProvider.getIfAvailable()).thenReturn(membreRepository);
    }

    @AfterEach
    void nettoyer() {
        SecurityContextHolder.clearContext();
    }

    private void session(Role role, boolean codeProvisoire) {
        when(sessionService.authentifier(JETON)).thenReturn(Optional.of(new UtilisateurConnecte(15L, role, codeProvisoire)));
    }

    private void filtrer(String uri, String jeton) throws Exception {
        MockHttpServletRequest requete = new MockHttpServletRequest("GET", uri);
        requete.addHeader("Authorization", "Bearer " + jeton);
        reponse = new MockHttpServletResponse();
        chaine = new MockFilterChain();
        filtre.doFilter(requete, reponse, chaine);
    }

    private boolean requeteTransmise() {
        return chaine.getRequest() != null;
    }

    private static List<String> autorites() {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).toList();
    }

    @Test
    @DisplayName("session valide : le compte est authentifié avec le rôle lu en base")
    void sessionValide() throws Exception {
        session(Role.PHARMACOPEE, false);

        filtrer(URI_PHARMACOPEE, JETON);

        Authentication authentification = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentification.getPrincipal()).isEqualTo(new UtilisateurConnecte(15L, Role.PHARMACOPEE, false));
        assertThat(autorites()).containsExactly("ROLE_PHARMACOPEE");
        assertThat(requeteTransmise()).isTrue();
        verify(membreRepository, never()).existsByUtilisateurIdAndStatutIn(anyLong(), any());
    }

    @Test
    @DisplayName("session expirée ou inconnue : 401, la requête n'atteint pas l'application")
    void sessionInvalide() throws Exception {
        when(sessionService.authentifier(JETON)).thenReturn(Optional.empty());

        filtrer(URI_PHARMACOPEE, JETON);

        assertThat(reponse.getStatus()).isEqualTo(401);
        assertThat(reponse.getContentAsString()).contains("\"message\"").doesNotContain(JETON);
        assertThat(requeteTransmise()).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("code provisoire : 403 partout, sauf dans l'espace d'authentification pour le changer")
    void codeProvisoire() throws Exception {
        session(Role.PHARMACOPEE, true);

        filtrer(URI_PHARMACOPEE, JETON);
        assertThat(reponse.getStatus()).isEqualTo(403);
        assertThat(requeteTransmise()).isFalse();

        filtrer("/api/v1/auth/code", JETON);
        assertThat(reponse.getStatus()).isEqualTo(200);
        assertThat(requeteTransmise()).isTrue();
    }

    @Test
    @DisplayName("un citoyen ayant une adhésion en cours reçoit l'accès à l'espace pharmacopée et garde son rôle")
    void citoyenAvecAdhesion() throws Exception {
        session(Role.POPULATION, false);
        when(membreRepository.existsByUtilisateurIdAndStatutIn(anyLong(), any())).thenReturn(true);

        filtrer(URI_PHARMACOPEE, JETON);

        assertThat(autorites()).containsExactlyInAnyOrder("ROLE_POPULATION", "ROLE_PHARMACOPEE");
    }

    @Test
    @DisplayName("un citoyen sans adhésion, ou hors de l'espace pharmacopée, ne reçoit que son rôle")
    void citoyenSansAdhesion() throws Exception {
        session(Role.POPULATION, false);

        filtrer(URI_PHARMACOPEE, JETON);
        assertThat(autorites()).containsExactly("ROLE_POPULATION");

        filtrer("/api/v1/population/commandes", JETON);
        assertThat(autorites()).containsExactly("ROLE_POPULATION");
    }

    @Test
    @DisplayName("une erreur de lecture de la session n'accorde aucun accès")
    void erreurDeLecture() throws Exception {
        when(sessionService.authentifier(JETON)).thenThrow(new IllegalStateException("base indisponible"));

        filtrer(URI_PHARMACOPEE, JETON);

        assertThat(reponse.getStatus()).isEqualTo(401);
        assertThat(requeteTransmise()).isFalse();
    }

    @Test
    @DisplayName("un jeton Firebase n'est pas traité par le filtre de session")
    void jetonFirebaseIgnore() throws Exception {
        filtrer(URI_PHARMACOPEE, "a.b.c");

        assertThat(requeteTransmise()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(sessionService);
    }

    @Test
    @DisplayName("un jeton de session n'est jamais envoyé à Firebase")
    void jetonDeSessionIgnoreParFirebase(@Mock IFirebaseAuthService firebaseAuthService,
                                         @Mock ObjectProvider<UtilisateurRepository> utilisateurRepositoryProvider) throws Exception {
        FirebaseAuthenticationFilter filtreFirebase =
                new FirebaseAuthenticationFilter(firebaseAuthService, utilisateurRepositoryProvider, membreRepositoryProvider);
        MockHttpServletRequest requete = new MockHttpServletRequest("GET", URI_PHARMACOPEE);
        requete.addHeader("Authorization", "Bearer " + JETON);
        MockHttpServletResponse reponseFirebase = new MockHttpServletResponse();
        MockFilterChain chaineFirebase = new MockFilterChain();

        filtreFirebase.doFilter(requete, reponseFirebase, chaineFirebase);

        assertThat(reponseFirebase.getStatus()).isEqualTo(200);
        assertThat(chaineFirebase.getRequest()).isNotNull();
        verify(firebaseAuthService, never()).verifyIdToken(anyString());
    }
}
