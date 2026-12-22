package com.pharmacopee.ladafura.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.pharmacopee.ladafura.Models.Utilisateur;
import com.pharmacopee.ladafura.configs.security.UtilisateurConnecte;
import com.pharmacopee.ladafura.dto.auth.ChangerCodeRequest;
import com.pharmacopee.ladafura.dto.auth.ConnexionRequest;
import com.pharmacopee.ladafura.dto.auth.ConnexionResponse;
import com.pharmacopee.ladafura.enums.Role;
import com.pharmacopee.ladafura.enums.StatutUtilisateur;
import com.pharmacopee.ladafura.exceptions.BadRequestException;
import com.pharmacopee.ladafura.exceptions.ConflictException;
import com.pharmacopee.ladafura.exceptions.ForbiddenException;
import com.pharmacopee.ladafura.exceptions.QuotaExceededException;
import com.pharmacopee.ladafura.exceptions.UnauthorizedException;
import com.pharmacopee.ladafura.repository.UtilisateurRepository;
import com.pharmacopee.ladafura.services.impl.ConnexionTelephoneServiceImpl;
import com.pharmacopee.ladafura.services.interfaces.ISessionUtilisateurService;
import com.pharmacopee.ladafura.services.interfaces.ISessionUtilisateurService.SessionOuverte;

@ExtendWith(MockitoExtension.class)
class ConnexionTelephoneServiceImplTest {

    private static final String NUMERO = "+22370123456";
    private static final String CODE = "482913";
    private static final String JETON = "lds_jeton-de-test";

    @Mock private UtilisateurRepository utilisateurRepository;
    @Mock private ISessionUtilisateurService sessionService;

    /** Coût minimal : le test vérifie le comportement, pas la résistance de l'empreinte. */
    private final PasswordEncoder encodeur = new BCryptPasswordEncoder(4);
    private ConnexionTelephoneServiceImpl service;
    private Utilisateur vendeuse;

    @BeforeEach
    void preparer() {
        service = new ConnexionTelephoneServiceImpl(utilisateurRepository, sessionService, encodeur);
        vendeuse = new Utilisateur();
        vendeuse.setId(15L);
        vendeuse.setNom("Sissoko");
        vendeuse.setPrenom("Awa");
        vendeuse.setRole(Role.PHARMACOPEE);
        vendeuse.setIdentifiantTelephone(NUMERO);
        vendeuse.setMotDePasse(encodeur.encode(CODE));
    }

    @AfterEach
    void nettoyer() {
        SecurityContextHolder.clearContext();
    }

    private void compteExistant() {
        when(utilisateurRepository.findByIdentifiantTelephone(NUMERO)).thenReturn(Optional.of(vendeuse));
    }

