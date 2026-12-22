package com.pharmacopee.ladafura.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Connexion par numéro de téléphone et code secret")
public class ConnexionRequest {

    @NotBlank(message = "Le numéro de téléphone est obligatoire")
    @Schema(description = "Numéro malien à 8 chiffres, avec ou sans indicatif +223", example = "70 12 34 56")
    private String telephone;

    @NotBlank(message = "Le code secret est obligatoire")
    @Schema(description = "Code secret à 6 chiffres", example = "482913")
    private String code;
}
