-- =============================================================================
-- V4 : Schéma SaaS (abonnements, fournisseurs, achats, stock, ventes, caisses, audit)
-- =============================================================================
-- Objet     : créer les tables des entités SaaS et compléter des tables existantes.
--             Modèle : docs/architecture/plantuml/*.puml.
-- Dialecte  : PostgreSQL (réécriture du 2026-12-22 ; version MySQL dans l'historique Git).
-- Tables modifiées : disponibilites_produits (contrainte UNIQUE),
--                    membres_pharmacopee (3 colonnes, unicité du propriétaire),
--                    paiements (3 colonnes facultatives pour le Mobile Money déclaré),
--                    utilisateurs (connexion par téléphone : e-mail facultatif, 4 colonnes).
-- Table ajoutée ensuite : sessions_utilisateur (sessions de connexion téléphone + code secret).
-- Données   : seules les pharmacopées à plusieurs propriétaires sont modifiées
--             (les propriétaires en trop deviennent de simples membres ; aucune suppression).
--
-- Règles d'unicité conditionnelles : sur MySQL, elles passaient par des colonnes
-- générées (pharmacopee_en_vigueur, pharmacopee_programme, caisse_ouverte,
-- pharmacopee_proprietaire). PostgreSQL sait les exprimer directement par des index
-- UNIQUE partiels (mêmes noms : uk_abonnement_en_vigueur, uk_abonnement_programme,
-- uk_session_caisse_ouverte, uk_membre_proprietaire) ; ces colonnes n'existent plus.
--
-- Transaction : le DDL PostgreSQL est transactionnel, Flyway exécute ce script en une
-- seule transaction. Un échec (par exemple un doublon pharmacopée/produit) n'applique rien.
--
-- PRÉREQUIS sur une base contenant déjà des données : aucun doublon (pharmacopée, produit).
--   SELECT pharmacopee_id, produit_id, COUNT(*) FROM disponibilites_produits
--   GROUP BY pharmacopee_id, produit_id HAVING COUNT(*) > 1;
--
-- Réversibilité (base de développement uniquement) : DROP des tables créées ici, puis
--   ALTER TABLE disponibilites_produits DROP CONSTRAINT uk_disponibilite_pharmacopee_produit;
--   DROP INDEX uk_membre_proprietaire;
--   ALTER TABLE membres_pharmacopee DROP COLUMN motif_suspension,
--     DROP COLUMN date_depart, DROP COLUMN date_expiration_invitation;
--   ALTER TABLE paiements DROP COLUMN caisse_id, DROP COLUMN telephone_emetteur, DROP COLUMN motif_rejet;
-- La normalisation des propriétaires (section 2) n'est pas réversible automatiquement.
-- Connexion par téléphone (dernière section) : DROP TABLE sessions_utilisateur; puis
--   ALTER TABLE utilisateurs DROP CONSTRAINT uk_utilisateurs_identifiant_telephone,
--     DROP COLUMN identifiant_telephone, DROP COLUMN code_provisoire,
--     DROP COLUMN echecs_connexion, DROP COLUMN bloque_jusqua;
--   Le retour de l'e-mail en NOT NULL exige d'abord qu'aucun compte n'en soit dépourvu.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. Unicité (pharmacopée, produit)
-- -----------------------------------------------------------------------------

ALTER TABLE disponibilites_produits
  ADD CONSTRAINT uk_disponibilite_pharmacopee_produit UNIQUE (pharmacopee_id, produit_id);

-- -----------------------------------------------------------------------------
-- 2. Un seul propriétaire par pharmacopée : on garde celui déclaré sur la
--    pharmacopée, sinon le plus ancien membre. Le rôle est ajusté dans V5.
-- -----------------------------------------------------------------------------

UPDATE membres_pharmacopee m
SET est_proprietaire = FALSE,
    poste = 'Collaborateur'
FROM (
    SELECT m2.pharmacopee_id,
           COALESCE(MIN(CASE WHEN m2.utilisateur_id = ph.utilisateur_id THEN m2.id END), MIN(m2.id)) AS membre_conserve
    FROM membres_pharmacopee m2
    JOIN pharmacopees ph ON ph.id = m2.pharmacopee_id
    WHERE m2.est_proprietaire
    GROUP BY m2.pharmacopee_id
) g
WHERE g.pharmacopee_id = m.pharmacopee_id
  AND m.est_proprietaire
  AND m.id <> g.membre_conserve;

-- -----------------------------------------------------------------------------
-- 3. Membres : invitation, départ, motif de suspension, propriétaire unique
-- -----------------------------------------------------------------------------

ALTER TABLE membres_pharmacopee
  ADD COLUMN IF NOT EXISTS date_expiration_invitation timestamp(6),
  ADD COLUMN IF NOT EXISTS date_depart timestamp(6),
  ADD COLUMN IF NOT EXISTS motif_suspension varchar(30),
  ADD CONSTRAINT ck_membres_pharmacopee_motif_suspension CHECK (motif_suspension IN ('DECISION_GERANT','DECISION_ADMIN','QUOTA_ABONNEMENT'));

-- Au plus un propriétaire par pharmacopée (index UNIQUE partiel).
CREATE UNIQUE INDEX IF NOT EXISTS uk_membre_proprietaire
  ON membres_pharmacopee (pharmacopee_id) WHERE est_proprietaire;

-- -----------------------------------------------------------------------------
-- 4. Plateforme et catalogue des offres
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS parametres_plateforme (
  date_modification timestamp(6) NOT NULL,
  id                bigint GENERATED BY DEFAULT AS IDENTITY,
  modifie_par_id    bigint,
  code              varchar(100) NOT NULL,
  description       text,
  valeur            varchar(255) NOT NULL,
  type_valeur       varchar(20) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk8t2uic0xxepn7buwq2y8dutb4 UNIQUE (code),
  CONSTRAINT ck_parametres_plateforme_type_valeur CHECK (type_valeur IN ('ENTIER','DECIMAL','TEXTE','BOOLEEN')),
  CONSTRAINT fkhb2des9avpiff9j6nsx8fac6y FOREIGN KEY (modifie_par_id) REFERENCES utilisateurs (id)
);
CREATE INDEX IF NOT EXISTS idx_parametres_plateforme_modifie_par_id ON parametres_plateforme (modifie_par_id);

CREATE TABLE IF NOT EXISTS offres_abonnement (
  actif             boolean NOT NULL,
  devise            varchar(3) NOT NULL,
  duree_mois        integer,
  jours_grace       integer NOT NULL,
  prix              numeric(15,2) NOT NULL,
  date_creation     timestamp(6) NOT NULL,
  date_modification timestamp(6),
  id                bigint GENERATED BY DEFAULT AS IDENTITY,
  code              varchar(50) NOT NULL,
  description       text,
  nom               varchar(255) NOT NULL,
  type_offre        varchar(30) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ukpfh77a5lu9d3faoltb855hgej UNIQUE (code),
  CONSTRAINT ck_offres_abonnement_type_offre CHECK (type_offre IN ('GRATUITE','MENSUELLE','SEMESTRIELLE','ANNUELLE','CONTRAT_PERSONNALISE'))
);

CREATE TABLE IF NOT EXISTS limites_offre (
  id          bigint GENERATED BY DEFAULT AS IDENTITY,
  code_limite varchar(50) NOT NULL,
  description text,
  nom         varchar(255) NOT NULL,
  mode_calcul varchar(20) NOT NULL,
  periodicite varchar(20) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uklnawootqphd0gg5p9t3s49p2l UNIQUE (code_limite),
  CONSTRAINT ck_limites_offre_mode_calcul CHECK (mode_calcul IN ('COMPTAGE','COMPTEUR')),
  CONSTRAINT ck_limites_offre_periodicite CHECK (periodicite IN ('AUCUNE','MENSUELLE'))
);

CREATE TABLE IF NOT EXISTS configurations_limites_offre (
  illimite            boolean NOT NULL,
  valeur_maximale     integer,
  id                  bigint GENERATED BY DEFAULT AS IDENTITY,
  limite_offre_id     bigint NOT NULL,
  offre_abonnement_id bigint NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_configuration_offre_limite UNIQUE (offre_abonnement_id, limite_offre_id),
  CONSTRAINT fkmwb7rn5ws9bt9ldpcgpadpycn FOREIGN KEY (limite_offre_id) REFERENCES limites_offre (id),
  CONSTRAINT fkn3qafgcncol0nl6tnmnjqdvnf FOREIGN KEY (offre_abonnement_id) REFERENCES offres_abonnement (id)
);
CREATE INDEX IF NOT EXISTS idx_configurations_limites_offre_limite_offre_id ON configurations_limites_offre (limite_offre_id);

-- -----------------------------------------------------------------------------
-- 5. Souscriptions et facturation
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS demandes_contrat (
  duree_souhaitee_mois integer,
  date_demande         timestamp(6) NOT NULL,
  date_traitement      timestamp(6),
  demandeur_id         bigint,
  id                   bigint GENERATED BY DEFAULT AS IDENTITY,
  pharmacopee_id       bigint,
  traite_par_id        bigint,
  telephone            varchar(30) NOT NULL,
  description_besoin   text NOT NULL,
  email                varchar(255),
  nom_contact          varchar(255) NOT NULL,
  observation          text,
  statut               varchar(20) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_demandes_contrat_statut CHECK (statut IN ('NOUVELLE','EN_COURS','ACCEPTEE','REFUSEE','CLOTUREE')),
  CONSTRAINT fkb8ccxyw6dddtml28dqf7mv4up FOREIGN KEY (demandeur_id) REFERENCES utilisateurs (id),
  CONSTRAINT fkjtyxi1m0cx2hdfrlqg10imxjh FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id),
  CONSTRAINT fkac5go87lapj6itk83u2twelww FOREIGN KEY (traite_par_id) REFERENCES utilisateurs (id)
);
CREATE INDEX IF NOT EXISTS idx_demandes_contrat_statut ON demandes_contrat (statut);
CREATE INDEX IF NOT EXISTS idx_demandes_contrat_demandeur_id ON demandes_contrat (demandeur_id);
CREATE INDEX IF NOT EXISTS idx_demandes_contrat_pharmacopee_id ON demandes_contrat (pharmacopee_id);
CREATE INDEX IF NOT EXISTS idx_demandes_contrat_traite_par_id ON demandes_contrat (traite_par_id);

CREATE TABLE IF NOT EXISTS abonnements (
  devise_souscrite                 varchar(3) NOT NULL,
  duree_mois_souscrite             integer,
  jours_grace_souscrits            integer NOT NULL,
  prix_souscrit                    numeric(15,2) NOT NULL,
  renouvellement_automatique       boolean NOT NULL,
  abonnement_precedent_id          bigint,
  cree_par_admin_id                bigint,
  date_annulation                  timestamp(6),
  date_consentement_renouvellement timestamp(6),
  date_creation                    timestamp(6) NOT NULL,
  date_debut                       timestamp(6),
  date_fin                         timestamp(6),
  date_fin_grace                   timestamp(6),
  date_miseajour                   timestamp(6),
  date_renouvellement              timestamp(6),
  date_souscription                timestamp(6) NOT NULL,
  demande_contrat_id               bigint,
  id                               bigint GENERATED BY DEFAULT AS IDENTITY,
  offre_abonnement_id              bigint NOT NULL,
  pharmacopee_id                   bigint NOT NULL,
  souscrit_par_id                  bigint,
  code_offre_souscrite             varchar(50) NOT NULL,
  motif_annulation                 varchar(500),
  nom_offre_souscrite              varchar(255) NOT NULL,
  statut                           varchar(30) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ukm2ude6s046jjc6rkiqfposwdg UNIQUE (demande_contrat_id),
  CONSTRAINT ck_abonnements_statut CHECK (statut IN ('ACTIF','EN_ATTENTE_PAIEMENT','PROGRAMME','EN_GRACE','EXPIRE','SUSPENDU','ANNULE')),
  CONSTRAINT fknb3hfiluqghe7f3gyurc2tqi7 FOREIGN KEY (abonnement_precedent_id) REFERENCES abonnements (id),
  CONSTRAINT fkctix95pt0d7y671my4fupq4yl FOREIGN KEY (cree_par_admin_id) REFERENCES utilisateurs (id),
  CONSTRAINT fkfdtws7duwfmt2euj93pj3esje FOREIGN KEY (demande_contrat_id) REFERENCES demandes_contrat (id),
  CONSTRAINT fkn363xkd98ltkoa35dxureadfq FOREIGN KEY (offre_abonnement_id) REFERENCES offres_abonnement (id),
  CONSTRAINT fk71mtlakc9pdqesu6y3w5xjiyf FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id),
  CONSTRAINT fk1xe27vjd2wpn9h3i6ww8pj083 FOREIGN KEY (souscrit_par_id) REFERENCES membres_pharmacopee (id)
);
CREATE INDEX IF NOT EXISTS idx_abonnements_pharmacopee_statut ON abonnements (pharmacopee_id, statut);
CREATE INDEX IF NOT EXISTS idx_abonnements_statut_date_fin ON abonnements (statut, date_fin);
CREATE INDEX IF NOT EXISTS idx_abonnements_abonnement_precedent_id ON abonnements (abonnement_precedent_id);
CREATE INDEX IF NOT EXISTS idx_abonnements_cree_par_admin_id ON abonnements (cree_par_admin_id);
CREATE INDEX IF NOT EXISTS idx_abonnements_offre_abonnement_id ON abonnements (offre_abonnement_id);
CREATE INDEX IF NOT EXISTS idx_abonnements_souscrit_par_id ON abonnements (souscrit_par_id);

-- Au plus un abonnement en vigueur (ACTIF ou EN_GRACE) et un abonnement programmé
-- par pharmacopée ; l'historique (EXPIRE, ANNULE...) reste illimité.
CREATE UNIQUE INDEX IF NOT EXISTS uk_abonnement_en_vigueur
  ON abonnements (pharmacopee_id) WHERE statut IN ('ACTIF', 'EN_GRACE');
CREATE UNIQUE INDEX IF NOT EXISTS uk_abonnement_programme
  ON abonnements (pharmacopee_id) WHERE statut = 'PROGRAMME';

CREATE TABLE IF NOT EXISTS limites_abonnement (
  illimite        boolean NOT NULL,
  valeur_maximale integer,
  abonnement_id   bigint NOT NULL,
  id              bigint GENERATED BY DEFAULT AS IDENTITY,
  limite_offre_id bigint NOT NULL,
  code_limite     varchar(50) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_limite_abonnement UNIQUE (abonnement_id, limite_offre_id),
  CONSTRAINT fk38co2g9ajnvh1aa767f6m0rhi FOREIGN KEY (abonnement_id) REFERENCES abonnements (id),
  CONSTRAINT fklfo8o66cptye1v1smdj2mq5tf FOREIGN KEY (limite_offre_id) REFERENCES limites_offre (id)
);
CREATE INDEX IF NOT EXISTS idx_limites_abonnement_limite_offre_id ON limites_abonnement (limite_offre_id);

CREATE TABLE IF NOT EXISTS utilisations_limite (
  periode_debut           date NOT NULL,
  periode_fin             date NOT NULL,
  valeur_utilisee         integer NOT NULL,
  date_derniere_miseajour timestamp(6) NOT NULL,
  id                      bigint GENERATED BY DEFAULT AS IDENTITY,
  limite_abonnement_id    bigint NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_utilisation_limite_periode UNIQUE (limite_abonnement_id, periode_debut),
  CONSTRAINT fko69h6vrli4f1qoionimsmoa21 FOREIGN KEY (limite_abonnement_id) REFERENCES limites_abonnement (id)
);

CREATE TABLE IF NOT EXISTS historiques_abonnement (
  abonnement_id   bigint NOT NULL,
  acteur_id       bigint,
  date_evenement  timestamp(6) NOT NULL,
  id              bigint GENERATED BY DEFAULT AS IDENTITY,
  ancienne_valeur varchar(255),
  description     text,
  nouvelle_valeur varchar(255),
  type_evenement  varchar(30) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_historiques_abonnement_type_evenement CHECK (type_evenement IN ('SOUSCRIPTION','ACTIVATION','PROGRAMMATION','RENOUVELLEMENT','CHANGEMENT_OFFRE','PASSAGE_GRACE','EXPIRATION','RETOUR_GRATUIT','SUSPENSION','REACTIVATION','ANNULATION','PAIEMENT_DECLARE','PAIEMENT_CONFIRME','PAIEMENT_REJETE','FACTURE_EMISE')),
  CONSTRAINT fki0d65i1kg00u0w5fha0ra8mev FOREIGN KEY (abonnement_id) REFERENCES abonnements (id),
  CONSTRAINT fk5qr5f7xc2mwg5kusfato6wxmb FOREIGN KEY (acteur_id) REFERENCES utilisateurs (id)
);
CREATE INDEX IF NOT EXISTS idx_historiques_abonnement_date ON historiques_abonnement (abonnement_id, date_evenement);
CREATE INDEX IF NOT EXISTS idx_historiques_abonnement_acteur_id ON historiques_abonnement (acteur_id);

CREATE TABLE IF NOT EXISTS paiements_abonnement (
  devise                varchar(3) NOT NULL,
  montant               numeric(15,2) NOT NULL,
  abonnement_id         bigint NOT NULL,
  date_creation         timestamp(6) NOT NULL,
  date_paiement         timestamp(6) NOT NULL,
  date_validation       timestamp(6),
  declare_par_id        bigint,
  id                    bigint GENERATED BY DEFAULT AS IDENTITY,
  valide_par_id         bigint,
  reference             varchar(50) NOT NULL,
  reference_transaction varchar(100),
  contact_nom           varchar(150),
  contact_telephone     varchar(30),
  motif_rejet           varchar(500),
  observation           text,
  mode_paiement         varchar(20) NOT NULL,
  statut                varchar(20) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ukkj8iyqeqtj284kqlv6vkqfyxp UNIQUE (reference),
  CONSTRAINT ck_paiements_abonnement_mode_paiement CHECK (mode_paiement IN ('ORANGE_MONEY','WAVE','VIREMENT','ESPECES','AUTRE')),
  CONSTRAINT ck_paiements_abonnement_statut CHECK (statut IN ('EN_ATTENTE','REUSSI','ECHOUE','ANNULE')),
  CONSTRAINT fkrixswrxme9g8ypr2wihiqvfnp FOREIGN KEY (abonnement_id) REFERENCES abonnements (id),
  CONSTRAINT fkda4hkyo9qb3pwl798ishrtqbq FOREIGN KEY (declare_par_id) REFERENCES membres_pharmacopee (id),
  CONSTRAINT fkpk96c3ubaogr2t6820g4k5no3 FOREIGN KEY (valide_par_id) REFERENCES utilisateurs (id)
);
CREATE INDEX IF NOT EXISTS idx_paiements_abonnement_statut ON paiements_abonnement (statut);
CREATE INDEX IF NOT EXISTS idx_paiements_abonnement_transaction ON paiements_abonnement (mode_paiement, reference_transaction);
CREATE INDEX IF NOT EXISTS idx_paiements_abonnement_abonnement ON paiements_abonnement (abonnement_id);
CREATE INDEX IF NOT EXISTS idx_paiements_abonnement_declare_par_id ON paiements_abonnement (declare_par_id);
CREATE INDEX IF NOT EXISTS idx_paiements_abonnement_valide_par_id ON paiements_abonnement (valide_par_id);

CREATE TABLE IF NOT EXISTS factures_abonnement (
  devise                 varchar(3) NOT NULL,
  montant_ht             numeric(15,2) NOT NULL,
  montant_taxe           numeric(15,2) NOT NULL,
  montant_ttc            numeric(15,2) NOT NULL,
  taux_taxe              numeric(5,2) NOT NULL,
  abonnement_id          bigint NOT NULL,
  date_emission          timestamp(6) NOT NULL,
  id                     bigint GENERATED BY DEFAULT AS IDENTITY,
  paiement_abonnement_id bigint,
  numero_facture         varchar(30) NOT NULL,
  statut                 varchar(20) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ukjx2av8i3kstm3auoo0pq48wha UNIQUE (paiement_abonnement_id),
  CONSTRAINT ukpn7ahef6tjoc8sqgvb4ijok4j UNIQUE (numero_facture),
  CONSTRAINT ck_factures_abonnement_statut CHECK (statut IN ('EMISE','PAYEE','ANNULEE')),
  CONSTRAINT fkoln6fkjltyd9s21u0byqidrrr FOREIGN KEY (abonnement_id) REFERENCES abonnements (id),
  CONSTRAINT fkhjf6dpet4c23r9yreeknnmams FOREIGN KEY (paiement_abonnement_id) REFERENCES paiements_abonnement (id)
);
CREATE INDEX IF NOT EXISTS idx_factures_abonnement_abonnement_id ON factures_abonnement (abonnement_id);

-- -----------------------------------------------------------------------------
-- 6. Fournisseurs et achats
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS fournisseurs (
  date_creation     timestamp(6) NOT NULL,
  date_modification timestamp(6),
  id                bigint GENERATED BY DEFAULT AS IDENTITY,
  pharmacopee_id    bigint NOT NULL,
  telephone         varchar(30),
  adresse           varchar(255),
  description       text,
  email             varchar(255),
  nom               varchar(255) NOT NULL,
  statut            varchar(20) NOT NULL,
  type_fournisseur  varchar(30) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_fournisseurs_statut CHECK (statut IN ('ACTIF','INACTIF')),
  CONSTRAINT ck_fournisseurs_type_fournisseur CHECK (type_fournisseur IN ('GROSSISTE','PRODUCTEUR','CUEILLEUR','TRADIPRATICIEN','COOPERATIVE','AUTRE')),
  CONSTRAINT fkqr9hfdhd3lv0d2h795ksibr4k FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id)
);
CREATE INDEX IF NOT EXISTS idx_fournisseurs_pharmacopee_statut ON fournisseurs (pharmacopee_id, statut);

CREATE TABLE IF NOT EXISTS fournisseurs_produits (
  delai_approvisionnement integer,
  disponible              boolean NOT NULL,
  prix_indicatif          numeric(15,2),
  fournisseur_id          bigint NOT NULL,
  id                      bigint GENERATED BY DEFAULT AS IDENTITY,
  produit_id              bigint NOT NULL,
  reference_fournisseur   varchar(100),
  observation             text,
  PRIMARY KEY (id),
  CONSTRAINT uk_fournisseur_produit UNIQUE (fournisseur_id, produit_id),
  CONSTRAINT fk6i8cg8qrjnpefxcf1wiy987by FOREIGN KEY (fournisseur_id) REFERENCES fournisseurs (id),
  CONSTRAINT fk75u4f6i4b3k0p0p2pbjkd5dhh FOREIGN KEY (produit_id) REFERENCES produits (id)
);
CREATE INDEX IF NOT EXISTS idx_fournisseurs_produits_produit_id ON fournisseurs_produits (produit_id);

CREATE TABLE IF NOT EXISTS achats (
  montant_remise    numeric(15,2) NOT NULL,
  montant_total     numeric(15,2) NOT NULL,
  annule_par_id     bigint,
  date_achat        timestamp(6) NOT NULL,
  date_annulation   timestamp(6),
  date_creation     timestamp(6) NOT NULL,
  date_modification timestamp(6),
  date_validation   timestamp(6),
  enregistre_par_id bigint NOT NULL,
  fournisseur_id    bigint,
  id                bigint GENERATED BY DEFAULT AS IDENTITY,
  pharmacopee_id    bigint NOT NULL,
  valide_par_id     bigint,
  numero_achat      varchar(30) NOT NULL,
  motif_annulation  varchar(500),
  observation       text,
  statut            varchar(20) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_achat_pharmacopee_numero UNIQUE (pharmacopee_id, numero_achat),
  CONSTRAINT ck_achats_statut CHECK (statut IN ('BROUILLON','VALIDE','ANNULE')),
  CONSTRAINT fkjgvwqaq2qcny845pfdt8b9p5t FOREIGN KEY (annule_par_id) REFERENCES membres_pharmacopee (id),
  CONSTRAINT fkpef6j5ywioqiafdmgqipb9fsw FOREIGN KEY (enregistre_par_id) REFERENCES membres_pharmacopee (id),
  CONSTRAINT fkjphgx9cvysvktboojy9ta7tu6 FOREIGN KEY (fournisseur_id) REFERENCES fournisseurs (id),
  CONSTRAINT fkop5k81b9kg4sv8ppk6oh87x75 FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id),
  CONSTRAINT fk5cm2x3d6hlca54me9v6i6dplh FOREIGN KEY (valide_par_id) REFERENCES membres_pharmacopee (id)
);
CREATE INDEX IF NOT EXISTS idx_achats_pharmacopee_statut_date ON achats (pharmacopee_id, statut, date_achat);
CREATE INDEX IF NOT EXISTS idx_achats_fournisseur ON achats (fournisseur_id);
CREATE INDEX IF NOT EXISTS idx_achats_annule_par_id ON achats (annule_par_id);
CREATE INDEX IF NOT EXISTS idx_achats_enregistre_par_id ON achats (enregistre_par_id);
CREATE INDEX IF NOT EXISTS idx_achats_valide_par_id ON achats (valide_par_id);

CREATE TABLE IF NOT EXISTS lignes_achat (
  date_peremption date,
  prix_unitaire   numeric(15,2) NOT NULL,
  quantite        integer NOT NULL,
  remise          numeric(15,2) NOT NULL,
  sous_total      numeric(15,2) NOT NULL,
  achat_id        bigint NOT NULL,
  id              bigint GENERATED BY DEFAULT AS IDENTITY,
  produit_id      bigint NOT NULL,
  numero_lot      varchar(50),
  PRIMARY KEY (id),
  CONSTRAINT fkrwmlps9nc9jnayy046ua0ur1w FOREIGN KEY (achat_id) REFERENCES achats (id),
  CONSTRAINT fkrn6syx807j5uj9f6dwsv2w3in FOREIGN KEY (produit_id) REFERENCES produits (id)
);
CREATE INDEX IF NOT EXISTS idx_lignes_achat_achat ON lignes_achat (achat_id);
CREATE INDEX IF NOT EXISTS idx_lignes_achat_produit ON lignes_achat (produit_id);

CREATE TABLE IF NOT EXISTS reglements_achat (
  montant           numeric(15,2) NOT NULL,
  achat_id          bigint NOT NULL,
  date_annulation   timestamp(6),
  date_reglement    timestamp(6) NOT NULL,
  enregistre_par_id bigint NOT NULL,
  id                bigint GENERATED BY DEFAULT AS IDENTITY,
  reference         varchar(50),
  motif_annulation  varchar(500),
  observation       text,
  methode           varchar(20) NOT NULL,
  statut            varchar(10) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_reglements_achat_methode CHECK (methode IN ('MOBILE_MONEY','CASH','CARTE_BANCAIRE')),
  CONSTRAINT ck_reglements_achat_statut CHECK (statut IN ('VALIDE','ANNULE')),
  CONSTRAINT fk1wyn62phdxqucm6fwoabmdabe FOREIGN KEY (achat_id) REFERENCES achats (id),
  CONSTRAINT fk6mrf3ktb9wr7ums90i26h8mtt FOREIGN KEY (enregistre_par_id) REFERENCES membres_pharmacopee (id)
);
CREATE INDEX IF NOT EXISTS idx_reglements_achat_achat ON reglements_achat (achat_id);
CREATE INDEX IF NOT EXISTS idx_reglements_achat_enregistre_par_id ON reglements_achat (enregistre_par_id);

-- -----------------------------------------------------------------------------
-- 7. Stock, ventes et lots
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS lots (
  date_peremption          date,
  quantite_initiale        integer NOT NULL,
  quantite_restante        integer NOT NULL,
  date_reception           timestamp(6) NOT NULL,
  disponibilite_produit_id bigint NOT NULL,
  id                       bigint GENERATED BY DEFAULT AS IDENTITY,
  ligne_achat_id           bigint,
  pharmacopee_id           bigint NOT NULL,
  numero_lot               varchar(50),
  PRIMARY KEY (id),
  CONSTRAINT uklnbfyeaqa509etpmc2e6h1kjk UNIQUE (ligne_achat_id),
  CONSTRAINT fkrwesbd3rioma65dhovgs10hc2 FOREIGN KEY (disponibilite_produit_id) REFERENCES disponibilites_produits (id),
  CONSTRAINT fk5lo0yb5vap4jo1s1yps2evwig FOREIGN KEY (ligne_achat_id) REFERENCES lignes_achat (id),
  CONSTRAINT fkj0chfjh6i00omuhxrlhcd87m5 FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id)
);
CREATE INDEX IF NOT EXISTS idx_lots_disponibilite_peremption ON lots (disponibilite_produit_id, date_peremption);
CREATE INDEX IF NOT EXISTS idx_lots_pharmacopee ON lots (pharmacopee_id);

CREATE TABLE IF NOT EXISTS clients (
  actif             boolean NOT NULL,
  date_creation     timestamp(6) NOT NULL,
  date_modification timestamp(6),
  id                bigint GENERATED BY DEFAULT AS IDENTITY,
  pharmacopee_id    bigint NOT NULL,
  utilisateur_id    bigint,
  telephone         varchar(30),
  adresse           varchar(255),
  nom               varchar(255) NOT NULL,
  observation       text,
  prenom            varchar(255),
  PRIMARY KEY (id),
  CONSTRAINT uk_client_pharmacopee_telephone UNIQUE (pharmacopee_id, telephone),
  CONSTRAINT fk2ilfhu8oa6j0s1my37fcu0b67 FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id),
  CONSTRAINT fkfviksevb0acjakcmjidesj8jb FOREIGN KEY (utilisateur_id) REFERENCES utilisateurs (id)
);
CREATE INDEX IF NOT EXISTS idx_clients_utilisateur_id ON clients (utilisateur_id);

CREATE TABLE IF NOT EXISTS ventes (
  montant_brut      numeric(15,2) NOT NULL,
  montant_remise    numeric(15,2) NOT NULL,
  montant_total     numeric(15,2) NOT NULL,
  annule_par_id     bigint,
  client_id         bigint,
  date_annulation   timestamp(6),
  date_creation     timestamp(6) NOT NULL,
  date_modification timestamp(6),
  date_validation   timestamp(6),
  date_vente        timestamp(6) NOT NULL,
  id                bigint GENERATED BY DEFAULT AS IDENTITY,
  pharmacopee_id    bigint NOT NULL,
  valide_par_id     bigint,
  vendeur_id        bigint NOT NULL,
  numero_vente      varchar(30) NOT NULL,
  motif_annulation  varchar(500),
  observation       text,
  statut            varchar(20) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_vente_pharmacopee_numero UNIQUE (pharmacopee_id, numero_vente),
  CONSTRAINT ck_ventes_statut CHECK (statut IN ('EN_ATTENTE','VALIDEE','ANNULEE','ABANDONNEE')),
  CONSTRAINT fkss09ljo7go7qruu8vnux244o5 FOREIGN KEY (annule_par_id) REFERENCES membres_pharmacopee (id),
  CONSTRAINT fkbvx23i6p7wmclguf5x4wbls6e FOREIGN KEY (client_id) REFERENCES clients (id),
  CONSTRAINT fk4dm2nwefy80mbwiud2p15sv9x FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id),
  CONSTRAINT fkil3ggm2jdqelaa29ccy36j3nh FOREIGN KEY (valide_par_id) REFERENCES membres_pharmacopee (id),
  CONSTRAINT fkn0rrsjv68ms3vi5m3ekihvkyq FOREIGN KEY (vendeur_id) REFERENCES membres_pharmacopee (id)
);
CREATE INDEX IF NOT EXISTS idx_ventes_pharmacopee_statut_date ON ventes (pharmacopee_id, statut, date_vente);
CREATE INDEX IF NOT EXISTS idx_ventes_client ON ventes (client_id);
CREATE INDEX IF NOT EXISTS idx_ventes_annule_par_id ON ventes (annule_par_id);
CREATE INDEX IF NOT EXISTS idx_ventes_valide_par_id ON ventes (valide_par_id);
CREATE INDEX IF NOT EXISTS idx_ventes_vendeur_id ON ventes (vendeur_id);

CREATE TABLE IF NOT EXISTS lignes_vente (
  prix_unitaire            numeric(15,2) NOT NULL,
  quantite                 integer NOT NULL,
  remise                   numeric(15,2) NOT NULL,
  sous_total               numeric(15,2) NOT NULL,
  disponibilite_produit_id bigint NOT NULL,
  id                       bigint GENERATED BY DEFAULT AS IDENTITY,
  vente_id                 bigint NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fkfi8xvh41jun48opx45l1u5cqg FOREIGN KEY (disponibilite_produit_id) REFERENCES disponibilites_produits (id),
  CONSTRAINT fk5u3waoonthmakyx51opesgjr6 FOREIGN KEY (vente_id) REFERENCES ventes (id)
);
CREATE INDEX IF NOT EXISTS idx_lignes_vente_vente ON lignes_vente (vente_id);
CREATE INDEX IF NOT EXISTS idx_lignes_vente_disponibilite ON lignes_vente (disponibilite_produit_id);

CREATE TABLE IF NOT EXISTS paiements_vente (
  montant               numeric(15,2) NOT NULL,
  date_annulation       timestamp(6),
  date_paiement         timestamp(6) NOT NULL,
  enregistre_par_id     bigint NOT NULL,
  id                    bigint GENERATED BY DEFAULT AS IDENTITY,
  vente_id              bigint NOT NULL,
  reference             varchar(50) NOT NULL,
  reference_transaction varchar(100),
  motif_annulation      varchar(500),
  observation           text,
  methode               varchar(20) NOT NULL,
  statut                varchar(10) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk3dhpnourjrjj4yaqoguuajv28 UNIQUE (reference),
  CONSTRAINT ck_paiements_vente_methode CHECK (methode IN ('MOBILE_MONEY','CASH','CARTE_BANCAIRE')),
  CONSTRAINT ck_paiements_vente_statut CHECK (statut IN ('VALIDE','ANNULE')),
  CONSTRAINT fkko4bk2l5mrjvgiugn4dlkhjoq FOREIGN KEY (enregistre_par_id) REFERENCES membres_pharmacopee (id),
  CONSTRAINT fktoewhu9n20os7308djhsd327l FOREIGN KEY (vente_id) REFERENCES ventes (id)
);
CREATE INDEX IF NOT EXISTS idx_paiements_vente_vente ON paiements_vente (vente_id);
CREATE INDEX IF NOT EXISTS idx_paiements_vente_enregistre_par_id ON paiements_vente (enregistre_par_id);

CREATE TABLE IF NOT EXISTS mouvements_stock (
  quantite                 integer NOT NULL,
  stock_apres              integer NOT NULL,
  stock_avant              integer NOT NULL,
  date_mouvement           timestamp(6) NOT NULL,
  disponibilite_produit_id bigint NOT NULL,
  effectue_par_id          bigint,
  id                       bigint GENERATED BY DEFAULT AS IDENTITY,
  ligne_achat_id           bigint,
  ligne_commande_id        bigint,
  ligne_vente_id           bigint,
  lot_id                   bigint,
  pharmacopee_id           bigint NOT NULL,
  motif                    varchar(255),
  type                     varchar(30) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_mouvements_stock_type CHECK (type IN ('ENTREE_ACHAT','ANNULATION_ACHAT','SORTIE_VENTE','ANNULATION_VENTE','SORTIE_COMMANDE','ANNULATION_COMMANDE','AJUSTEMENT_INVENTAIRE')),
  CONSTRAINT fkoj7a7ckalf89b2nkpst4xxna9 FOREIGN KEY (disponibilite_produit_id) REFERENCES disponibilites_produits (id),
  CONSTRAINT fktcyqp6d6heyebl5a3x9uupgvg FOREIGN KEY (effectue_par_id) REFERENCES membres_pharmacopee (id),
  CONSTRAINT fkgptgdm6j4u3jhwnl45qmwie8y FOREIGN KEY (ligne_achat_id) REFERENCES lignes_achat (id),
  CONSTRAINT fk9tcuyuw183kpodxuo0aodww6 FOREIGN KEY (ligne_commande_id) REFERENCES lignes_commande (id),
  CONSTRAINT fk1qhwfq5k0snn6a80axs7engf3 FOREIGN KEY (ligne_vente_id) REFERENCES lignes_vente (id),
  CONSTRAINT fk2696gdcowmm0kl6wxd4drng1b FOREIGN KEY (lot_id) REFERENCES lots (id),
  CONSTRAINT fkiybkmc77eqormq8j2hipxw1a7 FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id)
);
CREATE INDEX IF NOT EXISTS idx_mouvements_pharmacopee_date ON mouvements_stock (pharmacopee_id, date_mouvement);
CREATE INDEX IF NOT EXISTS idx_mouvements_disponibilite ON mouvements_stock (disponibilite_produit_id);
CREATE INDEX IF NOT EXISTS idx_mouvements_stock_effectue_par_id ON mouvements_stock (effectue_par_id);
CREATE INDEX IF NOT EXISTS idx_mouvements_stock_ligne_achat_id ON mouvements_stock (ligne_achat_id);
CREATE INDEX IF NOT EXISTS idx_mouvements_stock_ligne_commande_id ON mouvements_stock (ligne_commande_id);
CREATE INDEX IF NOT EXISTS idx_mouvements_stock_ligne_vente_id ON mouvements_stock (ligne_vente_id);
CREATE INDEX IF NOT EXISTS idx_mouvements_stock_lot_id ON mouvements_stock (lot_id);

-- -----------------------------------------------------------------------------
-- 8. Caisses et trésorerie
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS caisses (
  actif            boolean NOT NULL,
  date_creation    timestamp(6) NOT NULL,
  id               bigint GENERATED BY DEFAULT AS IDENTITY,
  pharmacopee_id   bigint NOT NULL,
  nom              varchar(100) NOT NULL,
  reference_compte varchar(100),
  description      varchar(255),
  type             varchar(20) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_caisses_type CHECK (type IN ('PHYSIQUE','MOBILE_MONEY','BANQUE')),
  CONSTRAINT fk51qncro9rupom5a8942p2gcy9 FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id)
);
CREATE INDEX IF NOT EXISTS idx_caisses_pharmacopee_type ON caisses (pharmacopee_id, type);

CREATE TABLE IF NOT EXISTS sessions_caisse (
  ecart             numeric(15,2),
  fond_ouverture    numeric(15,2) NOT NULL,
  montant_constate  numeric(15,2),
  montant_theorique numeric(15,2),
  caisse_id         bigint NOT NULL,
  cloture_par_id    bigint,
  date_cloture      timestamp(6),
  date_ouverture    timestamp(6) NOT NULL,
  id                bigint GENERATED BY DEFAULT AS IDENTITY,
  ouverte_par_id    bigint NOT NULL,
  commentaire       text,
  statut            varchar(20) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_sessions_caisse_statut CHECK (statut IN ('OUVERTE','CLOTUREE')),
  CONSTRAINT fk9f8o4v4sb51ndr32bpv5hnjs8 FOREIGN KEY (caisse_id) REFERENCES caisses (id),
  CONSTRAINT fk8jp4jfe2iksb8q6w1kary3pcp FOREIGN KEY (cloture_par_id) REFERENCES membres_pharmacopee (id),
  CONSTRAINT fko69yv9ofcdwyrjhcb01p981yu FOREIGN KEY (ouverte_par_id) REFERENCES membres_pharmacopee (id)
);
CREATE INDEX IF NOT EXISTS idx_sessions_caisse_statut ON sessions_caisse (caisse_id, statut);
CREATE INDEX IF NOT EXISTS idx_sessions_caisse_cloture_par_id ON sessions_caisse (cloture_par_id);
CREATE INDEX IF NOT EXISTS idx_sessions_caisse_ouverte_par_id ON sessions_caisse (ouverte_par_id);

-- Au plus une session ouverte par caisse.
CREATE UNIQUE INDEX IF NOT EXISTS uk_session_caisse_ouverte
  ON sessions_caisse (caisse_id) WHERE statut = 'OUVERTE';

CREATE TABLE IF NOT EXISTS depenses (
  montant           numeric(15,2) NOT NULL,
  date_annulation   timestamp(6),
  date_creation     timestamp(6) NOT NULL,
  date_depense      timestamp(6) NOT NULL,
  enregistre_par_id bigint NOT NULL,
  id                bigint GENERATED BY DEFAULT AS IDENTITY,
  pharmacopee_id    bigint NOT NULL,
  motif_annulation  varchar(500),
  beneficiaire      varchar(255),
  justificatif_url  varchar(255),
  libelle           varchar(255) NOT NULL,
  observation       text,
  categorie         varchar(30) NOT NULL,
  statut            varchar(10) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_depenses_categorie CHECK (categorie IN ('LOYER','ELECTRICITE_EAU','SALAIRE','TRANSPORT','COMMUNICATION','ENTRETIEN','TAXE_IMPOT','FOURNITURES','AUTRE')),
  CONSTRAINT ck_depenses_statut CHECK (statut IN ('VALIDE','ANNULE')),
  CONSTRAINT fkbi0664h9rjd8ikdiv4xgy8xs7 FOREIGN KEY (enregistre_par_id) REFERENCES membres_pharmacopee (id),
  CONSTRAINT fk6otlya4okjx7jajixv6df14pb FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id)
);
CREATE INDEX IF NOT EXISTS idx_depenses_pharmacopee_date ON depenses (pharmacopee_id, date_depense);
CREATE INDEX IF NOT EXISTS idx_depenses_enregistre_par_id ON depenses (enregistre_par_id);

CREATE TABLE IF NOT EXISTS operations_caisse (
  montant              numeric(15,2) NOT NULL,
  caisse_id            bigint NOT NULL,
  date_operation       timestamp(6) NOT NULL,
  depense_id           bigint,
  effectue_par_id      bigint,
  id                   bigint GENERATED BY DEFAULT AS IDENTITY,
  operation_liee_id    bigint,
  paiement_commande_id bigint,
  paiement_vente_id    bigint,
  pharmacopee_id       bigint NOT NULL,
  reglement_achat_id   bigint,
  session_caisse_id    bigint,
  libelle              varchar(255),
  nature               varchar(30) NOT NULL,
  sens                 varchar(10) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_operations_caisse_nature CHECK (nature IN ('VENTE','PAIEMENT_COMMANDE','ACHAT','DEPENSE','APPORT','RETRAIT','TRANSFERT','RECETTE_DIVERSE','AJUSTEMENT','ANNULATION')),
  CONSTRAINT ck_operations_caisse_sens CHECK (sens IN ('ENTREE','SORTIE')),
  CONSTRAINT fkna9bn36ernv5k4nv68b8wsj15 FOREIGN KEY (caisse_id) REFERENCES caisses (id),
  CONSTRAINT fkjsdrhum952rtwdoltyqrclrwt FOREIGN KEY (depense_id) REFERENCES depenses (id),
  CONSTRAINT fkfpr4jn53ygu6bsjv43opk5orp FOREIGN KEY (effectue_par_id) REFERENCES membres_pharmacopee (id),
  CONSTRAINT fkb557ytsxyv5mlxfy88idqde2v FOREIGN KEY (operation_liee_id) REFERENCES operations_caisse (id),
  CONSTRAINT fk8ium1e1vkduynuu4syg2qdkqw FOREIGN KEY (paiement_commande_id) REFERENCES paiements (id),
  CONSTRAINT fk43ukeqwrwihftovcg94xyompv FOREIGN KEY (paiement_vente_id) REFERENCES paiements_vente (id),
  CONSTRAINT fkt5kwqx4tdn086g6iwhxbbi70v FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id),
  CONSTRAINT fkg6ylnx285iejbo8x55rby9q7c FOREIGN KEY (reglement_achat_id) REFERENCES reglements_achat (id),
  CONSTRAINT fkkh62iht101q32r5sei234qwal FOREIGN KEY (session_caisse_id) REFERENCES sessions_caisse (id)
);
CREATE INDEX IF NOT EXISTS idx_operations_caisse_date ON operations_caisse (caisse_id, date_operation);
CREATE INDEX IF NOT EXISTS idx_operations_pharmacopee_date ON operations_caisse (pharmacopee_id, date_operation);
CREATE INDEX IF NOT EXISTS idx_operations_session ON operations_caisse (session_caisse_id);
CREATE INDEX IF NOT EXISTS idx_operations_caisse_depense_id ON operations_caisse (depense_id);
CREATE INDEX IF NOT EXISTS idx_operations_caisse_effectue_par_id ON operations_caisse (effectue_par_id);
CREATE INDEX IF NOT EXISTS idx_operations_caisse_operation_liee_id ON operations_caisse (operation_liee_id);
CREATE INDEX IF NOT EXISTS idx_operations_caisse_paiement_commande_id ON operations_caisse (paiement_commande_id);
CREATE INDEX IF NOT EXISTS idx_operations_caisse_paiement_vente_id ON operations_caisse (paiement_vente_id);
CREATE INDEX IF NOT EXISTS idx_operations_caisse_reglement_achat_id ON operations_caisse (reglement_achat_id);

-- -----------------------------------------------------------------------------
-- 9. Traçabilité
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS journal_audit (
  date_action     timestamp(6) NOT NULL,
  entite_id       bigint,
  id              bigint GENERATED BY DEFAULT AS IDENTITY,
  pharmacopee_id  bigint,
  utilisateur_id  bigint,
  adresse_ip      varchar(45),
  type_entite     varchar(100) NOT NULL,
  description     varchar(500),
  ancienne_valeur text,
  nouvelle_valeur text,
  action          varchar(50) NOT NULL,
  origine         varchar(20) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_journal_audit_action CHECK (action IN ('MEMBRE_INVITE','MEMBRE_ACTIVE','MEMBRE_SUSPENDU','MEMBRE_RETIRE','CODE_CONNEXION_REINITIALISE','PROPRIETE_TRANSFEREE','ROLE_CREE','ROLE_MODIFIE','ROLE_DESACTIVE','ROLE_ATTRIBUE','ROLE_RETIRE','PERMISSIONS_ROLE_MODIFIEES','VENTE_ANNULEE','ACHAT_ANNULE','PAIEMENT_VENTE_ANNULE','REGLEMENT_ACHAT_ANNULE','DEPENSE_ANNULEE','STOCK_AJUSTE','SESSION_CAISSE_CLOTUREE','ECART_CAISSE','OPERATION_CAISSE_ANNULEE','ABONNEMENT_SOUSCRIT','PAIEMENT_ABONNEMENT_CONFIRME','PAIEMENT_ABONNEMENT_REJETE','ABONNEMENT_SUSPENDU','ABONNEMENT_ANNULE','OFFRE_MODIFIEE','PARAMETRE_MODIFIE','PHARMACOPEE_STATUT_MODIFIE','ACCES_ADMIN_PHARMACOPEE')),
  CONSTRAINT ck_journal_audit_origine CHECK (origine IN ('PHARMACOPEE','ADMINISTRATION','SYSTEME')),
  CONSTRAINT fknj1dxhkxq9uiasiurtdfxpwfo FOREIGN KEY (pharmacopee_id) REFERENCES pharmacopees (id),
  CONSTRAINT fkkcddxplh974rqqu8hjq5xhpoa FOREIGN KEY (utilisateur_id) REFERENCES utilisateurs (id)
);
CREATE INDEX IF NOT EXISTS idx_journal_audit_pharmacopee_date ON journal_audit (pharmacopee_id, date_action);
CREATE INDEX IF NOT EXISTS idx_journal_audit_entite ON journal_audit (type_entite, entite_id);
CREATE INDEX IF NOT EXISTS idx_journal_audit_utilisateur_id ON journal_audit (utilisateur_id);

-- -----------------------------------------------------------------------------
-- Paiements Mobile Money déclarés par le client puis vérifiés par la pharmacopée
-- -----------------------------------------------------------------------------

ALTER TABLE paiements
  ADD COLUMN IF NOT EXISTS caisse_id bigint,
  ADD COLUMN IF NOT EXISTS telephone_emetteur varchar(30),
  ADD COLUMN IF NOT EXISTS motif_rejet varchar(500),
  ADD CONSTRAINT fk_paiements_caisse FOREIGN KEY (caisse_id) REFERENCES caisses (id);
CREATE INDEX IF NOT EXISTS idx_paiements_caisse_reference ON paiements (caisse_id, reference);

-- -----------------------------------------------------------------------------
-- Connexion par numéro de téléphone et code secret (remplace Firebase par étapes)
--   identifiant_telephone : numéro de connexion normalisé (+223XXXXXXXX), unique.
--     Distinct de `telephone`, contact libre que plusieurs fiches peuvent partager.
--   mot_de_passe (colonne existante) : empreinte BCrypt du code secret.
--   L'e-mail devient facultatif : un vendeur peut ne pas en avoir.
-- -----------------------------------------------------------------------------

ALTER TABLE utilisateurs
  ALTER COLUMN email DROP NOT NULL,
  ADD COLUMN IF NOT EXISTS identifiant_telephone varchar(20),
  ADD COLUMN IF NOT EXISTS code_provisoire boolean NOT NULL DEFAULT FALSE,
  ADD COLUMN IF NOT EXISTS echecs_connexion integer NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS bloque_jusqua timestamp(6),
  ADD CONSTRAINT uk_utilisateurs_identifiant_telephone UNIQUE (identifiant_telephone);

-- Seule l'empreinte SHA-256 du jeton est conservée. Les sessions disparaissent avec le compte.

CREATE TABLE IF NOT EXISTS sessions_utilisateur (
  date_creation      timestamp(6) NOT NULL,
  date_dernier_usage timestamp(6) NOT NULL,
  date_expiration    timestamp(6) NOT NULL,
  id                 bigint GENERATED BY DEFAULT AS IDENTITY,
  utilisateur_id     bigint NOT NULL,
  jeton_hash         varchar(64) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_sessions_utilisateur_jeton UNIQUE (jeton_hash),
  CONSTRAINT fk_sessions_utilisateur_utilisateur FOREIGN KEY (utilisateur_id) REFERENCES utilisateurs (id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_sessions_utilisateur_utilisateur ON sessions_utilisateur (utilisateur_id);
