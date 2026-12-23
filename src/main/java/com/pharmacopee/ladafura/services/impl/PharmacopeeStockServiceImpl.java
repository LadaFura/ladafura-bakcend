package com.pharmacopee.ladafura.services.impl;

import java.time.LocalDate;

import com.pharmacopee.ladafura.Models.Lot;
import com.pharmacopee.ladafura.Models.MembrePharmacopee;
import com.pharmacopee.ladafura.Models.MouvementStock;
import com.pharmacopee.ladafura.dto.pharmacopee.stock.LotStockResponse;
import com.pharmacopee.ladafura.dto.pharmacopee.stock.MouvementStockResponse;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.pharmacopee.ladafura.Models.DisponibiliteProduit;
import com.pharmacopee.ladafura.Models.Pharmacopee;
import com.pharmacopee.ladafura.Models.Produit;
import com.pharmacopee.ladafura.dto.pharmacopee.stock.PharmacopeeStockResponse;
import com.pharmacopee.ladafura.dto.pharmacopee.stock.PharmacopeeStockSummaryResponse;
import com.pharmacopee.ladafura.dto.pharmacopee.stock.UpdatePrixRequest;
import com.pharmacopee.ladafura.dto.pharmacopee.stock.UpdateStockCompletRequest;
import com.pharmacopee.ladafura.dto.pharmacopee.stock.UpdateStockRequest;
import com.pharmacopee.ladafura.exceptions.ResourceNotFoundException;
import com.pharmacopee.ladafura.repository.DisponibiliteProduitRepository;
import com.pharmacopee.ladafura.enums.OrigineAction;
import com.pharmacopee.ladafura.enums.TypeActionAudit;
import com.pharmacopee.ladafura.services.interfaces.IJournalAuditService;
import com.pharmacopee.ladafura.services.interfaces.IJournalAuditService.EvenementAudit;
import com.pharmacopee.ladafura.services.interfaces.IPharmacopeeContexteService;
import com.pharmacopee.ladafura.services.interfaces.IPharmacopeeContexteService.ContexteMembre;
import com.pharmacopee.ladafura.services.interfaces.IPharmacopeeMouvementStockService;
import com.pharmacopee.ladafura.services.interfaces.IPharmacopeeStockService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class PharmacopeeStockServiceImpl implements IPharmacopeeStockService {

    private final IPharmacopeeContexteService contexteService;
    private static final String MOTIF_AJUSTEMENT_PAR_DEFAUT = "Ajustement manuel du stock";
    private static final int JOURS_ALERTE_PEREMPTION = 30;

    private final DisponibiliteProduitRepository disponibiliteProduitRepository;
    private final IPharmacopeeMouvementStockService mouvementStockService;
    private final com.pharmacopee.ladafura.repository.MouvementStockRepository mouvementStockRepository;
    private final com.pharmacopee.ladafura.repository.LotRepository lotRepository;
    private final IJournalAuditService journalAuditService;

    @Override
    @Transactional(readOnly = true)
    public Page<PharmacopeeStockResponse> getStocks(Boolean disponible, Boolean enRupture, Pageable pageable) {
        Pharmacopee pharmacopee = contexteService.verifierPermission(IPharmacopeeContexteService.STOCK_CONSULTER).pharmacopee();
        log.info("Consultation paginée des stocks pour la pharmacopée ID {} (disponible={}, enRupture={})",
                pharmacopee.getId(), disponible, enRupture);

        Page<DisponibiliteProduit> page;
        if (enRupture != null) {
            List<Boolean> disponibilites = disponible != null ? List.of(disponible) : List.of(true, false);
            page = enRupture
                    ? disponibiliteProduitRepository.findEnRupture(pharmacopee.getId(), disponibilites, pageable)
                    : disponibiliteProduitRepository.findEnStock(pharmacopee.getId(), disponibilites, pageable);
        } else if (disponible != null) {
            page = disponibiliteProduitRepository.findByPharmacopeeIdAndDisponible(pharmacopee.getId(), disponible, pageable);
        } else {
            page = disponibiliteProduitRepository.findByPharmacopeeId(pharmacopee.getId(), pageable);
        }

        return page.map(this::mapToResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public PharmacopeeStockSummaryResponse getSummary() {
        Pharmacopee pharmacopee = contexteService.verifierPermission(IPharmacopeeContexteService.STOCK_CONSULTER).pharmacopee();
        List<DisponibiliteProduit> list = disponibiliteProduitRepository.findByPharmacopeeId(pharmacopee.getId());

        int totalReferences = list.size();
        int totalEnStock = (int) list.stream()
                .filter(d -> d.getQuantiteStock() != null && d.getQuantiteStock() > 0)
                .count();
        int totalRupture = (int) list.stream()
                .filter(d -> d.getQuantiteStock() == null || d.getQuantiteStock() <= 0)
                .count();
        int totalActifsVente = (int) list.stream()
                .filter(d -> Boolean.TRUE.equals(d.getDisponible()))
                .count();
        int totalDesactives = totalReferences - totalActifsVente;

        double valeurTotaleStock = list.stream().mapToDouble(d -> {
            double prixEffectif = (d.getPrix() != null)
                    ? d.getPrix()
                    : ((d.getProduit() != null && d.getProduit().getPrix() != null) ? d.getProduit().getPrix() : 0.0);
            int qte = (d.getQuantiteStock() != null) ? d.getQuantiteStock() : 0;
            return prixEffectif * qte;
        }).sum();

        log.info("Synthèse inventaire calculée pour la pharmacopée ID {}: {} références, {} en stock, valeur: {} FCFA",
                pharmacopee.getId(), totalReferences, totalEnStock, valeurTotaleStock);

        return PharmacopeeStockSummaryResponse.builder()
                .totalReferences(totalReferences)
                .totalEnStock(totalEnStock)
                .totalRupture(totalRupture)
                .totalActifsVente(totalActifsVente)
                .totalDesactives(totalDesactives)
                .valeurTotaleStock(valeurTotaleStock)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PharmacopeeStockResponse getStockByProduit(Long produitId) {
        Pharmacopee pharmacopee = contexteService.verifierPermission(IPharmacopeeContexteService.STOCK_CONSULTER).pharmacopee();

        DisponibiliteProduit dispo = disponibiliteProduitRepository
                .findByPharmacopeeIdAndProduitId(pharmacopee.getId(), produitId)
                .orElseThrow(() -> new ResourceNotFoundException("DisponibiliteProduit", "produitId", produitId));

        return mapToResponse(dispo);
    }

    @Override
    public PharmacopeeStockResponse updateQuantiteStock(Long produitId, UpdateStockRequest request) {
        ContexteMembre contexte = contexteService.verifierOperationCommerciale(IPharmacopeeContexteService.STOCK_AJUSTER);
        DisponibiliteProduit dispo = chargerFiche(contexte.pharmacopee().getId(), produitId);
        DisponibiliteProduit saved = ajusterQuantite(contexte, dispo, request.getQuantiteStock(), request.getMotif());
        return mapToResponse(saved);
    }

    @Override
    public DisponibiliteProduit ajusterQuantite(ContexteMembre contexte, DisponibiliteProduit fiche, int nouvelleQuantite, String motif) {
        int ancienneQuantite = fiche.getQuantiteStock() != null ? fiche.getQuantiteStock() : 0;
        String motifRetenu = (motif != null && !motif.isBlank()) ? motif.trim() : MOTIF_AJUSTEMENT_PAR_DEFAUT;
        boolean modifie = !mouvementStockService.ajuster(contexte.pharmacopee().getId(), fiche.getId(), nouvelleQuantite, motifRetenu, contexte.membre()).isEmpty();
        fiche.setDateMiseAJour(LocalDateTime.now());
        if (modifie) {
            journalAuditService.tracer(EvenementAudit.builder()
                    .action(TypeActionAudit.STOCK_AJUSTE)
                    .origine(OrigineAction.PHARMACOPEE)
                    .pharmacopee(contexte.pharmacopee())
                    .utilisateur(contexte.membre().getUtilisateur())
                    .typeEntite("DisponibiliteProduit")
                    .entiteId(fiche.getId())
                    .ancienneValeur(String.valueOf(ancienneQuantite))
                    .nouvelleValeur(String.valueOf(nouvelleQuantite))
                    .description(motifRetenu)
                    .build());
        }
        return fiche;
    }

    private DisponibiliteProduit chargerFiche(Long pharmacopeeId, Long produitId) {
        return disponibiliteProduitRepository.findByPharmacopeeIdAndProduitId(pharmacopeeId, produitId)
                .orElseThrow(() -> new ResourceNotFoundException("DisponibiliteProduit", "produitId", produitId));
    }

    @Override
    public PharmacopeeStockResponse updatePrix(Long produitId, UpdatePrixRequest request) {
        Pharmacopee pharmacopee = contexteService.verifierOperationCommerciale(IPharmacopeeContexteService.PRODUITS_GERER).pharmacopee();

        DisponibiliteProduit dispo = disponibiliteProduitRepository
                .findByPharmacopeeIdAndProduitId(pharmacopee.getId(), produitId)
                .orElseThrow(() -> new ResourceNotFoundException("DisponibiliteProduit", "produitId", produitId));

        dispo.setPrix(request.getPrix());
        dispo.setDateMiseAJour(LocalDateTime.now());

        DisponibiliteProduit saved = disponibiliteProduitRepository.save(dispo);
        log.info("Tarification du produit ID {} mise à jour (prix: {}) pour pharmacopée ID {}",
                produitId, request.getPrix(), pharmacopee.getId());

        return mapToResponse(saved);
    }

    @Override
    public PharmacopeeStockResponse toggleDisponibilite(Long produitId) {
        Pharmacopee pharmacopee = contexteService.verifierOperationCommerciale(IPharmacopeeContexteService.PRODUITS_GERER).pharmacopee();

        DisponibiliteProduit dispo = disponibiliteProduitRepository
                .findByPharmacopeeIdAndProduitId(pharmacopee.getId(), produitId)
                .orElseThrow(() -> new ResourceNotFoundException("DisponibiliteProduit", "produitId", produitId));

        boolean nouveauStatut = !Boolean.TRUE.equals(dispo.getDisponible());
        dispo.setDisponible(nouveauStatut);
        dispo.setDateMiseAJour(LocalDateTime.now());

        DisponibiliteProduit saved = disponibiliteProduitRepository.save(dispo);
        log.info("Bascule de disponibilité pour le produit ID {}: désormais {} pour pharmacopée ID {}",
                produitId, nouveauStatut, pharmacopee.getId());

        return mapToResponse(saved);
    }

    @Override
    public PharmacopeeStockResponse updateStockComplet(Long produitId, UpdateStockCompletRequest request) {
        boolean modifieQuantite = request.getQuantiteStock() != null;
        boolean modifieVente = request.getPrix() != null || request.getDisponible() != null;
        ContexteMembre contexte = contexteService.verifierOperationCommerciale(
                modifieVente ? IPharmacopeeContexteService.PRODUITS_GERER : IPharmacopeeContexteService.STOCK_AJUSTER);
        if (modifieVente && modifieQuantite) {
            contexteService.verifierPermission(IPharmacopeeContexteService.STOCK_AJUSTER);
        }
        DisponibiliteProduit dispo = chargerFiche(contexte.pharmacopee().getId(), produitId);

        if (modifieQuantite) {
            ajusterQuantite(contexte, dispo, request.getQuantiteStock(), request.getMotif());
        }
        if (request.getPrix() != null) {
            dispo.setPrix(request.getPrix());
        }
        if (request.getDisponible() != null) {
            dispo.setDisponible(request.getDisponible());
        }
        dispo.setDateMiseAJour(LocalDateTime.now());

        DisponibiliteProduit saved = disponibiliteProduitRepository.save(dispo);
        log.info("Mise à jour complète du stock/prix pour le produit ID {} dans pharmacopée ID {}",
                produitId, contexte.pharmacopee().getId());

        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<MouvementStockResponse> getMouvements(Pageable pageable) {
        Long pharmacopeeId = contexteService.verifierPermission(IPharmacopeeContexteService.STOCK_CONSULTER).pharmacopee().getId();
        return mouvementStockRepository.findByPharmacopeeIdOrderByDateMouvementDesc(pharmacopeeId, pageable).map(this::versMouvement);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<LotStockResponse> getLots(Pageable pageable) {
        Long pharmacopeeId = contexteService.verifierPermission(IPharmacopeeContexteService.STOCK_CONSULTER).pharmacopee().getId();
        return lotRepository.findLotsEnStock(pharmacopeeId, pageable).map(this::versLot);
    }

    private MouvementStockResponse versMouvement(MouvementStock mouvement) {
        Produit produit = mouvement.getDisponibiliteProduit().getProduit();
        MembrePharmacopee auteur = mouvement.getEffectuePar();
        return MouvementStockResponse.builder()
                .id(mouvement.getId())
                .dateMouvement(mouvement.getDateMouvement())
                .type(mouvement.getType())
                .produitId(produit.getId())
                .produitNom(produit.getNom())
                .quantite(mouvement.getQuantite())
                .stockAvant(mouvement.getStockAvant())
                .stockApres(mouvement.getStockApres())
                .numeroLot(mouvement.getLot() != null ? mouvement.getLot().getNumeroLot() : null)
                .motif(mouvement.getMotif())
                .auteur(auteur != null ? auteur.getUtilisateur().getPrenom() + " " + auteur.getUtilisateur().getNom() : null)
                .build();
    }

    private LotStockResponse versLot(Lot lot) {
        Produit produit = lot.getDisponibiliteProduit().getProduit();
        LocalDate aujourdhui = LocalDate.now();
        LocalDate peremption = lot.getDatePeremption();
        boolean perime = peremption != null && peremption.isBefore(aujourdhui);
        return LotStockResponse.builder()
                .id(lot.getId())
                .produitId(produit.getId())
                .produitNom(produit.getNom())
                .numeroLot(lot.getNumeroLot())
                .datePeremption(peremption)
                .quantiteInitiale(lot.getQuantiteInitiale())
                .quantiteRestante(lot.getQuantiteRestante())
                .dateReception(lot.getDateReception())
                .perime(perime)
                .prochePeremption(!perime && peremption != null && !peremption.isAfter(aujourdhui.plusDays(JOURS_ALERTE_PEREMPTION)))
                .build();
    }

    private PharmacopeeStockResponse mapToResponse(DisponibiliteProduit dispo) {
        Produit p = dispo.getProduit();
        String nom = (p != null) ? p.getNom() : null;
        String forme = (p != null) ? p.getForme() : null;
        double prixNational = (p != null && p.getPrix() != null) ? p.getPrix() : 0.0;
        Double prixSpecifique = dispo.getPrix();
        double prixVente = (prixSpecifique != null) ? prixSpecifique : prixNational;
        boolean prixPersonnalise = (prixSpecifique != null);
        int quantite = (dispo.getQuantiteStock() != null) ? dispo.getQuantiteStock() : 0;
        boolean enRupture = (quantite <= 0);

        return PharmacopeeStockResponse.builder()
                .disponibiliteId(dispo.getId())
                .produitId(p != null ? p.getId() : null)
                .nomProduit(nom)
                .forme(forme)
                .photoUrl(p != null ? p.getPhotoUrl() : null)
                .prixNational(prixNational)
                .prixVente(prixVente)
                .prixPersonnalise(prixPersonnalise)
                .quantiteStock(quantite)
                .disponible(dispo.getDisponible())
                .enRupture(enRupture)
                .dateMiseAJour(dispo.getDateMiseAJour())
                .build();
    }
}
