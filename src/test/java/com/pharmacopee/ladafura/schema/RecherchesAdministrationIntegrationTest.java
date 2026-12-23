package com.pharmacopee.ladafura.schema;

import static com.pharmacopee.ladafura.services.support.MotifRecherche.contient;
import static com.pharmacopee.ladafura.services.support.MotifRecherche.contientSansEspace;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.pharmacopee.ladafura.Models.Avis;
import com.pharmacopee.ladafura.Models.CategorieProduit;
import com.pharmacopee.ladafura.Models.Collecte;
import com.pharmacopee.ladafura.Models.EtudeScientifique;
import com.pharmacopee.ladafura.Models.Localisation;
import com.pharmacopee.ladafura.Models.Maladie;
import com.pharmacopee.ladafura.Models.NomPlante;
import com.pharmacopee.ladafura.Models.Pharmacopee;
import com.pharmacopee.ladafura.Models.Plante;
import com.pharmacopee.ladafura.Models.Produit;
import com.pharmacopee.ladafura.Models.Utilisateur;
import com.pharmacopee.ladafura.enums.CategorieMaladie;
import com.pharmacopee.ladafura.enums.GraviteMaladie;
import com.pharmacopee.ladafura.enums.Role;
import com.pharmacopee.ladafura.enums.StatutAvis;
import com.pharmacopee.ladafura.enums.StatutCollecte;
import com.pharmacopee.ladafura.enums.StatutPharmacopee;
import com.pharmacopee.ladafura.enums.StatutPlante;
import com.pharmacopee.ladafura.enums.StatutProduit;
import com.pharmacopee.ladafura.enums.StatutUtilisateur;
import com.pharmacopee.ladafura.repository.AvisRepository;
import com.pharmacopee.ladafura.repository.CollecteRepository;
import com.pharmacopee.ladafura.repository.EtudeScientifiqueRepository;
import com.pharmacopee.ladafura.repository.MaladieRepository;
import com.pharmacopee.ladafura.repository.PharmacopeeRepository;
import com.pharmacopee.ladafura.repository.PlanteRepository;
import com.pharmacopee.ladafura.repository.ProduitRepository;
import com.pharmacopee.ladafura.repository.UtilisateurRepository;

