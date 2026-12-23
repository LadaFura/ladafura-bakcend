package com.pharmacopee.ladafura.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.pharmacopee.ladafura.Models.DisponibiliteProduit;

@Repository
public interface DisponibiliteProduitRepository extends JpaRepository<DisponibiliteProduit, Long> {

    List<DisponibiliteProduit> findByPharmacopeeId(Long pharmacopeeId);

    Page<DisponibiliteProduit> findByPharmacopeeId(Long pharmacopeeId, Pageable pageable);

    Page<DisponibiliteProduit> findByPharmacopeeIdAndDisponible(Long pharmacopeeId, Boolean disponible, Pageable pageable);

    /** Une quantité absente compte comme une rupture, comme dans la synthèse du stock. */
    @org.springframework.data.jpa.repository.Query("SELECT d FROM DisponibiliteProduit d WHERE d.pharmacopee.id = :pharmacopeeId AND d.disponible IN :disponibilites AND COALESCE(d.quantiteStock, 0) <= 0")
    Page<DisponibiliteProduit> findEnRupture(
            @org.springframework.data.repository.query.Param("pharmacopeeId") Long pharmacopeeId,
            @org.springframework.data.repository.query.Param("disponibilites") List<Boolean> disponibilites,
            Pageable pageable);

    @org.springframework.data.jpa.repository.Query("SELECT d FROM DisponibiliteProduit d WHERE d.pharmacopee.id = :pharmacopeeId AND d.disponible IN :disponibilites AND d.quantiteStock > 0")
    Page<DisponibiliteProduit> findEnStock(
            @org.springframework.data.repository.query.Param("pharmacopeeId") Long pharmacopeeId,
            @org.springframework.data.repository.query.Param("disponibilites") List<Boolean> disponibilites,
            Pageable pageable);

    /**
     * Produits d'une pharmacopée, filtres facultatifs (null = pas de filtre).
     * Catégorie en jointure externe : un produit sans catégorie reste listé quand aucune catégorie n'est demandée.
     * CAST obligatoire : sans lui, PostgreSQL reçoit un mot-clé null comme bytea et refuse lower(bytea).
     */
    @org.springframework.data.jpa.repository.Query(
           value = "SELECT d FROM DisponibiliteProduit d JOIN d.produit p LEFT JOIN p.categorie c " +
                   "WHERE d.pharmacopee.id = :pharmacopeeId " +
                   "AND (:disponible IS NULL OR d.disponible = :disponible) " +
                   "AND (:categorieId IS NULL OR c.id = :categorieId) " +
                   "AND (:keyword IS NULL OR LOWER(p.nom) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')) " +
                   "     OR LOWER(p.forme) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')))",
           countQuery = "SELECT COUNT(d) FROM DisponibiliteProduit d JOIN d.produit p LEFT JOIN p.categorie c " +
                   "WHERE d.pharmacopee.id = :pharmacopeeId " +
                   "AND (:disponible IS NULL OR d.disponible = :disponible) " +
                   "AND (:categorieId IS NULL OR c.id = :categorieId) " +
                   "AND (:keyword IS NULL OR LOWER(p.nom) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')) " +
                   "     OR LOWER(p.forme) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')))")
    Page<DisponibiliteProduit> rechercherParPharmacopee(
            @org.springframework.data.repository.query.Param("pharmacopeeId") Long pharmacopeeId,
            @org.springframework.data.repository.query.Param("keyword") String keyword,
            @org.springframework.data.repository.query.Param("categorieId") Long categorieId,
            @org.springframework.data.repository.query.Param("disponible") Boolean disponible,
            Pageable pageable);

    List<DisponibiliteProduit> findByProduitId(Long produitId);

    List<DisponibiliteProduit> findByProduitIdAndDisponibleTrue(Long produitId);

    @org.springframework.data.jpa.repository.Query("SELECT d FROM DisponibiliteProduit d JOIN FETCH d.pharmacopee ph LEFT JOIN FETCH ph.localisation WHERE d.produit.id = :produitId AND ph.statut = com.pharmacopee.ladafura.enums.StatutPharmacopee.VALIDEE")
    List<DisponibiliteProduit> findOffresValideesByProduitId(@org.springframework.data.repository.query.Param("produitId") Long produitId);

    Optional<DisponibiliteProduit> findByPharmacopeeIdAndProduitId(Long pharmacopeeId, Long produitId);

    boolean existsByPharmacopeeIdAndProduitId(Long pharmacopeeId, Long produitId);

    Optional<DisponibiliteProduit> findByIdAndPharmacopeeId(Long id, Long pharmacopeeId);

