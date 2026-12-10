package smartparking.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Le plan du parking, sous forme de grille (7 lignes × 15 colonnes), utilisé par l'algorithme A*.
 *
 * <pre>
 *  col :  0 1 2 3 4 5 6 7 8 9 10 11 12 13 14
 *  ligne 1 :      P1  P2  P3  P4  P5            ← places du haut (colonnes 3, 5, 7, 9, 11)
 *  ligne 2 :  . . . . # . . . . .  # .  .  .  .  ← couloir (# = pilier)
 *  ligne 3 :  E . . . . . . . X .  . .  .  .  S  ← allée principale (E = entrée, S = sortie, X = travaux)
 *  ligne 4 :  . . . . # . . . . .  # .  .  .  .  ← couloir (# = pilier)
 *  ligne 5 :      P6  P7  P8  P9  P10           ← places du bas
 * </pre>
 *
 * Ce sont des données de référence (comme un plan affiché à l'entrée) : tous les agents
 * peuvent les lire, mais l'état des places (libre / occupée) reste connu seulement par
 * chaque ParkingSpotAgent.
 */
public final class PlanParking {

    private PlanParking() { }

    public static final int LIGNES = 7, COLONNES = 15;
    public static final int[] ENTREE = {3, 0};
    public static final int[] SORTIE = {3, 14};
    /** Case en travaux sur l'allée : A* doit la contourner. */
    public static final int[] TRAVAUX = {3, 8};
    public static final int[][] PILIERS = {{2, 4}, {2, 10}, {4, 4}, {4, 10}};

    /** Type de chaque place (index 1 à 10). */
    private static final TypePlace[] TYPES = {null,
        TypePlace.PMR, TypePlace.STANDARD, TypePlace.STANDARD, TypePlace.COUVERTE, TypePlace.ELECTRIQUE,
        TypePlace.PMR, TypePlace.COUVERTE, TypePlace.COUVERTE, TypePlace.STANDARD, TypePlace.ELECTRIQUE};

    public static TypePlace type(int numero) {
        return TYPES[numero];
    }

    public static TypePlace type(String nomPlace) {
        return type(numero(nomPlace));
    }

    public static int numero(String nomPlace) {
        return Integer.parseInt(nomPlace.replace("place-", "").trim());
    }

    /** La case de la place sur la grille : {ligne, colonne}. */
    public static int[] casePlace(int numero) {
        int i = (numero - 1) % 5;
        return new int[]{numero <= 5 ? 1 : 5, 3 + 2 * i};
    }

    /** Vrai si une voiture peut rouler sur la case. */
    public static boolean praticable(int ligne, int col) {
        if (ligne < 0 || col < 0 || ligne >= LIGNES || col >= COLONNES) return false;
        if (ligne < 2 || ligne > 4) return false;                                  // les places ne sont pas des routes
        if (ligne == TRAVAUX[0] && col == TRAVAUX[1]) return false;
        for (int[] p : PILIERS) if (p[0] == ligne && p[1] == col) return false;
        return true;
    }

    /**
     * Règle du parking : une place PMR n'accepte que les voitures PMR.
     * (Utilisée par la place pour répondre à l'appel d'offres, et par l'assistant pour expliquer.)
     */
    public static boolean accepte(int numero, Preferences pref) {
        return type(numero) != TypePlace.PMR || pref.type == TypePlace.PMR;
    }

    /**
     * Le coût d'une place pour des préférences : plus il est petit, mieux la place convient.
     *  - critère "proche de l'entrée" : longueur du chemin A* depuis l'entrée ;
     *  - critère "proche de la sortie" : longueur du chemin A* jusqu'à la sortie ;
     *  - critère "moins cher" : le tarif compte d'abord, puis la distance ;
     *  - +100 si ce n'est pas le type demandé (place de dernier recours) ;
     *  - +20 pour une borne électrique donnée à une voiture non électrique (on garde les bornes).
     */
    public static double coutOffre(int numero, Preferences pref) {
        TypePlace t = type(numero);
        double cout;
        if (Preferences.PROCHE_SORTIE.equals(pref.critere)) cout = longueur(cheminSortie(numero));
        else if (Preferences.MOINS_CHER.equals(pref.critere)) cout = t.prixQuartHeure * 40 + longueur(cheminEntree(numero)) * 0.1;
        else cout = longueur(cheminEntree(numero));
        if (pref.type != null && pref.type != t) cout += 100;
        if (t == TypePlace.ELECTRIQUE && pref.type != TypePlace.ELECTRIQUE) cout += 20;
        return cout;
    }

    /** Chemin A* de l'entrée jusqu'à la place. */
    public static List<int[]> cheminEntree(int numero) {
        return PathFinder.aEtoile(ENTREE, casePlace(numero));
    }

    /** Chemin A* de la place jusqu'à la sortie. */
    public static List<int[]> cheminSortie(int numero) {
        return PathFinder.aEtoile(casePlace(numero), SORTIE);
    }

    /** Longueur (en cases) d'un chemin, ou 999 si aucun chemin. */
    public static int longueur(List<int[]> chemin) {
        return chemin.isEmpty() ? 999 : chemin.size() - 1;
    }

    /** Écrit un chemin en texte : "3,0 3,1 2,1 ...". */
    public static String texte(List<int[]> chemin) {
        StringBuilder sb = new StringBuilder();
        for (int[] c : chemin) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(c[0]).append(',').append(c[1]);
        }
        return sb.toString();
    }

    /** Relit un chemin écrit par texte(). */
    public static List<int[]> lire(String s) {
        List<int[]> res = new ArrayList<>();
        if (s == null || s.isEmpty()) return res;
        for (String c : s.trim().split(" ")) {
            String[] rc = c.split(",");
            res.add(new int[]{Integer.parseInt(rc[0]), Integer.parseInt(rc[1])});
        }
        return res;
    }
}
