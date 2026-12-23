package com.pharmacopee.ladafura.services;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.pharmacopee.ladafura.services.support.MotifRecherche;

class MotifRechercheTest {

    @Test
    @DisplayName("Sans texte, le motif accepte tout et n'est jamais null")
    void sansTexte() {
        assertThat(MotifRecherche.contient(null)).isEqualTo("%%");
        assertThat(MotifRecherche.contient("   ")).isEqualTo("%%");
        assertThat(MotifRecherche.contientSansEspace(null)).isEqualTo("%%");
    }

    @Test
    @DisplayName("Les jokers saisis sont cherchés tels quels")
    void jokersNeutralises() {
        assertThat(MotifRecherche.contient(" 100%_! ")).isEqualTo("%100!%!_!!%");
    }

    @Test
    @DisplayName("Un téléphone se cherche avec ou sans espaces")
    void telephone() {
        assertThat(MotifRecherche.contientSansEspace("70 12 34 56")).isEqualTo("%70123456%");
    }
}
