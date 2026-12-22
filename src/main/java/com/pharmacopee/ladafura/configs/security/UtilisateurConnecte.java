package com.pharmacopee.ladafura.configs.security;

import java.security.Principal;

import com.pharmacopee.ladafura.enums.Role;

/**
 * Compte authentifié par une session téléphone + code secret.
 * Le compte est désigné par son identifiant interne : il peut n'avoir ni e-mail ni identifiant Firebase.
 */
public record UtilisateurConnecte(Long utilisateurId, Role role, boolean codeProvisoire) implements Principal {

    @Override
    public String getName() {
        return "utilisateur:" + utilisateurId;
    }
}
