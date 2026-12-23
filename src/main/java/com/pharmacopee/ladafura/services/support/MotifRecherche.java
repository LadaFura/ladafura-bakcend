package com.pharmacopee.ladafura.services.support;

/**
 * Prépare le texte saisi dans une recherche pour un LIKE.
 * Le motif n'est jamais null : PostgreSQL ne sait pas typer lower(null).
 */
public final class MotifRecherche {

    private MotifRecherche() {
    }

    private static boolean estVide(String recherche) {
        return recherche == null || recherche.isBlank();
    }

    /** Les jokers saisis (% et _) sont cherchés tels quels, avec « ! » comme caractère d'échappement. */
    public static String contient(String recherche) {
        String texte = estVide(recherche) ? "" : recherche.trim();
        return "%" + texte.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    /** Pour les téléphones, enregistrés avec ou sans espaces. */
    public static String contientSansEspace(String recherche) {
        return contient(estVide(recherche) ? "" : recherche.replaceAll("\\s+", ""));
    }
}
