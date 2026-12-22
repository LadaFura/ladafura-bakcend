package com.pharmacopee.ladafura.dto.pharmacopee.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Inscription publique d'un praticien principal avec création de sa pharmacopée (statut EN_ATTENTE).
 * Le praticien se connecte ensuite avec son numéro de téléphone et le code secret choisi ici.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PraticienRegisterRequest {

    @NotBlank(message = "Le nom est obligatoire")
    private String nom;

    @NotBlank(message = "Le prénom est obligatoire")
    private String prenom;

    @Email(message = "Format d'email invalide")
    @Schema(description = "Facultatif : sert seulement de contact", example = "moussa.traore@gmail.com", nullable = true)
    private String email;

    @NotBlank(message = "Le numéro de téléphone est obligatoire")
    @Schema(description = "Numéro de connexion : numéro malien à 8 chiffres, avec ou sans indicatif +223",
            example = "70 12 34 56")
    private String telephone;

    @NotBlank(message = "Le code secret est obligatoire")
    @Pattern(regexp = "\\d{6}", message = "Le code secret doit comporter exactement 6 chiffres")
    @Schema(description = "Code secret à 6 chiffres choisi par le praticien, jamais stocké en clair", example = "482913")
    private String codeSecret;

    private String numeroAgrement;

    private String specialite;

    @NotBlank(message = "Le nom de la pharmacopée est obligatoire")
    private String nomPharmacopee;

    private String descriptionPharmacopee;

    @NotBlank(message = "Le téléphone de la pharmacopée est obligatoire")
    @Size(min = 8, max = 25, message = "Le téléphone de la pharmacopée doit contenir entre 8 et 25 caractères")
    private String telephonePharmacopee;

    private String region;

    private String cercle;

    private String commune;

    private String localite;

    private Double latitude;

    private Double longitude;
}
