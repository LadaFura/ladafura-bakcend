-- =============================================================================
-- V5 : Données initiales SaaS (rôles, permissions, offres, abonnements, caisses)
-- =============================================================================
-- Objet     : charger la matrice des rôles système, le catalogue des offres et des
--             limites, les paramètres de plateforme, puis donner à chaque pharmacopée
--             existante un abonnement GRATUITE et ses caisses par défaut.
-- Dialecte  : PostgreSQL (réécriture du 2026-12-22 ; version MySQL dans l'historique Git).
-- Tables    : roles_pharmacopee, roles_pharmacopee_permissions, permissions,
--             attributions_roles_pharmacopee, roles_plateforme_permissions,
--             limites_offre, offres_abonnement, configurations_limites_offre,
--             parametres_plateforme, abonnements, limites_abonnement,
--             historiques_abonnement, caisses.
-- Idempotent: oui (INSERT ... ON CONFLICT DO NOTHING, NOT EXISTS) ; seule la matrice des
--             6 rôles système est recréée à l'identique.
--
-- Section retirée par rapport à la version MySQL : le « rattrapage des anciens codes de
-- rôles » (PROPRIETAIRE, VENDEUR, MAGASINIER...) ne concernait qu'une ancienne base MySQL
-- sur laquelle une première V2 avait été appliquée. Un historique Flyway PostgreSQL est
-- toujours neuf : ce cas ne peut pas s'y produire. La numérotation des sections est
-- conservée pour rester comparable à l'historique Git.
--
-- Offres payantes : créées INACTIVES, au prix de 0 et sans quotas, tant que
-- l'administrateur n'a pas fixé les vrais prix et limites.
-- Pharmacopées existantes : leurs membres actifs ne sont pas suspendus, même au-delà du
-- quota gratuit ; le dépassement bloque seulement les nouvelles activations.
--
-- Réversibilité : suppression des lignes ajoutées (base de développement uniquement).
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 2. Rôle système des achats (déjà créé par V2 ; conservé pour l'idempotence)
-- -----------------------------------------------------------------------------
INSERT INTO roles_pharmacopee (code, libelle, description, pharmacopee_id, systeme, actif, date_creation)
SELECT 'GESTIONNAIRE_ACHATS', 'Gestionnaire des achats', 'Fournisseurs, achats et approvisionnements', NULL, TRUE, TRUE, LOCALTIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM roles_pharmacopee WHERE code = 'GESTIONNAIRE_ACHATS' AND pharmacopee_id IS NULL);

-- -----------------------------------------------------------------------------
-- 3. Le rôle GERANT suit la propriété : les propriétaires retirés par V4 deviennent MANAGER
-- -----------------------------------------------------------------------------
INSERT INTO attributions_roles_pharmacopee (membre_pharmacopee_id, role_pharmacopee_id, attribue_par_id, date_attribution)
SELECT m.id, manager.id, NULL, LOCALTIMESTAMP
FROM membres_pharmacopee m
JOIN attributions_roles_pharmacopee a ON a.membre_pharmacopee_id = m.id
JOIN roles_pharmacopee gerant ON gerant.id = a.role_pharmacopee_id AND gerant.code = 'GERANT' AND gerant.pharmacopee_id IS NULL
JOIN roles_pharmacopee manager ON manager.code = 'MANAGER' AND manager.pharmacopee_id IS NULL
WHERE NOT m.est_proprietaire
ON CONFLICT DO NOTHING;

DELETE FROM attributions_roles_pharmacopee a
USING membres_pharmacopee m, roles_pharmacopee gerant
WHERE m.id = a.membre_pharmacopee_id
  AND gerant.id = a.role_pharmacopee_id
  AND gerant.code = 'GERANT' AND gerant.pharmacopee_id IS NULL
  AND NOT m.est_proprietaire;

-- -----------------------------------------------------------------------------
-- 4. Permissions ajoutées au catalogue
-- -----------------------------------------------------------------------------
INSERT INTO permissions (code, libelle, module, portee, date_creation) VALUES
('CLIENTS_CONSULTER',           'Consulter les clients',                     'CLIENTS',     'PHARMACOPEE', LOCALTIMESTAMP),
('CLIENTS_GERER',               'Créer et modifier les clients',             'CLIENTS',     'PHARMACOPEE', LOCALTIMESTAMP),
('ABONNEMENT_CONSULTER',        'Consulter l''abonnement de la pharmacopée', 'ABONNEMENTS', 'PHARMACOPEE', LOCALTIMESTAMP),
('AUDIT_CONSULTER',             'Consulter le journal d''audit',             'AUDIT',       'PHARMACOPEE', LOCALTIMESTAMP),
('PLATEFORME_PARAMETRES_GERER', 'Gérer les paramètres de la plateforme',     'PARAMETRES',  'PLATEFORME',  LOCALTIMESTAMP),
('PLATEFORME_AUDIT_CONSULTER',  'Consulter tout le journal d''audit',        'AUDIT',       'PLATEFORME',  LOCALTIMESTAMP)
ON CONFLICT DO NOTHING;

INSERT INTO roles_plateforme_permissions (role_plateforme_id, permission_id, date_attribution)
SELECT r.id, p.id, LOCALTIMESTAMP FROM roles_plateforme r CROSS JOIN permissions p
WHERE r.code = 'ADMINISTRATEUR' AND p.code IN ('PLATEFORME_PARAMETRES_GERER', 'PLATEFORME_AUDIT_CONSULTER')
ON CONFLICT DO NOTHING;

-- -----------------------------------------------------------------------------
-- 5. Matrice des permissions des 6 rôles système (définition unique)
--    Les rôles personnalisés (pharmacopee_id non NULL) ne sont pas concernés.
-- -----------------------------------------------------------------------------
DELETE FROM roles_pharmacopee_permissions rp
USING roles_pharmacopee r
WHERE r.id = rp.role_pharmacopee_id
  AND r.pharmacopee_id IS NULL AND r.systeme;

INSERT INTO roles_pharmacopee_permissions (role_pharmacopee_id, permission_id, date_attribution)
SELECT r.id, p.id, LOCALTIMESTAMP FROM roles_pharmacopee r CROSS JOIN permissions p
WHERE r.code = 'GERANT' AND r.pharmacopee_id IS NULL AND p.portee = 'PHARMACOPEE'
ON CONFLICT DO NOTHING;

INSERT INTO roles_pharmacopee_permissions (role_pharmacopee_id, permission_id, date_attribution)
SELECT r.id, p.id, LOCALTIMESTAMP FROM roles_pharmacopee r CROSS JOIN permissions p
WHERE r.code = 'MANAGER' AND r.pharmacopee_id IS NULL AND p.portee = 'PHARMACOPEE'
  AND p.code NOT IN ('ROLES_GERER', 'ABONNEMENT_GERER', 'MEMBRES_INVITER', 'MEMBRES_GERER', 'PROFIL_PHARMACOPEE_GERER')
ON CONFLICT DO NOTHING;

INSERT INTO roles_pharmacopee_permissions (role_pharmacopee_id, permission_id, date_attribution)
SELECT r.id, p.id, LOCALTIMESTAMP FROM roles_pharmacopee r CROSS JOIN permissions p
WHERE r.code = 'VENDEUR_CAISSIER' AND r.pharmacopee_id IS NULL
  AND p.code IN ('PRODUITS_CONSULTER', 'STOCK_CONSULTER', 'VENTES_CONSULTER', 'VENTES_CREER',
                 'CLIENTS_CONSULTER', 'CLIENTS_GERER', 'COMMANDES_CONSULTER', 'COMMANDES_TRAITER',
                 'PAIEMENTS_CONSULTER', 'PAIEMENTS_ENCAISSER', 'CAISSE_CONSULTER', 'CAISSE_OUVRIR_FERMER')
ON CONFLICT DO NOTHING;

INSERT INTO roles_pharmacopee_permissions (role_pharmacopee_id, permission_id, date_attribution)
SELECT r.id, p.id, LOCALTIMESTAMP FROM roles_pharmacopee r CROSS JOIN permissions p
WHERE r.code = 'COMPTABLE' AND r.pharmacopee_id IS NULL
  AND p.code IN ('VENTES_CONSULTER', 'ACHATS_CONSULTER', 'FOURNISSEURS_CONSULTER', 'PAIEMENTS_CONSULTER',
                 'CAISSE_CONSULTER', 'DEPENSES_CONSULTER', 'DEPENSES_GERER', 'COMPTABILITE_CONSULTER',
                 'COMPTABILITE_EXPORTER', 'STATISTIQUES_CONSULTER', 'ABONNEMENT_CONSULTER')
ON CONFLICT DO NOTHING;

INSERT INTO roles_pharmacopee_permissions (role_pharmacopee_id, permission_id, date_attribution)
SELECT r.id, p.id, LOCALTIMESTAMP FROM roles_pharmacopee r CROSS JOIN permissions p
WHERE r.code = 'GESTIONNAIRE_STOCK' AND r.pharmacopee_id IS NULL
  AND p.code IN ('PRODUITS_CONSULTER', 'PRODUITS_GERER', 'STOCK_CONSULTER', 'STOCK_ENTREE',
                 'STOCK_SORTIE', 'STOCK_AJUSTER', 'ACHATS_CONSULTER')
ON CONFLICT DO NOTHING;

INSERT INTO roles_pharmacopee_permissions (role_pharmacopee_id, permission_id, date_attribution)
SELECT r.id, p.id, LOCALTIMESTAMP FROM roles_pharmacopee r CROSS JOIN permissions p
WHERE r.code = 'GESTIONNAIRE_ACHATS' AND r.pharmacopee_id IS NULL
  AND p.code IN ('PRODUITS_CONSULTER', 'STOCK_CONSULTER', 'FOURNISSEURS_CONSULTER', 'FOURNISSEURS_GERER',
                 'ACHATS_CONSULTER', 'ACHATS_GERER')
ON CONFLICT DO NOTHING;

-- -----------------------------------------------------------------------------
-- 6. Catalogue : limites, offres, quotas de l'offre gratuite, paramètres
-- -----------------------------------------------------------------------------
INSERT INTO limites_offre (code_limite, nom, description, periodicite, mode_calcul) VALUES
('MAX_UTILISATEURS_ACTIFS', 'Utilisateurs actifs',  'Nombre de membres actifs, gérant compris',            'AUCUNE',    'COMPTAGE'),
('MAX_PRODUITS',            'Produits référencés',  'Nombre de produits référencés par la pharmacopée',    'AUCUNE',    'COMPTAGE'),
('MAX_PHARMACOPEES',        'Pharmacopées',         'Nombre de pharmacopées qu''un même gérant peut détenir', 'AUCUNE',   'COMPTAGE'),
('MAX_VENTES_MENSUELLES',   'Ventes mensuelles',    'Nombre de ventes validées par mois calendaire',       'MENSUELLE', 'COMPTAGE')
ON CONFLICT DO NOTHING;

INSERT INTO offres_abonnement (code, nom, description, type_offre, duree_mois, prix, devise, jours_grace, actif, date_creation) VALUES
('GRATUITE',             'Offre gratuite',       'Pour démarrer : un seul utilisateur actif, sans échéance',  'GRATUITE',             NULL, 0, 'XOF', 0, TRUE,  LOCALTIMESTAMP),
('MENSUELLE',            'Offre mensuelle',      'Abonnement d''un mois',                                     'MENSUELLE',            1,    0, 'XOF', 7, FALSE, LOCALTIMESTAMP),
('SEMESTRIELLE',         'Offre semestrielle',   'Abonnement de six mois',                                    'SEMESTRIELLE',         6,    0, 'XOF', 7, FALSE, LOCALTIMESTAMP),
('ANNUELLE',             'Offre annuelle',       'Abonnement de douze mois',                                  'ANNUELLE',             12,   0, 'XOF', 7, FALSE, LOCALTIMESTAMP),
('CONTRAT_PERSONNALISE', 'Contrat personnalisé', 'Conditions négociées, abonnement créé par l''administrateur', 'CONTRAT_PERSONNALISE', NULL, 0, 'XOF', 7, TRUE,  LOCALTIMESTAMP)
ON CONFLICT DO NOTHING;

INSERT INTO configurations_limites_offre (offre_abonnement_id, limite_offre_id, valeur_maximale, illimite)
SELECT o.id, l.id, v.valeur, FALSE
FROM (VALUES
    ('MAX_UTILISATEURS_ACTIFS', 1),
    ('MAX_PRODUITS',            20),
    ('MAX_PHARMACOPEES',        2),
    ('MAX_VENTES_MENSUELLES',   50)
) AS v (code_limite, valeur)
JOIN limites_offre l ON l.code_limite = v.code_limite
JOIN offres_abonnement o ON o.code = 'GRATUITE'
ON CONFLICT DO NOTHING;

INSERT INTO parametres_plateforme (code, valeur, type_valeur, description, date_modification) VALUES
('MAX_PHARMACOPEES_PAR_GERANT', '2', 'ENTIER',  'Nombre maximal de pharmacopées pour un même gérant', LOCALTIMESTAMP),
('TAUX_TAXE_ABONNEMENT',        '0', 'DECIMAL', 'Taux de taxe (en %) appliqué aux factures d''abonnement', LOCALTIMESTAMP)
ON CONFLICT DO NOTHING;

-- -----------------------------------------------------------------------------
-- 7. Pharmacopées existantes : abonnement GRATUITE, instantané des limites, caisses
--    (sans effet sur une base neuve ; utile si des pharmacopées existent déjà)
-- -----------------------------------------------------------------------------
INSERT INTO abonnements
    (pharmacopee_id, offre_abonnement_id, statut, date_debut, date_souscription, renouvellement_automatique,
     code_offre_souscrite, nom_offre_souscrite, prix_souscrit, devise_souscrite, duree_mois_souscrite,
     jours_grace_souscrits, date_creation)
SELECT ph.id, o.id, 'ACTIF', LOCALTIMESTAMP, LOCALTIMESTAMP, FALSE, o.code, o.nom, o.prix, o.devise, o.duree_mois, o.jours_grace, LOCALTIMESTAMP
FROM pharmacopees ph
JOIN offres_abonnement o ON o.code = 'GRATUITE'
WHERE NOT EXISTS (
    SELECT 1 FROM abonnements a WHERE a.pharmacopee_id = ph.id AND a.statut IN ('ACTIF', 'EN_GRACE')
);

INSERT INTO limites_abonnement (abonnement_id, limite_offre_id, code_limite, valeur_maximale, illimite)
SELECT a.id, c.limite_offre_id, l.code_limite, c.valeur_maximale, c.illimite
FROM abonnements a
JOIN configurations_limites_offre c ON c.offre_abonnement_id = a.offre_abonnement_id
JOIN limites_offre l ON l.id = c.limite_offre_id
WHERE a.code_offre_souscrite = 'GRATUITE'
ON CONFLICT DO NOTHING;

INSERT INTO historiques_abonnement (abonnement_id, type_evenement, nouvelle_valeur, date_evenement, description)
SELECT a.id, 'ACTIVATION', 'ACTIF', LOCALTIMESTAMP, 'Offre gratuite attribuée lors de la mise en place des abonnements'
FROM abonnements a
WHERE a.code_offre_souscrite = 'GRATUITE'
  AND NOT EXISTS (SELECT 1 FROM historiques_abonnement h WHERE h.abonnement_id = a.id);

INSERT INTO caisses (pharmacopee_id, nom, type, description, actif, date_creation)
SELECT ph.id, 'Caisse principale', 'PHYSIQUE', 'Caisse créée automatiquement', TRUE, LOCALTIMESTAMP
FROM pharmacopees ph
WHERE NOT EXISTS (SELECT 1 FROM caisses c WHERE c.pharmacopee_id = ph.id AND c.type = 'PHYSIQUE');

INSERT INTO caisses (pharmacopee_id, nom, type, description, actif, date_creation)
SELECT ph.id, 'Banque', 'BANQUE', 'Compte créé automatiquement', TRUE, LOCALTIMESTAMP
FROM pharmacopees ph
WHERE NOT EXISTS (SELECT 1 FROM caisses c WHERE c.pharmacopee_id = ph.id AND c.type = 'BANQUE');

INSERT INTO caisses (pharmacopee_id, nom, type, description, actif, date_creation)
SELECT ph.id, 'Mobile Money', 'MOBILE_MONEY', 'Compte créé automatiquement', TRUE, LOCALTIMESTAMP
FROM pharmacopees ph
WHERE NOT EXISTS (SELECT 1 FROM caisses c WHERE c.pharmacopee_id = ph.id AND c.type = 'MOBILE_MONEY');
