package com.pharmacopee.ladafura.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Changement de son propre code secret")
public class ChangerCodeRequest {

    @NotBlank(message = "Le code actuel est obligatoire")
    @Schema(description = "Code secret actuel (ou code provisoire reçu)", example = "482913")
    private String codeActuel;

    @NotBlank(message = "Le nouveau code est obligatoire")
    @Pattern(regexp = "\\d{6}", message = "Le code secret doit comporter exactement 6 chiffres")
    @Schema(description = "Nouveau code secret à 6 chiffres", example = "730518")
    private String nouveauCode;
}
