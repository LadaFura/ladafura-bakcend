package com.pharmacopee.ladafura.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.pharmacopee.ladafura.Models.Pharmacopee;
import com.pharmacopee.ladafura.enums.StatutPharmacopee;

@Repository
public interface PharmacopeeRepository extends JpaRepository<Pharmacopee, Long> {

    List<Pharmacopee> findByStatut(StatutPharmacopee statut);

    Optional<Pharmacopee> findByIdAndStatut(Long id, StatutPharmacopee statut);

    Page<Pharmacopee> findByStatut(StatutPharmacopee statut, Pageable pageable);

    Optional<Pharmacopee> findByUtilisateurId(Long utilisateurId);

    Optional<Pharmacopee> findFirstByUtilisateurIdOrderByIdAsc(Long utilisateurId);

    Optional<Pharmacopee> findByIdAndUtilisateurId(Long id, Long utilisateurId);

    List<Pharmacopee> findAllByUtilisateurId(Long utilisateurId);

    List<Pharmacopee> findAllByUtilisateurFirebaseUid(String firebaseUid);

    List<Pharmacopee> findAllByUtilisateurEmail(String email);

    long countByUtilisateurId(Long utilisateurId);

    List<Pharmacopee> findAllByPraticiensId(Long praticienId);

    long countByPraticiensId(Long praticienId);

    Optional<Pharmacopee> findByUtilisateurFirebaseUid(String firebaseUid);

    Optional<Pharmacopee> findByUtilisateurEmail(String email);

    long countByStatut(StatutPharmacopee statut);

    List<Pharmacopee> findByNomContainingIgnoreCase(String keyword);

    Page<Pharmacopee> findByNomContainingIgnoreCase(String keyword, Pageable pageable);

    @Query("SELECT p FROM Pharmacopee p LEFT JOIN p.localisation l WHERE p.statut = :statut " +
           "AND (:keyword IS NULL OR :keyword = '' OR LOWER(p.nom) LIKE LOWER(CONCAT('%', :keyword, '%')) OR LOWER(p.description) LIKE LOWER(CONCAT('%', :keyword, '%'))) " +
           "AND (:region IS NULL OR :region = '' OR LOWER(l.region) LIKE LOWER(CONCAT('%', :region, '%'))) " +
           "AND (:cercle IS NULL OR :cercle = '' OR LOWER(l.cercle) LIKE LOWER(CONCAT('%', :cercle, '%'))) " +
           "AND (:commune IS NULL OR :commune = '' OR LOWER(l.commune) LIKE LOWER(CONCAT('%', :commune, '%')))")
    Page<Pharmacopee> searchPharmacopees(@Param("statut") StatutPharmacopee statut,
                                         @Param("keyword") String keyword,
                                         @Param("region") String region,
                                         @Param("cercle") String cercle,
                                         @Param("commune") String commune,
                                         Pageable pageable);

    @Query("SELECT p FROM Pharmacopee p LEFT JOIN p.localisation l WHERE p.statut = :statut " +
           "AND (:keyword IS NULL OR :keyword = '' OR LOWER(p.nom) LIKE LOWER(CONCAT('%', :keyword, '%')) OR LOWER(p.description) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    List<Pharmacopee> searchTopByStatutAndKeyword(@Param("statut") StatutPharmacopee statut,
                                                 @Param("keyword") String keyword,
                                                 Pageable pageable);

    /** Liste de l'administration : filtres cumulés, texte cherché sur toutes les fiches. */
    @Query("SELECT p FROM Pharmacopee p " +
            "LEFT JOIN p.utilisateur u " +
            "LEFT JOIN p.localisation l " +
            "WHERE p.statut IN :statuts " +
            "AND (:motif = '%%' " +
            "OR REPLACE(p.telephone, ' ', '') LIKE :motifTelephone ESCAPE '!' " +
            "OR LOWER(p.nom) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR LOWER(CONCAT(u.prenom, ' ', u.nom)) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR LOWER(CONCAT(u.nom, ' ', u.prenom)) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR LOWER(l.region) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR LOWER(l.cercle) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR LOWER(l.commune) LIKE LOWER(:motif) ESCAPE '!' " +
            "OR LOWER(l.localite) LIKE LOWER(:motif) ESCAPE '!')")
    Page<Pharmacopee> rechercher(
            @Param("statuts") Collection<StatutPharmacopee> statuts,
            @Param("motif") String motif,
            @Param("motifTelephone") String motifTelephone,
            Pageable pageable);
}
