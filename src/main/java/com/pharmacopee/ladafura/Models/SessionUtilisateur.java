package com.pharmacopee.ladafura.Models;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Session ouverte par une connexion téléphone + code secret.
 * Seule l'empreinte SHA-256 du jeton est conservée : une lecture de la base ne permet pas de se connecter.
 */
@Entity
@Table(name = "sessions_utilisateur",
    indexes = @Index(name = "idx_sessions_utilisateur_utilisateur", columnList = "utilisateur_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SessionUtilisateur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    @Column(nullable = false, unique = true, length = 64)
    private String jetonHash;

    @Column(nullable = false)
    private LocalDateTime dateCreation;

    /** Repoussée à chaque usage : la session expire après une période sans activité. */
    @Column(nullable = false)
    private LocalDateTime dateExpiration;

    @Column(nullable = false)
    private LocalDateTime dateDernierUsage;
}
