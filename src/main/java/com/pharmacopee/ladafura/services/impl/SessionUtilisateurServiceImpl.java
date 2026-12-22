package com.pharmacopee.ladafura.services.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.pharmacopee.ladafura.Models.SessionUtilisateur;
import com.pharmacopee.ladafura.Models.Utilisateur;
import com.pharmacopee.ladafura.configs.security.UtilisateurConnecte;
import com.pharmacopee.ladafura.enums.StatutUtilisateur;
import com.pharmacopee.ladafura.repository.SessionUtilisateurRepository;
import com.pharmacopee.ladafura.services.interfaces.ISessionUtilisateurService;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class SessionUtilisateurServiceImpl implements ISessionUtilisateurService {

    /** 256 bits d'aléa : un jeton ne se devine pas, une empreinte SHA-256 simple suffit donc à le protéger en base. */
    private static final int OCTETS_JETON = 32;
    /** L'expiration n'est repoussée qu'une fois par jour : pas d'écriture en base à chaque requête. */
    private static final long HEURES_ENTRE_DEUX_PROLONGATIONS = 24;

    private final SessionUtilisateurRepository sessionRepository;
    private final long dureeJours;
    private final SecureRandom aleatoire = new SecureRandom();

    public SessionUtilisateurServiceImpl(SessionUtilisateurRepository sessionRepository,
                                         @Value("${ladafura.session.duree-jours:30}") long dureeJours) {
        this.sessionRepository = sessionRepository;
        this.dureeJours = dureeJours;
    }

    @Override
    @Transactional
    public SessionOuverte ouvrir(Utilisateur utilisateur) {
        LocalDateTime maintenant = LocalDateTime.now();
        sessionRepository.deleteByUtilisateurIdAndDateExpirationBefore(utilisateur.getId(), maintenant);

        byte[] octets = new byte[OCTETS_JETON];
        aleatoire.nextBytes(octets);
        String jeton = PREFIXE_JETON + Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
        LocalDateTime expiration = maintenant.plusDays(dureeJours);

        sessionRepository.save(SessionUtilisateur.builder()
                .utilisateur(utilisateur)
                .jetonHash(empreinte(jeton))
                .dateCreation(maintenant)
                .dateExpiration(expiration)
                .dateDernierUsage(maintenant)
                .build());
        return new SessionOuverte(jeton, expiration);
    }

    @Override
    @Transactional
    public Optional<UtilisateurConnecte> authentifier(String jeton) {
        if (jeton == null || !jeton.startsWith(PREFIXE_JETON)) {
            return Optional.empty();
        }
        Optional<SessionUtilisateur> trouvee = sessionRepository.findAvecUtilisateurByJetonHash(empreinte(jeton));
        if (trouvee.isEmpty()) {
            return Optional.empty();
        }
        SessionUtilisateur session = trouvee.get();
        LocalDateTime maintenant = LocalDateTime.now();
        if (!session.getDateExpiration().isAfter(maintenant)) {
            sessionRepository.delete(session);
            return Optional.empty();
        }
        Utilisateur utilisateur = session.getUtilisateur();
        // Un compte désactivé perd l'accès dès la requête suivante, sans attendre l'expiration.
        if (utilisateur.getStatut() != StatutUtilisateur.ACTIF) {
            log.warn("Session refusée : compte {} au statut {}", utilisateur.getId(), utilisateur.getStatut());
            return Optional.empty();
        }
        if (session.getDateDernierUsage().isBefore(maintenant.minusHours(HEURES_ENTRE_DEUX_PROLONGATIONS))) {
            session.setDateDernierUsage(maintenant);
            session.setDateExpiration(maintenant.plusDays(dureeJours));
        }
        return Optional.of(new UtilisateurConnecte(utilisateur.getId(), utilisateur.getRole(), utilisateur.isCodeProvisoire()));
    }

    @Override
    @Transactional
    public void fermer(String jeton) {
        if (jeton != null && jeton.startsWith(PREFIXE_JETON)) {
            sessionRepository.deleteByJetonHash(empreinte(jeton));
        }
    }

    @Override
    @Transactional
    public void fermerToutes(Long utilisateurId) {
        sessionRepository.deleteByUtilisateurId(utilisateurId);
    }

    @Override
    @Transactional
    public void fermerAutres(Long utilisateurId, String jetonCourant) {
        sessionRepository.deleteByUtilisateurIdAndJetonHashNot(utilisateurId, empreinte(jetonCourant));
    }

    private static String empreinte(String jeton) {
        try {
            byte[] hache = MessageDigest.getInstance("SHA-256").digest(jeton.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hache);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible sur cette plateforme", e);
        }
    }
}
