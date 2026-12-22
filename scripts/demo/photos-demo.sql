-- =============================================================================
-- Photos du jeu de démonstration (PostgreSQL) : à lancer APRÈS scripts/demo/jeu-demo.sql.
--
-- Objet     : renseigner photo_url des plantes et produits de démonstration avec des
--             photos Wikimedia Commons du DOMAINE PUBLIC ou sous licence CC0 (aucune
--             attribution exigée ; sources conservées ci-dessous par transparence).
--             Les URL pointent vers les vignettes 960 px de upload.wikimedia.org.
-- Idempotent: oui (UPDATE ciblés par nom ; relançable sans effet de bord).
-- Sans photo libre trouvée : Combretum micranthum (kinkéliba), Guiera senegalensis,
--             Lippia chevalieri, ainsi que les produits qui en dérivent et les officines
--             (l'application affiche alors son image par défaut).
-- Exécution : éditeur SQL de la console Neon, ou en local :
--   docker exec -i ladafura-postgres psql -U ladafura -d ladafura -v ON_ERROR_STOP=1 < scripts/demo/photos-demo.sql
--
-- Sources (fichier Commons | licence | auteur | page) :
--   Le grand baobab Adansonia digitata 01.jpg | CC0 | Adansonia rayanne2 | https://commons.wikimedia.org/wiki/File:Le_grand_baobab_Adansonia_digitata_01.jpg
--   Citronnelle (Cymbopogon citratus).jpg | CC0 | Aurelefreddy | https://commons.wikimedia.org/wiki/File:Citronnelle_(Cymbopogon_citratus).jpg
--   Bissap1.JPG | CC0 | Agena.p | https://commons.wikimedia.org/wiki/File:Bissap1.JPG
--   Kalamunggay (Moringa oleifera).jpg | CC0 | Obsidi♠nSoul | https://commons.wikimedia.org/wiki/File:Kalamunggay_(Moringa_oleifera).jpg
--   Tamarind Tree (Ghana).jpg | CC0 | Zakaria Tunsung | https://commons.wikimedia.org/wiki/File:Tamarind_Tree_(Ghana).jpg
--   Janguasi Shea Tree.jpg | CC0 | Muhaideen Faiz Brichini | https://commons.wikimedia.org/wiki/File:Janguasi_Shea_Tree.jpg
--   Gingembre (marché de Bergerac).jpg | CC0 | Burdigo | https://commons.wikimedia.org/wiki/File:Gingembre_(march%C3%A9_de_Bergerac).jpg
--   Karitenüsse220109.JPG | Public domain | LC-Seminar Uni Hohenheim | https://commons.wikimedia.org/wiki/File:Kariten%C3%BCsse220109.JPG
--   Roselle Calyces.jpg | CC0 | စာကလေး SarKaLay | https://commons.wikimedia.org/wiki/File:Roselle_Calyces.jpg
--   Ben-oil tree leaves (marketed) 1.jpg | CC0 | David E Mead | https://commons.wikimedia.org/wiki/File:Ben-oil_tree_leaves_(marketed)_1.jpg
--   Tamarind Plant.jpg | CC0 | Zakaria Tunsung | https://commons.wikimedia.org/wiki/File:Tamarind_Plant.jpg
-- =============================================================================

BEGIN;

UPDATE plantes SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/8/8e/Kalamunggay_%28Moringa_oleifera%29.jpg/960px-Kalamunggay_%28Moringa_oleifera%29.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom_scientifique = 'Moringa oleifera';
UPDATE plantes SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/d/dc/Le_grand_baobab_Adansonia_digitata_01.jpg/960px-Le_grand_baobab_Adansonia_digitata_01.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom_scientifique = 'Adansonia digitata';
UPDATE plantes SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/b/b0/Janguasi_Shea_Tree.jpg/960px-Janguasi_Shea_Tree.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom_scientifique = 'Vitellaria paradoxa';
UPDATE plantes SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/0/0b/Bissap1.JPG/960px-Bissap1.JPG?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom_scientifique = 'Hibiscus sabdariffa';
UPDATE plantes SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d5/Citronnelle_%28Cymbopogon_citratus%29.jpg/960px-Citronnelle_%28Cymbopogon_citratus%29.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom_scientifique = 'Cymbopogon citratus';
UPDATE plantes SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d6/Tamarind_Tree_%28Ghana%29.jpg/960px-Tamarind_Tree_%28Ghana%29.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom_scientifique = 'Tamarindus indica';
UPDATE plantes SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/e/e1/Gingembre_%28march%C3%A9_de_Bergerac%29.jpg/960px-Gingembre_%28march%C3%A9_de_Bergerac%29.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom_scientifique = 'Zingiber officinale';

UPDATE produits SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d7/Ben-oil_tree_leaves_%28marketed%29_1.jpg/960px-Ben-oil_tree_leaves_%28marketed%29_1.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom = 'Poudre de moringa (démo)';
UPDATE produits SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/c/c0/Kariten%C3%BCsse220109.JPG/960px-Kariten%C3%BCsse220109.JPG?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom = 'Beurre de karité pur (démo)';
UPDATE produits SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/f/f0/Roselle_Calyces.jpg/960px-Roselle_Calyces.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom = 'Calices de bissap (démo)';
UPDATE produits SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/e/e4/Tamarind_Plant.jpg/960px-Tamarind_Plant.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom = 'Pâte de tamarin (démo)';
UPDATE produits SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/d/dc/Le_grand_baobab_Adansonia_digitata_01.jpg/960px-Le_grand_baobab_Adansonia_digitata_01.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom = 'Poudre de pain de singe (démo)';
UPDATE produits SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d5/Citronnelle_%28Cymbopogon_citratus%29.jpg/960px-Citronnelle_%28Cymbopogon_citratus%29.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom = 'Tisane de citronnelle (démo)';
UPDATE produits SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/e/e1/Gingembre_%28march%C3%A9_de_Bergerac%29.jpg/960px-Gingembre_%28march%C3%A9_de_Bergerac%29.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom = 'Jus de gingembre (démo)';
UPDATE produits SET photo_url = 'https://thumb.wikimedia.org/wikipedia/commons/thumb/e/e1/Gingembre_%28march%C3%A9_de_Bergerac%29.jpg/960px-Gingembre_%28march%C3%A9_de_Bergerac%29.jpg?utm_source=commons.wikimedia.org&utm_campaign=imageinfo&utm_content=thumbnail'
 WHERE nom = 'Sirop gingembre-citronnelle (démo)';

COMMIT;
