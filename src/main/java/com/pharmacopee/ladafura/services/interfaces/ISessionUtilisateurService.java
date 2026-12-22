package com.pharmacopee.ladafura.services.interfaces;

import java.time.LocalDateTime;
import java.util.Optional;

import com.pharmacopee.ladafura.Models.Utilisateur;
import com.pharmacopee.ladafura.configs.security.UtilisateurConnecte;

/**
 * Sessions ouvertes par une connexion téléphone + code secret.
 * Le jeton n'existe en clair que chez le client : la base n'en garde que l'empreinte.
 */
public interface ISessionUtilisateurService {

    /** Distingue un jeton de session d'un jeton Firebase, accepté pendant la transition. */
    String PREFIXE_JETON = "lds_";

    record SessionOuverte(String jeton, LocalDateTime dateExpiration) {
    }

    SessionOuverte ouvrir(Utilisateur utilisateur);

    /**
     * Compte lié à un jeton encore valide. Vide si le jeton est inconnu, expiré ou si le compte n'est plus actif.
     * Repousse l'expiration quand la session est utilisée.
     */
    Optional<UtilisateurConnecte> authentifier(String jeton);

    void fermer(String jeton);

    /** Coupe toutes les sessions d'un compte (code réinitialisé par un tiers). */
    void fermerToutes(Long utilisateurId);

    /** Coupe les autres appareils après un changement de code, sans déconnecter celui qui l'a changé. */
    void fermerAutres(Long utilisateurId, String jetonCourant);
}
