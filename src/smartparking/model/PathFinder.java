package smartparking.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * L'algorithme A* (A étoile) : il calcule le plus court chemin sur la grille du parking.
 *
 * Idée simple : on explore d'abord les cases les plus prometteuses, celles pour lesquelles
 *     f = g + h   est le plus petit, avec
 *     g = nombre de cases déjà parcourues depuis le départ,
 *     h = estimation de ce qui reste (distance de Manhattan : |Δligne| + |Δcolonne|).
 * Comme h ne surestime jamais la vraie distance, A* trouve toujours le plus court chemin.
 */
public final class PathFinder {

    private PathFinder() { }

    private static final int[][] DIRECTIONS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};   // haut, bas, gauche, droite

    /** Le plus court chemin de depart à arrivee (cases comprises), ou une liste vide s'il n'y en a pas. */
    public static List<int[]> aEtoile(int[] depart, int[] arrivee) {
        PriorityQueue<int[]> aExplorer = new PriorityQueue<>((a, b) -> a[2] != b[2] ? a[2] - b[2] : a[3] - b[3]);
        Map<Integer, Integer> venuDe = new HashMap<>();        // case -> case précédente
        Map<Integer, Integer> g = new HashMap<>();              // case -> coût depuis le départ
        Set<Integer> fermees = new HashSet<>();

        int d = cle(depart[0], depart[1]);
        g.put(d, 0);
        aExplorer.add(new int[]{depart[0], depart[1], h(depart, arrivee), 0});

        while (!aExplorer.isEmpty()) {
            int[] c = aExplorer.poll();                         // la case avec le plus petit f = g + h
            int k = cle(c[0], c[1]);
            if (fermees.contains(k)) continue;
            if (c[0] == arrivee[0] && c[1] == arrivee[1]) return reconstruire(venuDe, k);
            fermees.add(k);
            for (int[] dir : DIRECTIONS) {
                int nl = c[0] + dir[0], nc = c[1] + dir[1];
                boolean estArrivee = nl == arrivee[0] && nc == arrivee[1];
                if (!estArrivee && !PlanParking.praticable(nl, nc)) continue;   // mur, pilier, travaux, autre place
                int nk = cle(nl, nc);
                int ng = g.get(k) + 1;
                if (ng < g.getOrDefault(nk, Integer.MAX_VALUE)) {
                    g.put(nk, ng);
                    venuDe.put(nk, k);
                    int[] voisin = {nl, nc};
                    aExplorer.add(new int[]{nl, nc, ng + h(voisin, arrivee), ng});
                }
            }
        }
        return new ArrayList<>();                                 // aucun chemin
    }

    /** Heuristique : distance de Manhattan. */
    private static int h(int[] a, int[] b) {
        return Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]);
    }

    private static int cle(int ligne, int col) {
        return ligne * 100 + col;
    }

    private static List<int[]> reconstruire(Map<Integer, Integer> venuDe, int fin) {
        List<int[]> chemin = new ArrayList<>();
        Integer k = fin;
        while (k != null) {
            chemin.add(new int[]{k / 100, k % 100});
            k = venuDe.get(k);
        }
        Collections.reverse(chemin);
        return chemin;
    }
}
