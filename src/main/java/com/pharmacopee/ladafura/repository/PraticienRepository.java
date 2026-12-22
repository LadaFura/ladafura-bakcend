package com.pharmacopee.ladafura.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.pharmacopee.ladafura.Models.Praticien;

@Repository
public interface PraticienRepository extends JpaRepository<Praticien, Long> {

    /** E-mail comparé sans tenir compte de la casse (lower). */
    @Query("select p from Praticien p where lower(p.email) = lower(:email)")
    Optional<Praticien> findByEmail(@Param("email") String email);

    Optional<Praticien> findByFirebaseUid(String firebaseUid);


}
