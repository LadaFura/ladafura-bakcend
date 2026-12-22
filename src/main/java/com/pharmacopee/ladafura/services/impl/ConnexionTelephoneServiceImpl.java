package com.pharmacopee.ladafura.services.impl;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.pharmacopee.ladafura.Models.Utilisateur;
import com.pharmacopee.ladafura.configs.security.UtilisateurConnecte;
import com.pharmacopee.ladafura.dto.auth.ChangerCodeRequest;
import com.pharmacopee.ladafura.dto.auth.ConnexionRequest;
import com.pharmacopee.ladafura.dto.auth.ConnexionResponse;
import com.pharmacopee.ladafura.enums.StatutUtilisateur;
import com.pharmacopee.ladafura.exceptions.BadRequestException;
import com.pharmacopee.ladafura.exceptions.ConflictException;
import com.pharmacopee.ladafura.exceptions.ForbiddenException;
import com.pharmacopee.ladafura.exceptions.QuotaExceededException;
import com.pharmacopee.ladafura.exceptions.UnauthorizedException;
import com.pharmacopee.ladafura.repository.UtilisateurRepository;
import com.pharmacopee.ladafura.services.interfaces.IConnexionTelephoneService;
import com.pharmacopee.ladafura.services.interfaces.ISessionUtilisateurService;
import com.pharmacopee.ladafura.services.interfaces.ISessionUtilisateurService.SessionOuverte;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class ConnexionTelephoneServiceImpl implements IConnexionTelephoneService {

    private static final String INDICATIF_MALI = "+223";
    private static final String FORMAT_NUMERO_LOCAL = "\\d{8}";
    private static final String FORMAT_CODE = "\\d{6}";
    /** Un code à 6 chiffres n'a qu'un million de valeurs : sans blocage, il se trouverait par essais successifs. */
    private static final int ECHECS_AVANT_BLOCAGE = 5;
    private static final Duration DUREE_BLOCAGE = Duration.ofMinutes(15);
    private static final Set<String> SUITES_EVIDENTES = Set.of("012345", "123456", "234567", "345678", "456789",
            "987654", "876543", "765432", "654321", "543210");

    /** Même message que le numéro existe ou non : on ne révèle pas quels numéros ont un compte. */
    private static final String MESSAGE_IDENTIFIANTS = "Numéro de téléphone ou code secret incorrect.";
    private static final String MESSAGE_NUMERO = "Le numéro de téléphone doit comporter 8 chiffres (ex. 70 12 34 56).";

    private final UtilisateurRepository utilisateurRepository;
    private final ISessionUtilisateurService sessionService;
    private final PasswordEncoder passwordEncoder;
    /** Comparée quand le numéro est inconnu : la réponse prend le même temps que pour un compte existant. */
    private final String empreinteFactice;

    public ConnexionTelephoneServiceImpl(UtilisateurRepository utilisateurRepository,
                                         ISessionUtilisateurService sessionService,
                                         PasswordEncoder passwordEncoder) {
        this.utilisateurRepository = utilisateurRepository;
        this.sessionService = sessionService;
        this.passwordEncoder = passwordEncoder;
        this.empreinteFactice = passwordEncoder.encode("code-factice");
    }

    /**
     * Les exceptions d'échec ne doivent pas annuler la transaction : le compteur d'erreurs
     * et le blocage sont enregistrés au moment même où la connexion est refusée.
     */
    @Override
    @Transactional(noRollbackFor = { UnauthorizedException.class, QuotaExceededException.class })
    public ConnexionResponse connecter(ConnexionRequest request) {
        Utilisateur utilisateur = normaliser(request.getTelephone())
                .flatMap(utilisateurRepository::findByIdentifiantTelephone)
                .filter(compte -> compte.getMotDePasse() != null)
                .orElse(null);
        if (utilisateur == null) {
            passwordEncoder.matches(request.getCode(), empreinteFactice);
            throw new UnauthorizedException(MESSAGE_IDENTIFIANTS);
        }

        LocalDateTime maintenant = LocalDateTime.now();
        if (utilisateur.getBloqueJusqua() != null && utilisateur.getBloqueJusqua().isAfter(maintenant)) {
            long minutes = Math.max(1, Duration.between(maintenant, utilisateur.getBloqueJusqua()).toMinutes() + 1);
            throw new QuotaExceededException("Trop de codes erronés. Réessayez dans " + minutes + " minute(s).");
        }

        if (!passwordEncoder.matches(request.getCode(), utilisateur.getMotDePasse())) {
            enregistrerEchec(utilisateur, maintenant);
            throw new UnauthorizedException(MESSAGE_IDENTIFIANTS);
        }
        // Le statut n'est révélé qu'à celui qui connaît le code.
        if (utilisateur.getStatut() != StatutUtilisateur.ACTIF) {
            throw new ForbiddenException("Votre compte est désactivé. Contactez votre gérant ou un administrateur.");
        }

        utilisateur.setEchecsConnexion(0);
        utilisateur.setBloqueJusqua(null);
        SessionOuverte session = sessionService.ouvrir(utilisateur);
        log.info("Connexion par téléphone réussie pour le compte {}", utilisateur.getId());

        return ConnexionResponse.builder()
                .jeton(session.jeton())
                .dateExpiration(session.dateExpiration())
                .utilisateurId(utilisateur.getId())
                .nom(utilisateur.getNom())
                .prenom(utilisateur.getPrenom())
                .role(utilisateur.getRole())
                .codeProvisoire(utilisateur.isCodeProvisoire())
                .build();
    }

    private void enregistrerEchec(Utilisateur utilisateur, LocalDateTime maintenant) {
        int echecs = utilisateur.getEchecsConnexion() + 1;
        if (echecs >= ECHECS_AVANT_BLOCAGE) {
            utilisateur.setEchecsConnexion(0);
            utilisateur.setBloqueJusqua(maintenant.plus(DUREE_BLOCAGE));
            log.warn("Compte {} bloqué {} minutes après {} codes erronés", utilisateur.getId(),
                    DUREE_BLOCAGE.toMinutes(), ECHECS_AVANT_BLOCAGE);
        } else {
            utilisateur.setEchecsConnexion(echecs);
        }
        utilisateurRepository.save(utilisateur);
    }

    @Override
    public void deconnecter() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UtilisateurConnecte
                && authentication.getCredentials() != null) {
            sessionService.fermer(authentication.getCredentials().toString());
        }
    }

    @Override
    @Transactional
    public void changerCode(ChangerCodeRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof UtilisateurConnecte connecte)) {
            throw new UnauthorizedException("Connectez-vous avec votre numéro de téléphone pour changer votre code.");
        }
        Utilisateur utilisateur = utilisateurRepository.findById(connecte.utilisateurId())
                .orElseThrow(() -> new UnauthorizedException("Compte introuvable."));

        if (!passwordEncoder.matches(request.getCodeActuel(), utilisateur.getMotDePasse())) {
            throw new BadRequestException("Le code actuel est incorrect.");
        }
        if (request.getNouveauCode().equals(request.getCodeActuel())) {
            throw new BadRequestException("Le nouveau code doit être différent du code actuel.");
        }
        verifierCode(request.getNouveauCode(), utilisateur.getIdentifiantTelephone());

        utilisateur.setMotDePasse(passwordEncoder.encode(request.getNouveauCode()));
        utilisateur.setCodeProvisoire(false);
        utilisateurRepository.save(utilisateur);
        if (authentication.getCredentials() != null) {
            sessionService.fermerAutres(utilisateur.getId(), authentication.getCredentials().toString());
        }
        log.info("Code secret changé pour le compte {}", utilisateur.getId());
    }

    @Override
    public void attribuerIdentifiants(Utilisateur utilisateur, String telephone, String code, boolean provisoire) {
        String identifiant = normaliser(telephone).orElseThrow(() -> new BadRequestException(MESSAGE_NUMERO));
        if (utilisateurRepository.existsByIdentifiantTelephone(identifiant)) {
            throw new ConflictException("Un compte utilise déjà ce numéro de téléphone pour se connecter.");
        }
        verifierCode(code, identifiant);
        utilisateur.setIdentifiantTelephone(identifiant);
        utilisateur.setMotDePasse(passwordEncoder.encode(code));
        utilisateur.setCodeProvisoire(provisoire);
    }

    @Override
    @Transactional
    public void reinitialiserCode(Utilisateur utilisateur, String codeProvisoire) {
        if (utilisateur.getIdentifiantTelephone() == null) {
            throw new BadRequestException("Ce compte ne se connecte pas par téléphone : son code ne peut pas être réinitialisé.");
        }
        verifierCode(codeProvisoire, utilisateur.getIdentifiantTelephone());
        utilisateur.setMotDePasse(passwordEncoder.encode(codeProvisoire));
        utilisateur.setCodeProvisoire(true);
        utilisateur.setEchecsConnexion(0);
        utilisateur.setBloqueJusqua(null);
        utilisateurRepository.save(utilisateur);
        sessionService.fermerToutes(utilisateur.getId());
        log.info("Code secret réinitialisé pour le compte {}", utilisateur.getId());
    }

    /** Numéro malien : 8 chiffres, avec ou sans indicatif (+223, 00223, 223), espaces et tirets tolérés. */
    private static Optional<String> normaliser(String saisie) {
        if (saisie == null) {
            return Optional.empty();
        }
        String chiffres = saisie.replaceAll("[\\s.\\-()]", "");
        if (chiffres.startsWith(INDICATIF_MALI)) {
            chiffres = chiffres.substring(INDICATIF_MALI.length());
        } else if (chiffres.startsWith("00223")) {
            chiffres = chiffres.substring(5);
        } else if (chiffres.length() == 11 && chiffres.startsWith("223")) {
            chiffres = chiffres.substring(3);
        }
        return chiffres.matches(FORMAT_NUMERO_LOCAL) ? Optional.of(INDICATIF_MALI + chiffres) : Optional.empty();
    }

    /** Refuse les codes qu'un tiers essaierait en premier. */
    private static void verifierCode(String code, String identifiantTelephone) {
        if (code == null || !code.matches(FORMAT_CODE)) {
            throw new BadRequestException("Le code secret doit comporter exactement 6 chiffres.");
        }
        boolean chiffreUnique = code.chars().distinct().count() == 1;
        boolean finDuNumero = identifiantTelephone != null && identifiantTelephone.endsWith(code);
        if (chiffreUnique || SUITES_EVIDENTES.contains(code) || finDuNumero) {
            throw new BadRequestException("Ce code est trop facile à deviner. Choisissez 6 chiffres qui ne se suivent pas "
                    + "et qui ne reprennent pas votre numéro.");
        }
    }
}
