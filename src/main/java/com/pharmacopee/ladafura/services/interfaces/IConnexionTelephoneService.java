package com.pharmacopee.ladafura.services.interfaces;

import com.pharmacopee.ladafura.Models.Utilisateur;
import com.pharmacopee.ladafura.dto.auth.ChangerCodeRequest;
import com.pharmacopee.ladafura.dto.auth.ConnexionRequest;
import com.pharmacopee.ladafura.dto.auth.ConnexionResponse;

/**
 * Connexion par numéro de téléphone et code secret à 6 chiffres, sans service externe (ENF04).
 */
public interface IConnexionTelephoneService {

    /**
     * @throws com.pharmacopee.ladafura.exceptions.UnauthorizedException numéro inconnu ou code erroné (même message)
     * @throws com.pharmacopee.ladafura.exceptions.QuotaExceededException compte bloqué après trop de codes erronés
     * @throws com.pharmacopee.ladafura.exceptions.ForbiddenException compte désactivé
     */
    ConnexionResponse connecter(ConnexionRequest request);

    /** Ferme la session de la requête courante ; sans effet pour un jeton Firebase. */
    void deconnecter();

    /**
     * Change le code du compte connecté et coupe ses autres sessions.
     *
     * @throws com.pharmacopee.ladafura.exceptions.BadRequestException code actuel erroné, nouveau code refusé
     */
    void changerCode(ChangerCodeRequest request);

    /**
     * Donne à un compte son numéro de connexion et son code. N'enregistre pas le compte : l'appelant le fait.
     *
     * @param provisoire vrai si le code est choisi par un tiers (gérant, administrateur)
     * @throws com.pharmacopee.ladafura.exceptions.BadRequestException numéro ou code invalide
     * @throws com.pharmacopee.ladafura.exceptions.ConflictException numéro déjà utilisé pour se connecter
     */
    void attribuerIdentifiants(Utilisateur utilisateur, String telephone, String code, boolean provisoire);

    /**
     * Remplace le code d'un compte par un code provisoire, lève son blocage et coupe ses sessions.
     * L'autorisation d'agir sur ce compte est vérifiée par l'appelant.
     *
     * @throws com.pharmacopee.ladafura.exceptions.BadRequestException compte sans connexion par téléphone, code refusé
     */
    void reinitialiserCode(Utilisateur utilisateur, String codeProvisoire);
}
