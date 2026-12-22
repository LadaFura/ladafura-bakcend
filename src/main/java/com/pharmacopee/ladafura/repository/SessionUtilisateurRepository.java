package com.pharmacopee.ladafura.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.pharmacopee.ladafura.Models.SessionUtilisateur;

@Repository
public interface SessionUtilisateurRepository extends JpaRepository<SessionUtilisateur, Long> {

    /** Le compte est chargé avec la session : le filtre de sécurité le lit hors transaction. */
    @Query("select s from SessionUtilisateur s join fetch s.utilisateur where s.jetonHash = :jetonHash")
    Optional<SessionUtilisateur> findAvecUtilisateurByJetonHash(@Param("jetonHash") String jetonHash);

    void deleteByJetonHash(String jetonHash);

    void deleteByUtilisateurId(Long utilisateurId);

    void deleteByUtilisateurIdAndJetonHashNot(Long utilisateurId, String jetonHash);

    void deleteByUtilisateurIdAndDateExpirationBefore(Long utilisateurId, LocalDateTime instant);
}
