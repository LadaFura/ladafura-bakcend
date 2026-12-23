package com.pharmacopee.ladafura.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.pharmacopee.ladafura.Models.Maladie;
import com.pharmacopee.ladafura.enums.CategorieMaladie;

@Repository
public interface MaladieRepository extends JpaRepository<Maladie, Long> {

    Optional<Maladie> findByNomIgnoreCase(String nom);

    boolean existsByNomIgnoreCase(String nom);

    List<Maladie> findByNomContainingIgnoreCase(String keyword);

    Page<Maladie> findByNomContainingIgnoreCase(String keyword, Pageable pageable);

    /** Liste de l'administration : filtres cumulés, texte cherché sur toutes les fiches. */
    @Query("SELECT m FROM Maladie m " +
            "WHERE (:categorie IS NULL " +
            "OR m.categorie = :categorie) " +
            "AND (:motif = '%%' " +
            "OR EXISTS (SELECT p.id FROM m.plantes p " +
            "WHERE LOWER(p.nomScientifique) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR EXISTS (SELECT n.id FROM NomPlante n " +
            "WHERE n.plante = p " +
            "AND LOWER(n.nom) LIKE LOWER(:motif) ESCAPE '!')) " +
            "OR EXISTS (SELECT 1 FROM m.symptomes s " +
            "WHERE LOWER(s) LIKE LOWER(:motif) ESCAPE '!') " +
            "OR LOWER(m.nom) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR LOWER(m.description) LIKE LOWER(:motif) ESCAPE '!')")
    Page<Maladie> rechercher(
            @Param("categorie") CategorieMaladie categorie,
            @Param("motif") String motif,
            Pageable pageable);
}
