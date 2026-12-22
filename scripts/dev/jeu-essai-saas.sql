-- =============================================================================
-- Jeu d'essai local (PostgreSQL) : à exécuter uniquement via jeu-essai.sh, sur
-- la base de développement. Ce fichier n'est pas une migration et n'est jamais
-- déployé. Les prix, quotas et produits sont des exemples.
--
-- Variables psql attendues (passées par jeu-essai.sh avec -v) :
--   email_gerant, email_vendeur, email_comptable, email_stock, email_achats
-- Les identifiants générés sont récupérés avec \gset (équivalent des variables
-- de session @x et de LAST_INSERT_ID() de l'ancienne version MySQL).
-- =============================================================================

\set ON_ERROR_STOP on
BEGIN;

-- -----------------------------------------------------------------------------
-- Utilisateurs
-- -----------------------------------------------------------------------------
INSERT INTO utilisateurs (date_creation, email, nom, prenom, telephone, role, statut) VALUES
(LOCALTIMESTAMP, :'email_gerant',    'Diarra',   'Aminata', '+223 70 10 00 01', 'PHARMACOPEE', 'ACTIF'),
(LOCALTIMESTAMP, :'email_vendeur',   'Traoré',   'Moussa',  '+223 70 10 00 02', 'PHARMACOPEE', 'ACTIF'),
(LOCALTIMESTAMP, :'email_comptable', 'Keita',    'Fatou',   '+223 70 10 00 03', 'PHARMACOPEE', 'ACTIF'),
(LOCALTIMESTAMP, :'email_stock',     'Coulibaly','Oumar',   '+223 70 10 00 04', 'PHARMACOPEE', 'ACTIF'),
(LOCALTIMESTAMP, :'email_achats',    'Sanogo',   'Mariam',  '+223 70 10 00 05', 'PHARMACOPEE', 'ACTIF')
ON CONFLICT DO NOTHING;

SELECT
    (SELECT id FROM utilisateurs WHERE lower(email) = lower(:'email_gerant'))    AS u_gerant,
    (SELECT id FROM utilisateurs WHERE lower(email) = lower(:'email_vendeur'))   AS u_vendeur,
    (SELECT id FROM utilisateurs WHERE lower(email) = lower(:'email_comptable')) AS u_comptable,
    (SELECT id FROM utilisateurs WHERE lower(email) = lower(:'email_stock'))     AS u_stock,
    (SELECT id FROM utilisateurs WHERE lower(email) = lower(:'email_achats'))    AS u_achats
\gset

-- Les écrans existants s'appuient encore sur Praticien.
INSERT INTO praticiens (id, est_praticien_principal, quota_max_structures, plan_abonnement)
VALUES (:u_gerant, true, 2, 'GRATUIT')
ON CONFLICT DO NOTHING;

-- -----------------------------------------------------------------------------
-- Pharmacopées
-- -----------------------------------------------------------------------------
INSERT INTO pharmacopees (nom, description, telephone, statut, utilisateur_id)
VALUES ('Officine de démonstration', 'Jeu d''essai : offre annuelle', '+223 20 22 00 01', 'VALIDEE', :u_gerant)
RETURNING id AS ph_demo \gset

INSERT INTO pharmacopees (nom, description, telephone, statut, utilisateur_id)
VALUES ('Officine à l''offre gratuite', 'Jeu d''essai : limites de l''offre gratuite', '+223 20 22 00 02', 'VALIDEE', :u_gerant)
RETURNING id AS ph_gratuite \gset

INSERT INTO praticiens_pharmacopees (praticien_id, pharmacopee_id) VALUES (:u_gerant, :ph_demo), (:u_gerant, :ph_gratuite)
ON CONFLICT DO NOTHING;

-- -----------------------------------------------------------------------------
-- Membres et rôles
-- -----------------------------------------------------------------------------
INSERT INTO membres_pharmacopee (utilisateur_id, pharmacopee_id, statut, est_proprietaire, poste, date_adhesion, date_creation) VALUES
(:u_gerant,    :ph_demo,     'ACTIF', true,  'Gérante',                LOCALTIMESTAMP, LOCALTIMESTAMP),
(:u_vendeur,   :ph_demo,     'ACTIF', false, 'Vendeur-caissier',       LOCALTIMESTAMP, LOCALTIMESTAMP),
(:u_comptable, :ph_demo,     'ACTIF', false, 'Comptable',              LOCALTIMESTAMP, LOCALTIMESTAMP),
(:u_stock,     :ph_demo,     'ACTIF', false, 'Gestionnaire de stock',  LOCALTIMESTAMP, LOCALTIMESTAMP),
(:u_achats,    :ph_demo,     'ACTIF', false, 'Gestionnaire d''achats', LOCALTIMESTAMP, LOCALTIMESTAMP),
(:u_gerant,    :ph_gratuite, 'ACTIF', true,  'Gérante',                LOCALTIMESTAMP, LOCALTIMESTAMP);

INSERT INTO attributions_roles_pharmacopee (membre_pharmacopee_id, role_pharmacopee_id, date_attribution)
SELECT m.id, r.id, LOCALTIMESTAMP
FROM membres_pharmacopee m
JOIN (VALUES
    (:u_gerant::bigint,    'GERANT'),
    (:u_vendeur::bigint,   'VENDEUR_CAISSIER'),
    (:u_comptable::bigint, 'COMPTABLE'),
    (:u_stock::bigint,     'GESTIONNAIRE_STOCK'),
    (:u_achats::bigint,    'GESTIONNAIRE_ACHATS')
) AS v(utilisateur, code) ON v.utilisateur = m.utilisateur_id
JOIN roles_pharmacopee r ON r.code = v.code AND r.pharmacopee_id IS NULL
WHERE m.pharmacopee_id IN (:ph_demo, :ph_gratuite);

-- -----------------------------------------------------------------------------
-- Offres payantes : prix et quotas d'exemple, base locale uniquement
-- -----------------------------------------------------------------------------
UPDATE offres_abonnement SET prix = 10000, actif = true WHERE code = 'MENSUELLE';
UPDATE offres_abonnement SET prix = 54000, actif = true WHERE code = 'SEMESTRIELLE';
UPDATE offres_abonnement SET prix = 96000, actif = true WHERE code = 'ANNUELLE';

INSERT INTO configurations_limites_offre (offre_abonnement_id, limite_offre_id, valeur_maximale, illimite)
SELECT o.id, l.id, q.valeur, q.valeur IS NULL
FROM (VALUES
    ('MENSUELLE',    'MAX_UTILISATEURS_ACTIFS', 5),
    ('MENSUELLE',    'MAX_PRODUITS',            200),
    ('MENSUELLE',    'MAX_VENTES_MENSUELLES',   1000),
    ('MENSUELLE',    'MAX_PHARMACOPEES',        3),
    ('SEMESTRIELLE', 'MAX_UTILISATEURS_ACTIFS', 10),
    ('SEMESTRIELLE', 'MAX_PRODUITS',            500),
    ('SEMESTRIELLE', 'MAX_VENTES_MENSUELLES',   5000),
    ('SEMESTRIELLE', 'MAX_PHARMACOPEES',        5),
    ('ANNUELLE',     'MAX_UTILISATEURS_ACTIFS', 20),
    ('ANNUELLE',     'MAX_PRODUITS',            NULL),
    ('ANNUELLE',     'MAX_VENTES_MENSUELLES',   NULL),
    ('ANNUELLE',     'MAX_PHARMACOPEES',        NULL)
) AS q(offre, limite, valeur)
JOIN offres_abonnement o ON o.code = q.offre
JOIN limites_offre l ON l.code_limite = q.limite
ON CONFLICT DO NOTHING;

-- -----------------------------------------------------------------------------
-- Abonnements en vigueur, avec instantané des conditions
-- -----------------------------------------------------------------------------
INSERT INTO abonnements (pharmacopee_id, offre_abonnement_id, statut, date_debut, date_fin, date_souscription, renouvellement_automatique,
                         code_offre_souscrite, nom_offre_souscrite, prix_souscrit, devise_souscrite, duree_mois_souscrite, jours_grace_souscrits, date_creation)
SELECT v.pharmacopee, o.id, 'ACTIF', LOCALTIMESTAMP,
       CASE WHEN o.duree_mois IS NULL THEN NULL ELSE LOCALTIMESTAMP + make_interval(months => o.duree_mois) END,
       LOCALTIMESTAMP, false,
       o.code, o.nom, o.prix, o.devise, o.duree_mois, o.jours_grace, LOCALTIMESTAMP
FROM (VALUES (:ph_demo::bigint, 'ANNUELLE'), (:ph_gratuite::bigint, 'GRATUITE')) AS v(pharmacopee, code)
JOIN offres_abonnement o ON o.code = v.code;

INSERT INTO limites_abonnement (abonnement_id, limite_offre_id, code_limite, valeur_maximale, illimite)
SELECT a.id, c.limite_offre_id, l.code_limite, c.valeur_maximale, c.illimite
FROM abonnements a
JOIN configurations_limites_offre c ON c.offre_abonnement_id = a.offre_abonnement_id
JOIN limites_offre l ON l.id = c.limite_offre_id
WHERE a.pharmacopee_id IN (:ph_demo, :ph_gratuite);

INSERT INTO historiques_abonnement (abonnement_id, type_evenement, nouvelle_valeur, date_evenement, description)
SELECT id, 'ACTIVATION', 'ACTIF', LOCALTIMESTAMP, 'Jeu d''essai' FROM abonnements WHERE pharmacopee_id IN (:ph_demo, :ph_gratuite);

-- -----------------------------------------------------------------------------
-- Catalogue et stock (officine de démonstration)
-- -----------------------------------------------------------------------------
INSERT INTO categories_produits (nom, description, statut) VALUES ('Tisanes (démo)', 'Jeu d''essai', true)
RETURNING id AS cat_tisanes \gset
INSERT INTO categories_produits (nom, description, statut) VALUES ('Sirops et baumes (démo)', 'Jeu d''essai', true)
RETURNING id AS cat_sirops \gset

INSERT INTO produits (nom, description, forme, prix, statut, categorie_id) VALUES
('Tisane de kinkéliba (démo)',   'Produit fictif du jeu d''essai', 'Sachet',  1500, 'VALIDE', :cat_tisanes),
('Tisane de citronnelle (démo)', 'Produit fictif du jeu d''essai', 'Sachet',  1200, 'VALIDE', :cat_tisanes),
('Tisane d''hibiscus (démo)',    'Produit fictif du jeu d''essai', 'Sachet',  1000, 'VALIDE', :cat_tisanes),
('Sirop de moringa (démo)',      'Produit fictif du jeu d''essai', 'Flacon',  3500, 'VALIDE', :cat_sirops),
('Baume de karité (démo)',       'Produit fictif du jeu d''essai', 'Pot',     2500, 'VALIDE', :cat_sirops),
('Poudre de baobab (démo)',      'Produit fictif du jeu d''essai', 'Sachet',  2000, 'VALIDE', :cat_sirops);

INSERT INTO disponibilites_produits (disponible, prix, quantite_stock, date_miseajour, pharmacopee_id, produit_id)
SELECT true, NULL, 20, LOCALTIMESTAMP, :ph_demo, p.id FROM produits p WHERE p.nom LIKE '%(démo)';

SELECT
    (SELECT d.id FROM disponibilites_produits d JOIN produits p ON p.id = d.produit_id
      WHERE p.nom = 'Tisane de kinkéliba (démo)' AND d.pharmacopee_id = :ph_demo) AS fiche_kinkeliba,
    (SELECT d.id FROM disponibilites_produits d JOIN produits p ON p.id = d.produit_id
      WHERE p.nom = 'Sirop de moringa (démo)' AND d.pharmacopee_id = :ph_demo)    AS fiche_moringa
\gset

-- Une fiche avec un lot périmé (jamais vendu), un lot proche de la péremption et du stock sans lot.
INSERT INTO lots (pharmacopee_id, disponibilite_produit_id, numero_lot, date_peremption, quantite_initiale, quantite_restante, date_reception) VALUES
(:ph_demo, :fiche_kinkeliba, 'DEMO-PERIME', CURRENT_DATE - 30,                           5,  5,  LOCALTIMESTAMP),
(:ph_demo, :fiche_kinkeliba, 'DEMO-PROCHE', CURRENT_DATE + 20,                           5,  5,  LOCALTIMESTAMP),
(:ph_demo, :fiche_moringa,   'DEMO-LOT-1',  (CURRENT_DATE + INTERVAL '1 year')::date,    20, 20, LOCALTIMESTAMP);

-- -----------------------------------------------------------------------------
-- Caisses, fournisseurs, clients
-- -----------------------------------------------------------------------------
INSERT INTO caisses (pharmacopee_id, nom, type, description, actif, date_creation) VALUES
(:ph_demo,     'Caisse principale', 'PHYSIQUE',     'Jeu d''essai', true, LOCALTIMESTAMP),
(:ph_demo,     'Mobile Money',      'MOBILE_MONEY', 'Jeu d''essai', true, LOCALTIMESTAMP),
(:ph_demo,     'Banque',            'BANQUE',       'Jeu d''essai', true, LOCALTIMESTAMP),
(:ph_gratuite, 'Caisse principale', 'PHYSIQUE',     'Jeu d''essai', true, LOCALTIMESTAMP),
(:ph_gratuite, 'Mobile Money',      'MOBILE_MONEY', 'Jeu d''essai', true, LOCALTIMESTAMP),
(:ph_gratuite, 'Banque',            'BANQUE',       'Jeu d''essai', true, LOCALTIMESTAMP);

INSERT INTO fournisseurs (pharmacopee_id, nom, type_fournisseur, telephone, adresse, statut, date_creation) VALUES
(:ph_demo, 'Coopérative de Sikasso (démo)', 'COOPERATIVE', '+223 76 00 00 01', 'Sikasso', 'ACTIF', LOCALTIMESTAMP),
(:ph_demo, 'Grossiste de Bamako (démo)',    'GROSSISTE',   '+223 76 00 00 02', 'Bamako',  'ACTIF', LOCALTIMESTAMP);

INSERT INTO fournisseurs_produits (fournisseur_id, produit_id, reference_fournisseur, prix_indicatif, delai_approvisionnement, disponible)
SELECT f.id, p.id, CONCAT('REF-', p.id), p.prix * 0.6, 5, true
FROM fournisseurs f JOIN produits p ON p.nom LIKE 'Tisane%(démo)'
WHERE f.pharmacopee_id = :ph_demo AND f.nom LIKE 'Coopérative%';

INSERT INTO clients (pharmacopee_id, nom, prenom, telephone, actif, date_creation) VALUES
(:ph_demo, 'Sidibé', 'Oumar', '+223 66 00 00 01', true, LOCALTIMESTAMP),
(:ph_demo, 'Konaté', 'Awa',   '+223 66 00 00 02', true, LOCALTIMESTAMP);

COMMIT;
