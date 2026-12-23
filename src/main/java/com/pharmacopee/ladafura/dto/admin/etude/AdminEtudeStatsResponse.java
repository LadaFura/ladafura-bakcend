package com.pharmacopee.ladafura.dto.admin.etude;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import io.swagger.v3.oas.annotations.media.Schema;


@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminEtudeStatsResponse {

    @Schema(description = "Nombre total d'études", example = "42")
    private long total;

    @Schema(description = "Plantes ayant au moins une étude", example = "18")
    private long plantesCouvertes;

    @Schema(description = "Études dont le document est consultable", example = "30")
    private long avecDocument;

    @Schema(description = "Études publiées depuis trois ans", example = "7")
    private long recents;
}
