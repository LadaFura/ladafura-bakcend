package com.pharmacopee.ladafura.configs.security;

import java.util.Optional;

import org.springframework.security.core.Authentication;

import com.pharmacopee.ladafura.Models.Utilisateur;
import com.pharmacopee.ladafura.repository.UtilisateurRepository;

/**
 * Point unique pour retrouver le compte d'une requête authentifiée, quel que soit le type de jeton :
 * session téléphone + code (identifiant interne) ou jeton Firebase (e-mail puis identifiant Firebase),
 * accepté pendant la transition.
 */
public final class IdentiteCourante {

    private IdentiteCourante() {
    }

    public static Optional<Utilisateur> trouver(Authentication authentication, UtilisateurRepository utilisateurRepository) {
        if (authentication.getPrincipal() instanceof UtilisateurConnecte connecte) {
            return utilisateurRepository.findById(connecte.utilisateurId());
        }
        String identifiant = authentication.getName();
        return utilisateurRepository.findByEmail(identifiant)
                .or(() -> utilisateurRepository.findByFirebaseUid(identifiant));
    }
}