/**
 * Listes de l'administration sur un vrai PostgreSQL : recherche, filtres cumulés et fiches incomplètes.
 * Mêmes prérequis que {@link SchemaMigrationIntegrationTest}. Ne JAMAIS pointer vers une base distante (Render).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(named = "LADAFURA_TEST_DB_URL", matches = ".+")
class RecherchesAdministrationIntegrationTest {

    private static final Pageable PAGE = PageRequest.of(0, 500, Sort.by(Sort.Direction.DESC, "id"));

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
    @Autowired private PlanteRepository plantes;
    @Autowired private ProduitRepository produits;
    @Autowired private CollecteRepository collectes;
    @Autowired private AvisRepository avis;
    @Autowired private UtilisateurRepository utilisateurs;
    @Autowired private PharmacopeeRepository pharmacopees;
    @Autowired private EtudeScientifiqueRepository etudes;
    @Autowired private MaladieRepository maladies;

    @Test
    @DisplayName("Plante : trouvée par nom scientifique, nom local ou maladie, une seule fois")
    void plantes() {
        Maladie maladie = em.persist(Maladie.builder().nom("Zztoux").build());
        Plante plante = Plante.builder().nomScientifique("Zzadansonia").statut(StatutPlante.VALIDE).build();
        plante.getMaladies().add(maladie);
        em.persist(plante);
        em.persist(NomPlante.builder().nom("Zzsira").langue("Bambara").plante(plante).build());
        em.persist(NomPlante.builder().nom("Zzsira bis").langue("Bambara").plante(plante).build());
        em.flush();

        for (String texte : List.of("ZZADANS", "zzsira", "zztoux")) {
            assertThat(plantes.rechercher(EnumSet.allOf(StatutPlante.class), contient(texte), PAGE)).as(texte).containsExactly(plante);
        }
        assertThat(plantes.rechercher(EnumSet.of(StatutPlante.ARCHIVE), contient("zzadans"), PAGE)).isEmpty();
        assertThat(plantes.rechercher(EnumSet.allOf(StatutPlante.class), contient(null), PAGE)).contains(plante);
    }

    @Test
    @DisplayName("Produit : statut, catégorie et texte se cumulent ; un produit sans catégorie reste listé")
    void produits() {
        CategorieProduit categorie = em.persist(CategorieProduit.builder().nom("Zztisanes").statut(true).build());
        Produit classe = em.persist(Produit.builder().nom("Zzun").prix(1.0).statut(StatutProduit.VALIDE).categorie(categorie).build());
        Produit sansCategorie = em.persist(Produit.builder().nom("Zzdeux").prix(1.0).statut(StatutProduit.VALIDE).build());
        em.persist(Produit.builder().nom("Zztrois").prix(1.0).statut(StatutProduit.EN_ATTENTE).categorie(categorie).build());
        em.flush();

        assertThat(produits.rechercher(EnumSet.of(StatutProduit.VALIDE), categorie.getId(), contient("zz"), PAGE)).containsExactly(classe);
        assertThat(produits.rechercher(EnumSet.allOf(StatutProduit.class), null, contient(null), PAGE)).contains(sansCategorie);
    }

    @Test
    @DisplayName("Collecte : trouvée par lieu ; une collecte sans agent, source ni lieu reste listée")
    void collectes() {
        Localisation lieu = em.persist(Localisation.builder().region("Zzségou").cercle("Zzcercle").commune("Zzcommune").localite("Zzlocalité").build());
        Collecte situee = em.persist(Collecte.builder().dateCollecte(LocalDateTime.now()).statut(StatutCollecte.SOUMISE).localisation(lieu).build());
        Collecte incomplete = em.persist(Collecte.builder().dateCollecte(LocalDateTime.now()).statut(StatutCollecte.SOUMISE).build());
        em.flush();

        assertThat(collectes.rechercher(EnumSet.of(StatutCollecte.SOUMISE), contient("zzcomm"), PAGE)).containsExactly(situee);
        assertThat(collectes.rechercher(EnumSet.allOf(StatutCollecte.class), contient(null), PAGE)).contains(situee, incomplete);
    }

    @Test
    @DisplayName("Avis, compte et pharmacopée : nom complet dans les deux sens, note, téléphone avec ou sans espaces")
    void personnes() {
        Utilisateur personne = new Utilisateur();
        personne.setPrenom("Zzawa");
        personne.setNom("Zzdiallo");
        personne.setTelephone("+223 70 99 88 77");
        personne.setRole(Role.POPULATION);
        personne.setStatut(StatutUtilisateur.ACTIF);
        personne.setDateCreation(LocalDateTime.now());
        em.persist(personne);
        Pharmacopee officine = em.persist(Pharmacopee.builder().nom("Zzofficine").telephone("20229988").utilisateur(personne)
                .statut(StatutPharmacopee.EN_ATTENTE).build());
        Avis unAvis = em.persist(Avis.builder().note(4).dateAvis(LocalDateTime.now()).statut(StatutAvis.PUBLIE)
                .utilisateur(personne).pharmacopee(officine).build());
        em.flush();

        for (String texte : List.of("zzawa zzdiallo", "Zzdiallo zzawa", "70 99 88 77", "70998877")) {
            assertThat(utilisateurs.rechercher(EnumSet.allOf(Role.class), EnumSet.allOf(StatutUtilisateur.class),
                    contient(texte), contientSansEspace(texte), PAGE)).as(texte).containsExactly(personne);
        }
        assertThat(pharmacopees.rechercher(EnumSet.allOf(StatutPharmacopee.class), contient("20 22 99 88"),
                contientSansEspace("20 22 99 88"), PAGE)).containsExactly(officine);
        assertThat(avis.rechercher(EnumSet.allOf(StatutAvis.class), null, 4, contient("zzofficine"), PAGE)).containsExactly(unAvis);
        assertThat(avis.rechercher(EnumSet.allOf(StatutAvis.class), null, 5, contient("zzofficine"), PAGE)).isEmpty();
    }

    @Test
    @DisplayName("Étude : filtres par plante et par document, et compteurs")
    void etudes() {
        Plante plante = em.persist(Plante.builder().nomScientifique("Zzmoringa").statut(StatutPlante.VALIDE).build());
        long avant = etudes.countAvecDocument();
        EtudeScientifique avecDocument = em.persist(EtudeScientifique.builder().titre("Zzune").annee(2020).documentUrl("/a.pdf").plante(plante).build());
        EtudeScientifique sansDocument = em.persist(EtudeScientifique.builder().titre("Zzdeux").documentUrl(" ").plante(plante).build());
        em.flush();

        assertThat(etudes.rechercher(plante.getId(), false, contient("zzmoringa"), PAGE)).containsExactly(sansDocument, avecDocument);
        assertThat(etudes.rechercher(null, true, contient("zz"), PAGE)).containsExactly(avecDocument);
        assertThat(etudes.countAvecDocument()).isEqualTo(avant + 1);
        assertThat(etudes.countPlantesCouvertes()).isPositive();
    }

    @Test
    @DisplayName("Maladie : classement et signes conservés dans l'ordre, puis retrouvés")
    void maladies() {
        Maladie maladie = em.persist(Maladie.builder().nom("Zzpalu").categorie(CategorieMaladie.INFECTIEUSE)
                .gravite(GraviteMaladie.SEVERE).symptomes(List.of("Zzfrissons", "Fièvre")).build());
        em.flush();
        em.clear();

        Maladie relue = maladies.rechercher(CategorieMaladie.INFECTIEUSE, contient("zzfriss"), PAGE).getContent().getFirst();
        assertThat(relue).isEqualTo(maladie);
        assertThat(relue.getSymptomes()).containsExactly("Zzfrissons", "Fièvre");

        relue.getSymptomes().removeFirst();
        em.flush();
        em.clear();
        assertThat(em.find(Maladie.class, maladie.getId()).getSymptomes()).containsExactly("Fièvre");
        assertThat(maladies.rechercher(CategorieMaladie.DIGESTIVE, contient("zzpalu"), PAGE)).isEmpty();
    }
}
