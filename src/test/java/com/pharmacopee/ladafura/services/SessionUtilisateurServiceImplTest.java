package com.pharmacopee.ladafura.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.pharmacopee.ladafura.Models.SessionUtilisateur;
import com.pharmacopee.ladafura.Models.Utilisateur;
import com.pharmacopee.ladafura.configs.security.UtilisateurConnecte;
import com.pharmacopee.ladafura.enums.Role;
import com.pharmacopee.ladafura.enums.StatutUtilisateur;
import com.pharmacopee.ladafura.repository.SessionUtilisateurRepository;
import com.pharmacopee.ladafura.services.impl.SessionUtilisateurServiceImpl;
import com.pharmacopee.ladafura.services.interfaces.ISessionUtilisateurService;
import com.pharmacopee.ladafura.services.interfaces.ISessionUtilisateurService.SessionOuverte;

@ExtendWith(MockitoExtension.class)
class SessionUtilisateurServiceImplTest {

    private static final long DUREE_JOURS = 30;

    @Mock private SessionUtilisateurRepository sessionRepository;

    private SessionUtilisateurServiceImpl service;
    private Utilisateur vendeuse;

    @BeforeEach
    void preparer() {
        service = new SessionUtilisateurServiceImpl(sessionRepository, DUREE_JOURS);
        vendeuse = new Utilisateur();
        vendeuse.setId(15L);
        vendeuse.setRole(Role.PHARMACOPEE);
    }

    private SessionUtilisateur sessionEnBase(LocalDateTime expiration, LocalDateTime dernierUsage) {
        SessionUtilisateur session = SessionUtilisateur.builder().id(1L).utilisateur(vendeuse).jetonHash("empreinte")
                .dateCreation(dernierUsage).dateExpiration(expiration).dateDernierUsage(dernierUsage).build();
        when(sessionRepository.findAvecUtilisateurByJetonHash(anyString())).thenReturn(Optional.of(session));
        return session;
    }

    @Test
    @DisplayName("ouverture - le jeton remis n'est jamais enregistré, seule son empreinte l'est")
    void ouvertureSansJetonEnClair() {
        SessionOuverte ouverte = service.ouvrir(vendeuse);

        ArgumentCaptor<SessionUtilisateur> enregistree = ArgumentCaptor.forClass(SessionUtilisateur.class);
        verify(sessionRepository).save(enregistree.capture());
        assertThat(ouverte.jeton()).startsWith(ISessionUtilisateurService.PREFIXE_JETON).hasSizeGreaterThan(40);
        assertThat(enregistree.getValue().getJetonHash()).hasSize(64).doesNotContain(ouverte.jeton());
        assertThat(ouverte.dateExpiration()).isAfter(LocalDateTime.now().plusDays(DUREE_JOURS - 1));
    }

    @Test
    @DisplayName("ouverture - deux sessions ont des jetons différents")
    void jetonsUniques() {
        assertThat(service.ouvrir(vendeuse).jeton()).isNotEqualTo(service.ouvrir(vendeuse).jeton());
    }

    @Test
    @DisplayName("authentification - une session valide rend le compte, son rôle et l'état du code")
    void sessionValide() {
        vendeuse.setCodeProvisoire(true);
        sessionEnBase(LocalDateTime.now().plusDays(10), LocalDateTime.now());

        assertThat(service.authentifier("lds_abc")).contains(new UtilisateurConnecte(15L, Role.PHARMACOPEE, true));
    }

    @Test
    @DisplayName("authentification - une session expirée est refusée et supprimée")
    void sessionExpiree() {
        SessionUtilisateur session = sessionEnBase(LocalDateTime.now().minusMinutes(1), LocalDateTime.now().minusDays(31));

        assertThat(service.authentifier("lds_abc")).isEmpty();
        verify(sessionRepository).delete(session);
    }

    @Test
    @DisplayName("authentification - un compte désactivé perd l'accès sans attendre l'expiration")
    void compteDesactive() {
        vendeuse.setStatut(StatutUtilisateur.SUSPENDU);
        sessionEnBase(LocalDateTime.now().plusDays(10), LocalDateTime.now());

        assertThat(service.authentifier("lds_abc")).isEmpty();
    }

    @Test
    @DisplayName("authentification - un jeton inconnu ou sans préfixe de session est refusé")
    void jetonInconnu() {
        when(sessionRepository.findAvecUtilisateurByJetonHash(anyString())).thenReturn(Optional.empty());

        assertThat(service.authentifier("lds_inconnu")).isEmpty();
        assertThat(service.authentifier("eyJhbGciOi.jeton.firebase")).isEmpty();
        assertThat(service.authentifier(null)).isEmpty();
    }

    @Test
    @DisplayName("authentification - l'expiration est repoussée après un jour d'usage, pas à chaque requête")
    void prolongation() {
        LocalDateTime expirationInitiale = LocalDateTime.now().plusDays(5);
        SessionUtilisateur recente = sessionEnBase(expirationInitiale, LocalDateTime.now().minusHours(2));
        service.authentifier("lds_abc");
        assertThat(recente.getDateExpiration()).isEqualTo(expirationInitiale);

        SessionUtilisateur ancienne = sessionEnBase(expirationInitiale, LocalDateTime.now().minusDays(2));
        service.authentifier("lds_abc");
        assertThat(ancienne.getDateExpiration()).isAfter(LocalDateTime.now().plusDays(DUREE_JOURS - 1));
    }

    @Test
    @DisplayName("fermeture - seule une session est visée ; un jeton Firebase est ignoré")
    void fermeture() {
        service.fermer("lds_abc");
        service.fermer("eyJhbGciOi.jeton.firebase");

        verify(sessionRepository, times(1)).deleteByJetonHash(anyString());
        verify(sessionRepository, never()).delete(any());
    }
}
