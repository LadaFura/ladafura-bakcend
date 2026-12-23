package com.pharmacopee.ladafura.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.pharmacopee.ladafura.Models.DisponibiliteProduit;
import com.pharmacopee.ladafura.Models.Pharmacopee;
import com.pharmacopee.ladafura.Models.Produit;
import com.pharmacopee.ladafura.enums.StatutPharmacopee;
import com.pharmacopee.ladafura.enums.StatutProduit;
import com.pharmacopee.ladafura.repository.ClientRepository;
import com.pharmacopee.ladafura.repository.CollecteRepository;
import com.pharmacopee.ladafura.repository.DisponibiliteProduitRepository;
import com.pharmacopee.ladafura.repository.LocalisationRepository;
import com.pharmacopee.ladafura.repository.NomPlanteRepository;
import com.pharmacopee.ladafura.repository.PharmacopeeRepository;
import com.pharmacopee.ladafura.repository.ProduitRepository;
import com.pharmacopee.ladafura.repository.SourceRepository;

/**
 * Recherches à filtre texte facultatif : PostgreSQL refuse {@code lower(bytea)} quand un paramètre null
 * est envoyé sans type. Chaque recherche doit donc s'exécuter avec et sans mot-clé.
 * Mêmes prérequis que {@link SchemaMigrationIntegrationTest}. Ne JAMAIS pointer vers une base distante (Render).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(named = "LADAFURA_TEST_DB_URL", matches = ".+")
class RecherchesFacultativesIntegrationTest {

    private static final Pageable PAGE = PageRequest.of(0, 10);

    @DynamicPropertySource
    static void proprietes(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("LADAFURA_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> envOuDefaut("LADAFURA_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password", () -> envOuDefaut("LADAFURA_TEST_DB_PASSWORD", ""));
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    private static String envOuDefaut(String nom, String defaut) {
        String valeur = System.getenv(nom);
        return valeur != null ? valeur : defaut;
    }

    @Autowired private TestEntityManager em;
    @Autowired private DisponibiliteProduitRepository disponibilites;
    @Autowired private ProduitRepository produits;
    @Autowired private PharmacopeeRepository pharmacopees;
    @Autowired private CollecteRepository collectes;
    @Autowired private SourceRepository sources;
    @Autowired private LocalisationRepository localisations;
    @Autowired private NomPlanteRepository nomsPlantes;
    @Autowired private ClientRepository clients;

    /** Une recherche exécutée avec le mot-clé fourni (null = pas de filtre). */
    private record Recherche(String nom, java.util.function.BiConsumer<RecherchesFacultativesIntegrationTest, String> appel) {
        @Override
        public String toString() {
            return nom;
        }
    }

    static Stream<Recherche> recherches() {
        return Stream.of(
                new Recherche("produits d'une officine", (t, m) -> t.disponibilites.rechercherParPharmacopee(1L, m, null, null, PAGE)),
                new Recherche("produits", (t, m) -> t.produits.searchProduits(StatutProduit.VALIDE, m, null, null, PAGE)),
                new Recherche("premiers produits", (t, m) -> t.produits.searchTopByStatutAndKeyword(StatutProduit.VALIDE, m, PAGE)),
                new Recherche("pharmacopées", (t, m) -> t.pharmacopees.searchPharmacopees(StatutPharmacopee.VALIDEE, m, m, m, m, PAGE)),
                new Recherche("premières pharmacopées", (t, m) -> t.pharmacopees.searchTopByStatutAndKeyword(StatutPharmacopee.VALIDEE, m, PAGE)),
                new Recherche("suivi des collectes", (t, m) -> t.collectes.searchSuiviCollectes(1L, null, m, PAGE)),
                new Recherche("sources", (t, m) -> t.sources.searchSources(m, null, PAGE)),
                new Recherche("localisations", (t, m) -> t.localisations.searchLocalisations(m, PAGE)),
                new Recherche("noms vernaculaires", (t, m) -> t.nomsPlantes.searchNomsVernaculaires(m, m, PAGE)),
                new Recherche("clients", (t, m) -> t.clients.rechercher(1L, m, PAGE)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("recherches")
    @DisplayName("Une recherche s'exécute sans mot-clé comme avec")
    void sansEtAvecMotCle(Recherche recherche) {
        assertThatCode(() -> recherche.appel().accept(this, "baobab")).doesNotThrowAnyException();
        assertThatCode(() -> recherche.appel().accept(this, null)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Produits d'une officine : tout sans mot-clé, filtré avec, sans tenir compte de la casse")
    void produitsDUneOfficine() {
        Pharmacopee officine = em.persist(Pharmacopee.builder().nom("Officine de Ségou").statut(StatutPharmacopee.VALIDEE).build());
        ajouterProduit(officine, "Poudre de Baobab");
        ajouterProduit(officine, "Tisane de kinkéliba");
        em.flush();

        assertThat(disponibilites.rechercherParPharmacopee(officine.getId(), null, null, null, PAGE).getTotalElements()).isEqualTo(2);
        assertThat(disponibilites.rechercherParPharmacopee(officine.getId(), "baobab", null, null, PAGE).getContent())
                .extracting(d -> d.getProduit().getNom()).containsExactly("Poudre de Baobab");
    }

    private void ajouterProduit(Pharmacopee officine, String nom) {
        Produit produit = em.persist(Produit.builder().nom(nom).prix(1000.0).statut(StatutProduit.VALIDE).build());
        em.persist(DisponibiliteProduit.builder().pharmacopee(officine).produit(produit).disponible(true).quantiteStock(5).prix(1000.0).build());
    }
}