    private void sessionCourante() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UtilisateurConnecte(15L, Role.PHARMACOPEE, false), JETON, List.of()));
        when(utilisateurRepository.findById(15L)).thenReturn(Optional.of(vendeuse));
    }

    @ParameterizedTest(name = "numéro saisi « {0} »")
    @ValueSource(strings = { "70123456", "70 12 34 56", "+223 70 12 34 56", "0022370123456", "223-70-12-34-56" })
    @DisplayName("POST /api/v1/auth/connexion - 200 OK quelle que soit l'écriture du numéro")
    void connexionReussie(String saisie) {
        compteExistant();
        vendeuse.setEchecsConnexion(3);
        when(sessionService.ouvrir(vendeuse)).thenReturn(new SessionOuverte(JETON, LocalDateTime.now().plusDays(30)));

        ConnexionResponse reponse = service.connecter(new ConnexionRequest(saisie, CODE));

        assertThat(reponse.getJeton()).isEqualTo(JETON);
        assertThat(reponse.getRole()).isEqualTo(Role.PHARMACOPEE);
        assertThat(reponse.isCodeProvisoire()).isFalse();
        assertThat(vendeuse.getEchecsConnexion()).isZero();
    }

    @Test
    @DisplayName("connexion - 401 avec le même message pour un numéro inconnu et pour un code erroné")
    void memeMessagePourNumeroInconnuEtCodeErrone() {
        when(utilisateurRepository.findByIdentifiantTelephone("+22376000000")).thenReturn(Optional.empty());
        compteExistant();

        Throwable numeroInconnu = org.assertj.core.api.Assertions.catchThrowable(
                () -> service.connecter(new ConnexionRequest("76 00 00 00", CODE)));
        Throwable codeErrone = org.assertj.core.api.Assertions.catchThrowable(
                () -> service.connecter(new ConnexionRequest("70 12 34 56", "111222")));

        assertThat(numeroInconnu).isInstanceOf(UnauthorizedException.class);
        assertThat(codeErrone).isInstanceOf(UnauthorizedException.class).hasMessage(numeroInconnu.getMessage());
        verify(sessionService, never()).ouvrir(any());
    }

    @Test
    @DisplayName("connexion - 401 pour un numéro mal formé, sans interroger la base")
    void numeroMalForme() {
        assertThatThrownBy(() -> service.connecter(new ConnexionRequest("12345", CODE)))
                .isInstanceOf(UnauthorizedException.class);
        verify(utilisateurRepository, never()).findByIdentifiantTelephone(any());
    }

    @Test
    @DisplayName("connexion - le compte est bloqué au 5e code erroné, puis refuse même le bon code (429)")
    void blocageApresCinqErreurs() {
        compteExistant();

        for (int essai = 1; essai <= 5; essai++) {
            assertThatThrownBy(() -> service.connecter(new ConnexionRequest(NUMERO, "111222")))
                    .isInstanceOf(UnauthorizedException.class);
        }

        assertThat(vendeuse.getBloqueJusqua()).isAfter(LocalDateTime.now().plusMinutes(14));
        assertThatThrownBy(() -> service.connecter(new ConnexionRequest(NUMERO, CODE)))
                .isInstanceOf(QuotaExceededException.class);
        verify(sessionService, never()).ouvrir(any());
    }

    @Test
    @DisplayName("connexion - un blocage expiré laisse de nouveau entrer")
    void blocageExpire() {
        compteExistant();
        vendeuse.setBloqueJusqua(LocalDateTime.now().minusMinutes(1));
        when(sessionService.ouvrir(vendeuse)).thenReturn(new SessionOuverte(JETON, LocalDateTime.now().plusDays(30)));

        service.connecter(new ConnexionRequest(NUMERO, CODE));

        assertThat(vendeuse.getBloqueJusqua()).isNull();
    }

    @Test
    @DisplayName("connexion - 403 pour un compte désactivé, seulement avec le bon code")
    void compteDesactive() {
        compteExistant();
        vendeuse.setStatut(StatutUtilisateur.SUSPENDU);

        assertThatThrownBy(() -> service.connecter(new ConnexionRequest(NUMERO, CODE))).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.connecter(new ConnexionRequest(NUMERO, "111222"))).isInstanceOf(UnauthorizedException.class);
        verify(sessionService, never()).ouvrir(any());
    }

    @Test
    @DisplayName("connexion - un compte sans code (compte Firebase) ne peut pas entrer par téléphone")
    void compteSansCode() {
        compteExistant();
        vendeuse.setMotDePasse(null);

        assertThatThrownBy(() -> service.connecter(new ConnexionRequest(NUMERO, CODE))).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    @DisplayName("connexion - le code provisoire est signalé dans la réponse")
    void codeProvisoireSignale() {
        compteExistant();
        vendeuse.setCodeProvisoire(true);
        when(sessionService.ouvrir(vendeuse)).thenReturn(new SessionOuverte(JETON, LocalDateTime.now().plusDays(30)));

        assertThat(service.connecter(new ConnexionRequest(NUMERO, CODE)).isCodeProvisoire()).isTrue();
    }

    @Test
    @DisplayName("attribution - numéro normalisé, code haché, jamais en clair")
    void attributionDesIdentifiants() {
        Utilisateur nouveau = new Utilisateur();
        when(utilisateurRepository.existsByIdentifiantTelephone("+22376543210")).thenReturn(false);

        service.attribuerIdentifiants(nouveau, "76 54 32 10", "915204", true);

        assertThat(nouveau.getIdentifiantTelephone()).isEqualTo("+22376543210");
        assertThat(nouveau.getMotDePasse()).isNotEqualTo("915204");
        assertThat(encodeur.matches("915204", nouveau.getMotDePasse())).isTrue();
        assertThat(nouveau.isCodeProvisoire()).isTrue();
    }

    @Test
    @DisplayName("attribution - 409 si le numéro sert déjà à un autre compte")
    void numeroDejaUtilise() {
        when(utilisateurRepository.existsByIdentifiantTelephone(NUMERO)).thenReturn(true);

        assertThatThrownBy(() -> service.attribuerIdentifiants(new Utilisateur(), "70 12 34 56", "915204", false))
                .isInstanceOf(ConflictException.class);
    }

    @ParameterizedTest(name = "code « {0} »")
    @ValueSource(strings = { "000000", "777777", "123456", "654321", "123456 ", "12345", "12a456", "543210" })
    @DisplayName("attribution - 400 pour un code trop facile à deviner ou mal formé")
    void codesRefuses(String code) {
        assertThatThrownBy(() -> service.attribuerIdentifiants(new Utilisateur(), "76 54 32 10", code, false))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("attribution - 400 si le code reprend la fin du numéro, ou si le numéro n'est pas malien")
    void codeTireDuNumeroOuNumeroInvalide() {
        assertThatThrownBy(() -> service.attribuerIdentifiants(new Utilisateur(), "76 91 52 04", "915204", false))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.attribuerIdentifiants(new Utilisateur(), "+33 6 12 34 56 78", "915204", false))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("PUT /api/v1/auth/code - le code provisoire est remplacé et les autres sessions sont fermées")
    void changementDeCode() {
        sessionCourante();
        vendeuse.setCodeProvisoire(true);

        service.changerCode(new ChangerCodeRequest(CODE, "730518"));

        assertThat(encodeur.matches("730518", vendeuse.getMotDePasse())).isTrue();
        assertThat(vendeuse.isCodeProvisoire()).isFalse();
        verify(sessionService).fermerAutres(15L, JETON);
    }

    @Test
    @DisplayName("changement de code - 400 si le code actuel est faux ou si le nouveau est identique")
    void changementDeCodeRefuse() {
        sessionCourante();

        assertThatThrownBy(() -> service.changerCode(new ChangerCodeRequest("111222", "730518")))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.changerCode(new ChangerCodeRequest(CODE, CODE)))
                .isInstanceOf(BadRequestException.class);
        verify(utilisateurRepository, never()).save(any());
    }

    @Test
    @DisplayName("changement de code - 401 sans session par téléphone (jeton Firebase ou anonyme)")
    void changementDeCodeSansSession() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("gerant@test.ml", "jeton-firebase", List.of()));

        assertThatThrownBy(() -> service.changerCode(new ChangerCodeRequest(CODE, "730518")))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    @DisplayName("réinitialisation - code provisoire, blocage levé, toutes les sessions fermées")
    void reinitialisation() {
        vendeuse.setBloqueJusqua(LocalDateTime.now().plusMinutes(10));
        vendeuse.setEchecsConnexion(2);

        service.reinitialiserCode(vendeuse, "915204");

        assertThat(encodeur.matches("915204", vendeuse.getMotDePasse())).isTrue();
        assertThat(vendeuse.isCodeProvisoire()).isTrue();
        assertThat(vendeuse.getBloqueJusqua()).isNull();
        assertThat(vendeuse.getEchecsConnexion()).isZero();
        verify(sessionService).fermerToutes(15L);
    }

    @Test
    @DisplayName("réinitialisation - 400 pour un compte qui ne se connecte pas par téléphone")
    void reinitialisationCompteSansTelephone() {
        vendeuse.setIdentifiantTelephone(null);

        assertThatThrownBy(() -> service.reinitialiserCode(vendeuse, "915204")).isInstanceOf(BadRequestException.class);
        verify(sessionService, never()).fermerToutes(any());
    }

    @Test
    @DisplayName("POST /api/v1/auth/deconnexion - ferme la session courante, sans effet pour un jeton Firebase")
    void deconnexion() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UtilisateurConnecte(15L, Role.PHARMACOPEE, false), JETON, List.of()));
        service.deconnecter();
        verify(sessionService).fermer(JETON);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("gerant@test.ml", "jeton-firebase", List.of()));
        service.deconnecter();
        verify(sessionService, never()).fermer("jeton-firebase");
    }
}
