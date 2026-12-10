package smartparking.model;

import java.util.Locale;

/**
 * Les préférences d'un conducteur, comprises par le LLMManagerAgent puis envoyées dans
 * l'appel d'offres (CFP) du ParkingManagerAgent.
 *
 * Format texte (contenu des messages ACL) : "type=ELECTRIQUE;critere=PROCHE_SORTIE;duree=120"
 */
public class Preferences {

    public static final String PROCHE_ENTREE = "PROCHE_ENTREE";
    public static final String PROCHE_SORTIE = "PROCHE_SORTIE";
    public static final String MOINS_CHER = "MOINS_CHER";

    /** Type de place voulu, ou null = peu importe. */
    public TypePlace type = null;
    public String critere = PROCHE_ENTREE;
    /** Durée prévue, en minutes. */
    public int duree = 60;

    public static Preferences lire(String texte) {
        Preferences p = new Preferences();
        if (texte == null) return p;
        for (String morceau : texte.split(";")) {
            String[] kv = morceau.split("=", 2);
            if (kv.length < 2) continue;
            String v = kv[1].trim();
            switch (kv[0].trim()) {
                case "type": p.type = TypePlace.lire(v); break;
                case "critere": if (!v.isEmpty()) p.critere = v.toUpperCase(Locale.ROOT); break;
                case "duree": try { p.duree = Math.max(1, Integer.parseInt(v)); } catch (NumberFormatException ignored) { } break;
                default: break;
            }
        }
        return p;
    }

    @Override
    public String toString() {
        return "type=" + (type == null ? "ANY" : type.name()) + ";critere=" + critere + ";duree=" + duree;
    }

    /** En français, pour les messages : "électrique, proche de la sortie, 2 h". */
    public String enFrancais() {
        String t = type == null ? "n'importe quelle place" : "place " + type.libelle;
        String c = PROCHE_SORTIE.equals(critere) ? "proche de la sortie" : MOINS_CHER.equals(critere) ? "la moins chère" : "proche de l'entrée";
        String d = duree >= 60 ? (duree / 60) + " h" + (duree % 60 == 0 ? "" : " " + duree % 60) : duree + " min";
        return t + ", " + c + ", " + d;
    }

    /** Vrai si la voiture a des préférences particulières (autre que le choix par défaut). */
    public boolean particulieres() {
        return type != null || !PROCHE_ENTREE.equals(critere);
    }
}
