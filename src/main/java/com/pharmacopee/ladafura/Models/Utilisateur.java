package com.pharmacopee.ladafura.Models;

import java.time.LocalDateTime;

import com.pharmacopee.ladafura.enums.Role;
import com.pharmacopee.ladafura.enums.StatutUtilisateur;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "utilisateurs")
@Inheritance(strategy = InheritanceType.JOINED)
@Getter
@Setter
public class Utilisateur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nom;

    @Column(nullable = false)
    private String prenom;

    /** Facultatif depuis la connexion par téléphone : un vendeur peut ne pas avoir d'adresse e-mail. */
    @Column(unique = true)
    private String email;

    @Column(unique = true, length = 128)
    private String firebaseUid;

    /** Empreinte BCrypt du code secret de connexion. Jamais le code en clair, jamais exposée dans un DTO. */
    private String motDePasse;

    /** Téléphone de contact, libre et non unique (les sources partagent parfois un numéro). */
    private String telephone;

    /**
     * Numéro de connexion normalisé (+223 suivi de 8 chiffres), unique.
     * Distinct du téléphone de contact : seuls les comptes qui se connectent en ont un.
     */
    @Column(unique = true, length = 20)
    private String identifiantTelephone;

    /** Code attribué par un gérant ou un administrateur : à remplacer avant toute autre opération. */
    @Column(nullable = false)
    private boolean codeProvisoire;

    /** Codes erronés consécutifs depuis la dernière connexion réussie. */
    @Column(nullable = false)
    private int echecsConnexion;

    /** Fin du blocage après trop de codes erronés ; null si le compte n'est pas bloqué. */
    private LocalDateTime bloqueJusqua;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatutUtilisateur statut;

    @Column(nullable = false)
    private LocalDateTime dateCreation;

    public Utilisateur() {
        this.statut = StatutUtilisateur.ACTIF;
        this.dateCreation = LocalDateTime.now();
    }

    @PrePersist
    public void prePersist() {
        if (this.dateCreation == null) {
            this.dateCreation = LocalDateTime.now();
        }
        if (this.statut == null) {
            this.statut = StatutUtilisateur.ACTIF;
        }
    }
}
