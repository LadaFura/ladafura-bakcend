package com.pharmacopee.ladafura.dto.pharmacopee.membre;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Création du compte d'une personne sans compte LADAFURA, ajoutée directement comme membre actif")
public class CreerMembreRequest {

    @NotBlank(message = "Le nom est obligatoire")
    @Schema(example = "Sissoko")
    private String nom;

    @NotBlank(message = "Le prénom est obligatoire")
    @Schema(example = "Awa")
    private String prenom;

    @Email(message = "L'email n'est pas valide")
    @Schema(description = "Facultatif : sert seulement de contact", example = "awa.sissoko@gmail.com", nullable = true)
    private String email;

    @NotBlank(message = "Le téléphone est obligatoire")
    @Schema(description = "Numéro de connexion : numéro malien à 8 chiffres, avec ou sans indicatif +223",
            example = "70 00 00 00")
    private String telephone;

    @NotBlank(message = "Le code provisoire est obligatoire")
    @Pattern(regexp = "\\d{6}", message = "Le code provisoire doit comporter exactement 6 chiffres")
    @Schema(description = "Code provisoire à 6 chiffres, à transmettre de vive voix. La personne choisit son propre code "
            + "à sa première connexion. Jamais stocké en clair.", example = "915204")
    private String codeProvisoire;

    @NotEmpty(message = "Au moins un rôle est obligatoire")
    private List<Long> roleIds;

    @Size(max = 100, message = "Le poste ne doit pas dépasser 100 caractères")
    @Schema(example = "Vendeuse")
    private String poste;
}
