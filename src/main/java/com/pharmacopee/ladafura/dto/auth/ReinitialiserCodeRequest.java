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
@Schema(description = "Attribution d'un code provisoire à une personne qui a oublié le sien")
public class ReinitialiserCodeRequest {

    @NotBlank(message = "Le code provisoire est obligatoire")
    @Pattern(regexp = "\\d{6}", message = "Le code provisoire doit comporter exactement 6 chiffres")
    @Schema(description = "Code provisoire à 6 chiffres, à transmettre de vive voix ; la personne devra le changer",
            example = "915204")
    private String codeProvisoire;
}
