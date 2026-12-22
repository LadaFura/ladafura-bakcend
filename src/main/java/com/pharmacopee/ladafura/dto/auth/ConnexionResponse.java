package com.pharmacopee.ladafura.dto.auth;

import java.time.LocalDateTime;

import com.pharmacopee.ladafura.enums.Role;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Session ouverte après une connexion réussie")
public class ConnexionResponse {

    @Schema(description = "Jeton de session à envoyer dans l'en-tête Authorization (Bearer). Remis une seule fois.",
            example = "lds_Zk3...")
    private String jeton;

    @Schema(description = "Fin de la session en l'absence d'activité", example = "2026-12-15T09:30:00")
    private LocalDateTime dateExpiration;

    @Schema(description = "Identifiant du compte", example = "15")
    private Long utilisateurId;

    @Schema(example = "Sissoko")
    private String nom;

    @Schema(example = "Awa")
    private String prenom;

    @Schema(description = "Rôle plateforme du compte", example = "PHARMACOPEE")
    private Role role;

    @Schema(description = "Vrai si le code a été attribué par un tiers : il doit être changé avant toute autre opération",
            example = "false")
    private boolean codeProvisoire;
}
