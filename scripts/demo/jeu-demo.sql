-- =============================================================================
-- Jeu de démonstration LADAFURA (PostgreSQL) : catalogue public présentable.
--
-- Objet     : peupler une base neuve (production Neon ou locale) avec des plantes,
--             usages traditionnels rapportés, maladies, catégories, produits et
--             officines, pour que la plateforme soit consultable dès sa mise en ligne.
-- Prérequis : schéma créé par Flyway (V1 à V5), c'est-à-dire un premier démarrage du backend.
-- Exécution : une seule fois, sur une base sans plante. Script autonome (aucune
--             commande psql) : il peut être collé dans l'éditeur SQL de la console Neon,
--             ou lancé en local :
--               docker exec -i ladafura-postgres psql -U ladafura -d ladafura -v ON_ERROR_STOP=1 < scripts/demo/jeu-demo.sql
-- Garde-fou : refuse de s'exécuter si la table plantes contient déjà des données.
-- Photos    : lancer ensuite scripts/demo/photos-demo.sql (Wikimedia, domaine public / CC0).
-- Retour    : base locale, ladafura/scripts/dev/base-locale.sh --reinitialiser. En production,
--             supprimer les lignes créées (officines et produits suffixés « (démo) »).
--
-- ENF11 : contenu strictement informatif. Les usages sont des usages traditionnels
-- RAPPORTÉS, jamais des prescriptions ; chaque fiche porte une précaution. Aucune
-- étude scientifique n'est inventée : la table etudes_scientifiques n'est pas remplie.
-- Les officines sont fictives (suffixe « (démo) ») ; téléphones fictifs.
-- =============================================================================

BEGIN;

DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM plantes) THEN
    RAISE EXCEPTION 'La table plantes contient déjà des données : jeu de démonstration non chargé.';
  END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 1. Maladies et troubles (catégories d'usage traditionnel)
-- -----------------------------------------------------------------------------
INSERT INTO maladies (nom, description) VALUES
('Troubles digestifs',          'Digestion difficile, ballonnements, inconfort abdominal léger.'),
('Diarrhée légère',             'Selles liquides passagères. Une diarrhée persistante, avec fièvre ou chez l''enfant impose une consultation.'),
('Constipation',                'Transit ralenti passager.'),
('Fièvre',                      'Élévation de la température. Au Mali, toute fièvre doit faire penser au paludisme : consulter un centre de santé.'),
('Toux et rhume',               'Toux, nez bouché, gorge irritée sans signe de gravité.'),
('Fatigue',                     'Baisse d''énergie passagère.'),
('Tension artérielle élevée',   'Hypertension artérielle : suivi médical indispensable, les usages traditionnels ne remplacent pas le traitement.'),
('Soins de la peau',            'Peau sèche, gerçures, petites irritations.'),
('Nausées',                     'Envie de vomir passagère.'),
('Carences nutritionnelles',    'Apports insuffisants en vitamines et minéraux.');

-- -----------------------------------------------------------------------------
-- 2. Plantes (statut VALIDE : visibles côté public)
-- -----------------------------------------------------------------------------
INSERT INTO plantes (nom_scientifique, description, statut, nombre_consultations) VALUES
('Combretum micranthum', 'Arbuste sahélien dont les feuilles séchées sont consommées en infusion dans toute l''Afrique de l''Ouest.', 'VALIDE', 42),
('Moringa oleifera',     'Arbre à croissance rapide cultivé autour des habitations ; ses feuilles sont consommées comme légume.', 'VALIDE', 37),
('Adansonia digitata',   'Le baobab, arbre emblématique du Sahel : pulpe du fruit (pain de singe), feuilles et graines sont utilisées.', 'VALIDE', 31),
('Vitellaria paradoxa',  'Le karité, arbre des savanes soudaniennes dont les amandes donnent un beurre utilisé en cuisine et en cosmétique.', 'VALIDE', 28),
('Hibiscus sabdariffa',  'L''oseille de Guinée : ses calices rouges servent à préparer le jus de bissap (dabileni).', 'VALIDE', 25),
('Cymbopogon citratus',  'La citronnelle, graminée aromatique cultivée dans les jardins, consommée en infusion.', 'VALIDE', 19),
('Guiera senegalensis',  'Arbuste très répandu dans les jachères sahéliennes, aux feuilles gris-vert.', 'VALIDE', 14),
('Tamarindus indica',    'Le tamarinier, grand arbre dont la pulpe acidulée des gousses est consommée en boisson.', 'VALIDE', 17),
('Zingiber officinale',  'Le gingembre, rhizome à la saveur piquante, base du jus de gingembre (gnamakoudji).', 'VALIDE', 22),
('Lippia chevalieri',    'Petit arbuste aromatique, appelé thé de Gambie, dont les feuilles sont bues en infusion.', 'VALIDE', 9);

-- Noms courants et vernaculaires (bambara lorsqu'il est attesté)
INSERT INTO noms_plantes (plante_id, nom, langue, pays)
SELECT p.id, v.nom, v.langue, 'Mali'
FROM (VALUES
  ('Combretum micranthum', 'Kinkéliba',          'Français'),
  ('Combretum micranthum', 'Golobé',             'Bambara'),
  ('Moringa oleifera',     'Moringa',            'Français'),
  ('Adansonia digitata',   'Baobab',             'Français'),
  ('Adansonia digitata',   'Sira',               'Bambara'),
  ('Vitellaria paradoxa',  'Karité',             'Français'),
  ('Vitellaria paradoxa',  'Si',                 'Bambara'),
  ('Hibiscus sabdariffa',  'Oseille de Guinée',  'Français'),
  ('Hibiscus sabdariffa',  'Dah',                'Bambara'),
  ('Cymbopogon citratus',  'Citronnelle',        'Français'),
  ('Guiera senegalensis',  'Guiera',             'Français'),
  ('Guiera senegalensis',  'Kundjè',             'Bambara'),
  ('Tamarindus indica',    'Tamarinier',         'Français'),
  ('Tamarindus indica',    'Tomi',               'Bambara'),
  ('Zingiber officinale',  'Gingembre',          'Français'),
  ('Zingiber officinale',  'Gnamakou',           'Bambara'),
  ('Lippia chevalieri',    'Thé de Gambie',      'Français')
) AS v(plante, nom, langue)
JOIN plantes p ON p.nom_scientifique = v.plante;

-- Usages traditionnels rapportés (statut VALIDE), toujours accompagnés d'une précaution
INSERT INTO vertus_plantes (plante_id, statut, partie_utilisee, preparation, usage_rapporte, description, precaution)
SELECT p.id, 'VALIDE', v.partie, v.preparation, v.usage, v.description, v.precaution
FROM (VALUES
  ('Combretum micranthum', 'Feuilles', 'Infusion de feuilles séchées, bue chaude.',
   'Rapporté pour faciliter la digestion et lutter contre la fatigue.',
   'Boisson traditionnelle très courante, souvent prise le matin.',
   'Usage traditionnel, non validé comme traitement. Ne remplace jamais le traitement du paludisme. Avis médical pendant la grossesse.'),
  ('Moringa oleifera', 'Feuilles', 'Feuilles fraîches en sauce, ou séchées et réduites en poudre ajoutée aux plats.',
   'Rapporté comme complément alimentaire en cas de carences.',
   'Les feuilles sont consommées comme légume dans de nombreuses familles.',
   'Utiliser uniquement les feuilles. Éviter racines et écorce. Avis médical pendant la grossesse.'),
  ('Adansonia digitata', 'Pulpe du fruit', 'Pulpe délayée dans de l''eau ou du lait (jus de pain de singe).',
   'Rapporté contre la diarrhée légère et comme boisson rafraîchissante.',
   'Le pain de singe est aussi un aliment courant.',
   'En cas de diarrhée persistante, de sang dans les selles ou chez le jeune enfant, consulter et réhydrater (SRO).'),
  ('Vitellaria paradoxa', 'Amandes (beurre)', 'Beurre de karité appliqué en massage sur la peau.',
   'Rapporté pour adoucir la peau sèche et les gerçures.',
   'Usage cosmétique et alimentaire très répandu.',
   'Usage externe sur peau saine. Arrêter en cas de rougeur ou d''irritation.'),
  ('Hibiscus sabdariffa', 'Calices', 'Infusion ou décoction des calices séchés (bissap), bue fraîche.',
   'Rapporté pour la tension artérielle élevée et comme boisson désaltérante.',
   'Boisson très consommée lors des fêtes et du ramadan.',
   'Ne remplace pas un traitement antihypertenseur. Prudence en cas de tension basse ou de traitement en cours : en parler à un médecin.'),
  ('Cymbopogon citratus', 'Feuilles', 'Infusion de feuilles fraîches ou séchées.',
   'Rapporté pour la digestion, le rhume et pour favoriser la détente.',
   'Plante de jardin consommée en tisane le soir.',
   'Consommation modérée. Avis médical pendant la grossesse.'),
  ('Guiera senegalensis', 'Feuilles', 'Décoction de feuilles.',
   'Rapporté contre la toux et le rhume.',
   'Plante très utilisée en médecine traditionnelle sahélienne.',
   'Ne pas donner aux jeunes enfants sans avis d''un professionnel. Une toux de plus de deux semaines ou avec fièvre impose une consultation.'),
  ('Tamarindus indica', 'Pulpe des gousses', 'Pulpe macérée dans de l''eau, filtrée et bue.',
   'Rapporté comme laxatif doux en cas de constipation passagère.',
   'Le jus de tamarin est aussi une boisson courante.',
   'À éviter en cas de diarrhée. Consulter si la constipation persiste.'),
  ('Zingiber officinale', 'Rhizome', 'Rhizome frais râpé en infusion ou en jus (gnamakoudji).',
   'Rapporté contre les nausées, la toux et le rhume.',
   'Épice et boisson très populaires.',
   'Prudence en cas d''ulcère, de traitement anticoagulant ou de grossesse : demander un avis médical.'),
  ('Lippia chevalieri', 'Feuilles', 'Infusion de feuilles, sucrée ou non.',
   'Rapporté pour la digestion et en cas de rhume ou de fièvre légère.',
   'Infusion aromatique traditionnelle.',
   'Toute fièvre doit faire penser au paludisme : consulter un centre de santé.')
) AS v(plante, partie, preparation, usage, description, precaution)
JOIN plantes p ON p.nom_scientifique = v.plante;

INSERT INTO plante_maladies (plante_id, maladie_id)
SELECT p.id, m.id
FROM (VALUES
  ('Combretum micranthum', 'Troubles digestifs'),
  ('Combretum micranthum', 'Fatigue'),
  ('Moringa oleifera',     'Carences nutritionnelles'),
  ('Moringa oleifera',     'Fatigue'),
  ('Adansonia digitata',   'Diarrhée légère'),
  ('Adansonia digitata',   'Carences nutritionnelles'),
  ('Vitellaria paradoxa',  'Soins de la peau'),
  ('Hibiscus sabdariffa',  'Tension artérielle élevée'),
  ('Cymbopogon citratus',  'Troubles digestifs'),
  ('Cymbopogon citratus',  'Toux et rhume'),
  ('Guiera senegalensis',  'Toux et rhume'),
  ('Tamarindus indica',    'Constipation'),
  ('Zingiber officinale',  'Nausées'),
  ('Zingiber officinale',  'Toux et rhume'),
  ('Lippia chevalieri',    'Troubles digestifs'),
  ('Lippia chevalieri',    'Fièvre')
) AS v(plante, maladie)
JOIN plantes p ON p.nom_scientifique = v.plante
JOIN maladies m ON m.nom = v.maladie;

-- -----------------------------------------------------------------------------
-- 3. Catégories et produits (statut VALIDE)
-- -----------------------------------------------------------------------------
INSERT INTO categories_produits (nom, description, statut) VALUES
('Tisanes',             'Plantes séchées à infuser.', true),
('Poudres',             'Plantes séchées et broyées.', true),
('Baumes et beurres',   'Préparations à usage externe.', true),
('Sirops et boissons',  'Préparations liquides.', true);

INSERT INTO produits (nom, description, forme, prix, composition, posologie, statut, categorie_id)
SELECT v.nom, v.description, v.forme, v.prix, v.composition, v.posologie, 'VALIDE', c.id
FROM (VALUES
  ('Tisane de kinkéliba (démo)',  'Feuilles de kinkéliba séchées, récoltées dans la région de Kayes.', 'Sachet de 100 g', 1500.0,
   'Feuilles de Combretum micranthum', 'Usage traditionnel : une poignée de feuilles pour un litre d''eau, en infusion.', 'Tisanes'),
  ('Tisane de citronnelle (démo)', 'Feuilles de citronnelle séchées.', 'Sachet de 50 g', 1000.0,
   'Feuilles de Cymbopogon citratus', 'Usage traditionnel : infusion de quelques feuilles, le soir.', 'Tisanes'),
  ('Thé de Gambie (démo)',         'Feuilles de Lippia chevalieri séchées.', 'Sachet de 50 g', 1200.0,
   'Feuilles de Lippia chevalieri', 'Usage traditionnel : infusion, sucrée ou non.', 'Tisanes'),
  ('Calices de bissap (démo)',     'Calices d''oseille de Guinée séchés, pour infusion ou jus.', 'Sachet de 200 g', 1500.0,
   'Calices d''Hibiscus sabdariffa', 'Usage traditionnel : décoction des calices, à boire frais.', 'Tisanes'),
  ('Poudre de moringa (démo)',     'Feuilles de moringa séchées à l''ombre et broyées.', 'Pot de 150 g', 2500.0,
   'Feuilles de Moringa oleifera', 'Usage alimentaire : une cuillère à café ajoutée aux plats.', 'Poudres'),
  ('Poudre de pain de singe (démo)', 'Pulpe de fruit de baobab tamisée.', 'Pot de 250 g', 2000.0,
   'Pulpe d''Adansonia digitata', 'Usage alimentaire : délayer dans de l''eau ou du lait.', 'Poudres'),
  ('Beurre de karité pur (démo)',  'Beurre de karité non raffiné, produit par une coopérative de femmes.', 'Pot de 200 g', 2500.0,
   'Beurre de Vitellaria paradoxa', 'Usage externe : appliquer en massage sur peau sèche.', 'Baumes et beurres'),
  ('Jus de gingembre (démo)',      'Gnamakoudji artisanal, à conserver au frais.', 'Bouteille de 50 cl', 1000.0,
   'Rhizome de Zingiber officinale, eau, sucre', 'Boisson traditionnelle, à consommer avec modération.', 'Sirops et boissons'),
  ('Sirop gingembre-citronnelle (démo)', 'Sirop artisanal au gingembre et à la citronnelle.', 'Flacon de 25 cl', 3000.0,
   'Zingiber officinale, Cymbopogon citratus, miel', 'Usage traditionnel : une cuillère à soupe diluée dans de l''eau chaude.', 'Sirops et boissons'),
  ('Pâte de tamarin (démo)',       'Pulpe de tamarin dénoyautée.', 'Pot de 250 g', 1500.0,
   'Pulpe de Tamarindus indica', 'Usage alimentaire : macérer dans de l''eau pour préparer une boisson.', 'Sirops et boissons')
) AS v(nom, description, forme, prix, composition, posologie, categorie)
JOIN categories_produits c ON c.nom = v.categorie;

INSERT INTO compositions_produits (produit_id, plante_id, quantite, unite)
SELECT pr.id, pl.id, v.quantite, v.unite
FROM (VALUES
  ('Tisane de kinkéliba (démo)',         'Combretum micranthum', 100.0, 'g'),
  ('Tisane de citronnelle (démo)',       'Cymbopogon citratus',  50.0,  'g'),
  ('Thé de Gambie (démo)',               'Lippia chevalieri',    50.0,  'g'),
  ('Calices de bissap (démo)',           'Hibiscus sabdariffa',  200.0, 'g'),
  ('Poudre de moringa (démo)',           'Moringa oleifera',     150.0, 'g'),
  ('Poudre de pain de singe (démo)',     'Adansonia digitata',   250.0, 'g'),
  ('Beurre de karité pur (démo)',        'Vitellaria paradoxa',  200.0, 'g'),
  ('Jus de gingembre (démo)',            'Zingiber officinale',  60.0,  'g'),
  ('Sirop gingembre-citronnelle (démo)', 'Zingiber officinale',  40.0,  'g'),
  ('Sirop gingembre-citronnelle (démo)', 'Cymbopogon citratus',  20.0,  'g'),
  ('Pâte de tamarin (démo)',             'Tamarindus indica',    250.0, 'g')
) AS v(produit, plante, quantite, unite)
JOIN produits pr ON pr.nom = v.produit
JOIN plantes pl ON pl.nom_scientifique = v.plante;

INSERT INTO produit_maladies (produit_id, maladie_id)
SELECT DISTINCT cp.produit_id, pm.maladie_id
FROM compositions_produits cp
JOIN plante_maladies pm ON pm.plante_id = cp.plante_id
JOIN produits pr ON pr.id = cp.produit_id
WHERE pr.nom LIKE '%(démo)';

-- -----------------------------------------------------------------------------
-- 4. Officines fictives (statut VALIDEE), localisées pour la carte
-- -----------------------------------------------------------------------------
INSERT INTO localisations (region, cercle, commune, localite, latitude, longitude) VALUES
('District de Bamako', 'Bamako',  'Commune III',      'Bamako-Coura', 12.6440, -8.0020),
('District de Bamako', 'Bamako',  'Commune VI',       'Faladié',      12.6000, -7.9600),
('Ségou',              'Ségou',   'Ségou',            'Ségou',        13.4317, -6.2157),
('Sikasso',            'Sikasso', 'Sikasso',          'Sikasso',      11.3176, -5.6665),
('Kayes',              'Kayes',   'Kayes',            'Kayes',        14.4469, -11.4456);

INSERT INTO pharmacopees (nom, description, telephone, statut, localisation_id)
SELECT v.nom, v.description, v.telephone, 'VALIDEE', l.id
FROM (VALUES
  ('Officine Djiguiya (démo)',      'Officine de pharmacopée traditionnelle fictive, créée pour la démonstration.', '+223 20 00 00 01', 'Bamako-Coura'),
  ('Officine Faso Jigi (démo)',     'Officine de pharmacopée traditionnelle fictive, créée pour la démonstration.', '+223 20 00 00 02', 'Faladié'),
  ('Officine du Fleuve (démo)',     'Officine de pharmacopée traditionnelle fictive, créée pour la démonstration.', '+223 20 00 00 03', 'Ségou'),
  ('Officine Kénédougou (démo)',    'Officine de pharmacopée traditionnelle fictive, créée pour la démonstration.', '+223 20 00 00 04', 'Sikasso'),
  ('Officine du Khasso (démo)',     'Officine de pharmacopée traditionnelle fictive, créée pour la démonstration.', '+223 20 00 00 05', 'Kayes')
) AS v(nom, description, telephone, localite)
JOIN localisations l ON l.localite = v.localite;

-- Disponibilités : chaque officine propose une sélection de produits (prix NULL = prix catalogue)
INSERT INTO disponibilites_produits (pharmacopee_id, produit_id, disponible, prix, quantite_stock, date_miseajour)
SELECT ph.id, pr.id, true, v.prix, v.stock, LOCALTIMESTAMP
FROM (VALUES
  ('Officine Djiguiya (démo)',   'Tisane de kinkéliba (démo)',         NULL::double precision, 40),
  ('Officine Djiguiya (démo)',   'Poudre de moringa (démo)',           NULL, 25),
  ('Officine Djiguiya (démo)',   'Beurre de karité pur (démo)',        NULL, 30),
  ('Officine Djiguiya (démo)',   'Jus de gingembre (démo)',            NULL, 15),
  ('Officine Djiguiya (démo)',   'Calices de bissap (démo)',           NULL, 35),
  ('Officine Faso Jigi (démo)',  'Tisane de citronnelle (démo)',       NULL, 20),
  ('Officine Faso Jigi (démo)',  'Sirop gingembre-citronnelle (démo)', 3200.0, 12),
  ('Officine Faso Jigi (démo)',  'Poudre de pain de singe (démo)',     NULL, 18),
  ('Officine Faso Jigi (démo)',  'Tisane de kinkéliba (démo)',         1600.0, 22),
  ('Officine du Fleuve (démo)',  'Pâte de tamarin (démo)',             NULL, 16),
  ('Officine du Fleuve (démo)',  'Calices de bissap (démo)',           1400.0, 30),
  ('Officine du Fleuve (démo)',  'Thé de Gambie (démo)',               NULL, 14),
  ('Officine Kénédougou (démo)', 'Beurre de karité pur (démo)',        2300.0, 50),
  ('Officine Kénédougou (démo)', 'Poudre de moringa (démo)',           NULL, 20),
  ('Officine Kénédougou (démo)', 'Jus de gingembre (démo)',            NULL, 24),
  ('Officine du Khasso (démo)',  'Tisane de kinkéliba (démo)',         1400.0, 60),
  ('Officine du Khasso (démo)',  'Poudre de pain de singe (démo)',     NULL, 20),
  ('Officine du Khasso (démo)',  'Thé de Gambie (démo)',               NULL, 10)
) AS v(officine, produit, prix, stock)
JOIN pharmacopees ph ON ph.nom = v.officine
JOIN produits pr ON pr.nom = v.produit;

COMMIT;

-- Contrôle (lecture seule) : nombre de lignes chargées
-- SELECT (SELECT count(*) FROM plantes) AS plantes, (SELECT count(*) FROM vertus_plantes) AS usages,
--        (SELECT count(*) FROM produits) AS produits, (SELECT count(*) FROM pharmacopees) AS officines,
--        (SELECT count(*) FROM disponibilites_produits) AS disponibilites;
