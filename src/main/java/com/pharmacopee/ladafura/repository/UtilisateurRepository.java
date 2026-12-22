package com.pharmacopee.ladafura.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.pharmacopee.ladafura.Models.Utilisateur;
import com.pharmacopee.ladafura.enums.Role;
import com.pharmacopee.ladafura.enums.StatutUtilisateur;

@Repository
public interface UtilisateurRepository extends JpaRepository<Utilisateur, Long> {

    Optional<Utilisateur> findByFirebaseUid(String firebaseUid);

    /**
     * E-mail comparé sans tenir compte de la casse (lower). L'unicité correspondante
     * est garantie par l'index
     * uk_utilisateurs_email_lower (V1).
     */
    @Query("select u from Utilisateur u where lower(u.email) = lower(:email)")
    Optional<Utilisateur> findByEmail(@Param("email") String email);

    @Query("select count(u) > 0 from Utilisateur u where lower(u.email) = lower(:email)")
    boolean existsByEmail(@Param("email") String email);

    /** Numéro de connexion normalisé (+223XXXXXXXX), unique. */
    Optional<Utilisateur> findByIdentifiantTelephone(String identifiantTelephone);

    boolean existsByIdentifiantTelephone(String identifiantTelephone);

    /** Le téléphone n'est pas unique : plusieurs comptes peuvent correspondre. */
    List<Utilisateur> findByTelephone(String telephone);

    boolean existsByFirebaseUid(String firebaseUid);

    List<Utilisateur> findByRole(Role role);

    List<Utilisateur> findByStatut(StatutUtilisateur statut);

    Page<Utilisateur> findByRole(Role role, Pageable pageable);

    Page<Utilisateur> findByStatut(StatutUtilisateur statut, Pageable pageable);

    Page<Utilisateur> findByRoleAndStatut(Role role, StatutUtilisateur statut, Pageable pageable);

    long countByRole(Role role);

    long countByStatut(StatutUtilisateur statut);
}
