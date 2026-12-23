package com.pharmacopee.ladafura.dto.admin.maladie;

import com.pharmacopee.ladafura.enums.CategorieMaladie;
import com.pharmacopee.ladafura.enums.GraviteMaladie;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminMaladieRequest {

    @NotBlank(message = "Le nom de la maladie est obligatoire")
    private String nom;

    private String description;

    private CategorieMaladie categorie;

    private GraviteMaladie gravite;

    @Size(max = 30, message = "Trente signes au maximum")
    private List<@NotBlank(message = "Un signe ne peut pas être vide") @Size(max = 255, message = "Un signe ne peut pas dépasser 255 caractères") String> symptomes;

    @Builder.Default
    private List<Long> planteIds = new ArrayList<>();
}
