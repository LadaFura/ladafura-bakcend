-- Objet : classement informatif des maladies (catégorie, gravité, signes rapportés).
-- Tables : maladies (2 colonnes facultatives), maladie_symptomes (nouvelle).
-- V1 à V5 étant déjà appliquées en production, ce complément est une migration répétable :
-- chaque instruction peut être rejouée sans effet. Aucune donnée existante n'est modifiée.
-- Retour arrière : DROP TABLE maladie_symptomes ; ALTER TABLE maladies DROP COLUMN categorie, DROP COLUMN gravite.

ALTER TABLE maladies ADD COLUMN IF NOT EXISTS categorie varchar(30);
ALTER TABLE maladies ADD COLUMN IF NOT EXISTS gravite varchar(20);

ALTER TABLE maladies DROP CONSTRAINT IF EXISTS ck_maladies_categorie;
ALTER TABLE maladies ADD CONSTRAINT ck_maladies_categorie
  CHECK (categorie IN ('INFECTIEUSE','METABOLIQUE','DIGESTIVE','DERMATOLOGIQUE','RESPIRATOIRE','AUTRE'));

ALTER TABLE maladies DROP CONSTRAINT IF EXISTS ck_maladies_gravite;
ALTER TABLE maladies ADD CONSTRAINT ck_maladies_gravite
  CHECK (gravite IN ('BENIGNE','MODEREE','SEVERE'));

CREATE TABLE IF NOT EXISTS maladie_symptomes (
  maladie_id bigint       NOT NULL,
  position   integer      NOT NULL,
  symptome   varchar(255) NOT NULL,
  PRIMARY KEY (maladie_id, position),
  CONSTRAINT fk_maladie_symptomes_maladie FOREIGN KEY (maladie_id) REFERENCES maladies (id) ON DELETE CASCADE
);
