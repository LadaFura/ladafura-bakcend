package com.pharmacopee.ladafura.Models;

import org.hibernate.annotations.BatchSize;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.pharmacopee.ladafura.enums.CategorieMaladie;
import com.pharmacopee.ladafura.enums.GraviteMaladie;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "maladies")
@Getter
@Setter
public class Maladie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String nom;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private CategorieMaladie categorie;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private GraviteMaladie gravite;

    /** Signes rapportés, dans l'ordre de saisie. */
    @ElementCollection
    @CollectionTable(name = "maladie_symptomes", joinColumns = @JoinColumn(name = "maladie_id"))
    @OrderColumn(name = "position")
    @Column(name = "symptome", nullable = false)
    @BatchSize(size = 50)
    @JsonIgnore
    private List<String> symptomes;

    @ManyToMany(mappedBy = "maladies")
    @JsonIgnore
    private Set<Plante> plantes;

    public Maladie() {
        this.plantes = new HashSet<>();
        this.symptomes = new ArrayList<>();
    }

    @Builder
    public Maladie(Long id, String nom, String description, CategorieMaladie categorie, GraviteMaladie gravite,
                   List<String> symptomes, Set<Plante> plantes) {
        this.id = id;
        this.nom = nom;
        this.description = description;
        this.categorie = categorie;
        this.gravite = gravite;
        this.symptomes = symptomes != null ? new ArrayList<>(symptomes) : new ArrayList<>();
        this.plantes = plantes != null ? plantes : new HashSet<>();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Maladie maladie = (Maladie) o;
        return id != null && id.equals(maladie.id);
    }

    @Override
    public int hashCode() {
        return id != null ? id.hashCode() : 0;
    }
}
