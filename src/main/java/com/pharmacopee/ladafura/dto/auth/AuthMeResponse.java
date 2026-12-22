package com.pharmacopee.ladafura.dto.auth;

import java.time.LocalDateTime;

import com.pharmacopee.ladafura.enums.Role;
import com.pharmacopee.ladafura.enums.StatutUtilisateur;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Informations neutres d'identification et de session pour tout utilisateur connecté")
public class AuthMeResponse {

    @Schema(description = "Identifiant unique de l'utilisateur", example = "15")
    private Long id;

    @Schema(description = "Nom de famille", example = "Diarra")
    private String nom;

    @Schema(description = "Prénom", example = "Fatoumata")
    private String prenom;

    @Schema(description = "Adresse email officielle de l'utilisateur", example = "fatoumata.diarra@gmail.com")
    private String email;

    @Schema(description = "Numéro de téléphone de contact", example = "+223 70 12 34 56")
    private String telephone;

    @Schema(description = "Rôle applicatif attribué (POPULATION ou AGENT_COLLECTE)", example = "POPULATION")
    private Role role;

    @Schema(description = "Statut actuel du compte", example = "ACTIF")
    private StatutUtilisateur statut;

    @Schema(description = "Identifiant unique Firebase UID", example = "uid-firebase-12345")
    private String firebaseUid;

    @Schema(description = "Vrai si le code secret a été attribué par un tiers et doit être changé", example = "false")
    private boolean codeProvisoire;

    @Schema(description = "Date de création du compte", example = "2026-09-28T14:00:00")
    private LocalDateTime dateCreation;
}