    /** Verrou : sérialise les écritures de stock et de lots d'une même fiche. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT d FROM DisponibiliteProduit d WHERE d.id = :id AND d.pharmacopee.id = :pharmacopeeId")
    Optional<DisponibiliteProduit> findByIdAndPharmacopeeIdForUpdate(
            @org.springframework.data.repository.query.Param("id") Long id,
            @org.springframework.data.repository.query.Param("pharmacopeeId") Long pharmacopeeId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT d FROM DisponibiliteProduit d WHERE d.pharmacopee.id = :pharmacopeeId AND d.produit.id = :produitId")
    Optional<DisponibiliteProduit> findByPharmacopeeIdAndProduitIdForUpdate(
            @org.springframework.data.repository.query.Param("pharmacopeeId") Long pharmacopeeId,
            @org.springframework.data.repository.query.Param("produitId") Long produitId);

    long countByPharmacopeeId(Long pharmacopeeId);

    @org.springframework.data.jpa.repository.Query(value = "SELECT d FROM DisponibiliteProduit d JOIN FETCH d.produit p LEFT JOIN FETCH p.categorie WHERE d.pharmacopee.id = :pharmacopeeId AND p.statut = com.pharmacopee.ladafura.enums.StatutProduit.VALIDE AND (:disponibleOnly IS NULL OR :disponibleOnly = false OR d.disponible = true)",
           countQuery = "SELECT COUNT(d) FROM DisponibiliteProduit d WHERE d.pharmacopee.id = :pharmacopeeId AND d.produit.statut = com.pharmacopee.ladafura.enums.StatutProduit.VALIDE AND (:disponibleOnly IS NULL OR :disponibleOnly = false OR d.disponible = true)")
    Page<DisponibiliteProduit> findProduitsByPharmacopeeId(
            @org.springframework.data.repository.query.Param("pharmacopeeId") Long pharmacopeeId,
            @org.springframework.data.repository.query.Param("disponibleOnly") Boolean disponibleOnly,
            Pageable pageable);

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(d) FROM DisponibiliteProduit d WHERE d.pharmacopee.id = :pharmacopeeId AND d.produit.statut = com.pharmacopee.ladafura.enums.StatutProduit.VALIDE")
    long countProduitsValidesByPharmacopeeId(@org.springframework.data.repository.query.Param("pharmacopeeId") Long pharmacopeeId);

    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT d FROM DisponibiliteProduit d " +
           "JOIN FETCH d.pharmacopee ph " +
           "LEFT JOIN FETCH ph.localisation " +
           "JOIN FETCH d.produit pr " +
           "WHERE ph.statut = com.pharmacopee.ladafura.enums.StatutPharmacopee.VALIDEE " +
           "AND d.disponible = true " +
           "AND pr.statut = com.pharmacopee.ladafura.enums.StatutProduit.VALIDE " +
           "AND (LOWER(pr.nom) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "     OR LOWER(pr.description) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "     OR LOWER(pr.composition) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    List<DisponibiliteProduit> searchDisponibilitesByProduitKeyword(@org.springframework.data.repository.query.Param("keyword") String keyword);

    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT d FROM DisponibiliteProduit d " +
           "JOIN FETCH d.pharmacopee ph " +
           "LEFT JOIN FETCH ph.localisation " +
           "JOIN FETCH d.produit pr " +
           "LEFT JOIN pr.maladies pm " +
           "LEFT JOIN pr.compositions cp " +
           "LEFT JOIN cp.plante pl " +
           "LEFT JOIN pl.maladies plm " +
           "WHERE ph.statut = com.pharmacopee.ladafura.enums.StatutPharmacopee.VALIDEE " +
           "AND d.disponible = true " +
           "AND pr.statut = com.pharmacopee.ladafura.enums.StatutProduit.VALIDE " +
           "AND (LOWER(pm.nom) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "     OR LOWER(pm.description) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "     OR LOWER(plm.nom) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "     OR LOWER(plm.description) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    List<DisponibiliteProduit> searchDisponibilitesByMaladieKeyword(@org.springframework.data.repository.query.Param("keyword") String keyword);

    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT d FROM DisponibiliteProduit d " +
           "JOIN FETCH d.pharmacopee ph " +
           "LEFT JOIN FETCH ph.localisation " +
           "JOIN FETCH d.produit pr " +
           "JOIN pr.compositions cp " +
           "JOIN cp.plante pl " +
           "LEFT JOIN pl.nomsPlante np " +
           "WHERE ph.statut = com.pharmacopee.ladafura.enums.StatutPharmacopee.VALIDEE " +
           "AND d.disponible = true " +
           "AND pr.statut = com.pharmacopee.ladafura.enums.StatutProduit.VALIDE " +
           "AND (LOWER(pl.nomScientifique) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "     OR LOWER(np.nom) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    List<DisponibiliteProduit> searchDisponibilitesByPlanteKeyword(@org.springframework.data.repository.query.Param("keyword") String keyword);
}
