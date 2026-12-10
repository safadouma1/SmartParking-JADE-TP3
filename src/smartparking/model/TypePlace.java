package smartparking.model;

/**
 * Les 4 types de places du parking, avec leur tarif par quart d'heure.
 * (Les mêmes tarifs sont écrits dans le document RAG "tarifs.md".)
 */
public enum TypePlace {
    STANDARD("standard", 0.500),
    PMR("PMR (personne à mobilité réduite)", 0.250),
    ELECTRIQUE("électrique (borne de recharge)", 0.750),
    COUVERTE("couverte (à l'ombre)", 0.750);

    public final String libelle;
    /** Prix d'un quart d'heure commencé, en dinars (DT). */
    public final double prixQuartHeure;

    TypePlace(String libelle, double prixQuartHeure) {
        this.libelle = libelle;
        this.prixQuartHeure = prixQuartHeure;
    }

    /** Lit un type écrit en texte ("ELECTRIQUE", "pmr"…). Renvoie null pour "ANY" ou une valeur inconnue. */
    public static TypePlace lire(String s) {
        if (s == null) return null;
        try {
            return valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
