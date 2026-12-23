-- =============================================================================
-- R : Droit de remise du rôle système Vendeur-caissier
-- =============================================================================
-- Objet     : accorder VENTES_REMISE (« Accorder une remise ») au rôle VENDEUR_CAISSIER
--             (décision du 2026-12-23), en complément de la matrice de V5.
-- Pourquoi une migration répétable : V5 est déjà appliquée en production ; la modifier
--             changerait son empreinte et ferait échouer la validation Flyway au démarrage.
--             À fusionner dans V5 si les bases sont un jour recréées.
-- Tables    : roles_pharmacopee_permissions. Les rôles personnalisés ne changent pas.
-- Idempotent: oui (ON CONFLICT DO NOTHING).
-- Réversibilité : supprimer cette ligne de roles_pharmacopee_permissions.
-- =============================================================================
INSERT INTO roles_pharmacopee_permissions (role_pharmacopee_id, permission_id, date_attribution)
SELECT r.id, p.id, LOCALTIMESTAMP FROM roles_pharmacopee r CROSS JOIN permissions p
WHERE r.code = 'VENDEUR_CAISSIER' AND r.pharmacopee_id IS NULL AND p.code = 'VENTES_REMISE'
ON CONFLICT DO NOTHING;
