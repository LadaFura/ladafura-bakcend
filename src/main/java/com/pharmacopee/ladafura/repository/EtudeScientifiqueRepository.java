package com.pharmacopee.ladafura.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.pharmacopee.ladafura.Models.EtudeScientifique;

@Repository
public interface EtudeScientifiqueRepository extends JpaRepository<EtudeScientifique, Long> {

    List<EtudeScientifique> findByPlanteId(Long planteId);

    Page<EtudeScientifique> findByPlanteId(Long planteId, Pageable pageable);

    List<EtudeScientifique> findByTitreContainingIgnoreCase(String keyword);

    /** Liste de l'administration : filtres cumulés, texte cherché sur toutes les fiches. */
    @Query("SELECT e FROM EtudeScientifique e " +
            "LEFT JOIN e.plante p " +
            "WHERE (:planteId IS NULL " +
            "OR p.id = :planteId) " +
            "AND (:avecDocument = FALSE " +
            "OR (e.documentUrl IS NOT NULL " +
            "AND TRIM(e.documentUrl) <> '')) " +
            "AND (:motif = '%%' " +
            "OR LOWER(e.titre) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR LOWER(e.auteurs) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR LOWER(e.reference) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR LOWER(e.resume) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR LOWER(p.nomScientifique) LIKE LOWER(:motif) ESCAPE '!')")
    Page<EtudeScientifique> rechercher(
            @Param("planteId") Long planteId,
            @Param("avecDocument") boolean avecDocument,
            @Param("motif") String motif,
            Pageable pageable);

    @Query("SELECT COUNT(DISTINCT e.plante.id) FROM EtudeScientifique e")
    long countPlantesCouvertes();

    @Query("SELECT COUNT(e) FROM EtudeScientifique e WHERE e.documentUrl IS NOT NULL AND TRIM(e.documentUrl) <> ''")
    long countAvecDocument();

    long countByAnneeGreaterThanEqual(Integer annee);
}
