package smartparking;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ce que le manager sait du parking, pour l'AFFICHAGE 3D uniquement.
 *
 * Le ParkingManagerAgent met cet état à jour quand il reçoit des messages JADE
 * (état des places, paiements, tarif). Le serveur Web le lit pour l'envoyer à la page 3D.
 * Aucun agent ne lit cet objet pour prendre une décision : les agents communiquent
 * toujours par messages ACL.
 *
 * Toutes les méthodes sont "synchronized" car l'agent écrit et le serveur Web lit
 * depuis deux threads différents.
 */
public class EtatParking {

    /** L'unique état d'affichage, partagé par le manager et le serveur Web. */
    public static final EtatParking INSTANCE = new EtatParking();

    private final Map<String, String> voitureDeLaPlace = new LinkedHashMap<>();  // place -> voiture
    private final Map<String, Long> depuis = new LinkedHashMap<>();             // place -> heure d'occupation
    private final List<String[]> paiements = new ArrayList<>();                 // {voiture, place, minutes, prix}
    private final Deque<String> journal = new ArrayDeque<>();
    private final Map<String, String[]> chemins = new LinkedHashMap<>();         // voiture -> {aller, retour}
    private final List<Object[]> chat = new ArrayList<>();                       // {role, texte, details}
    private String modeAssistant = "";
    private double total = 0;
    private String tarif = "";
    private long numeroJournal = 0;

    public synchronized void majPlace(String place, boolean occupee, String voiture) {
        if (occupee) {
            if (!voiture.equals(voitureDeLaPlace.get(place))) depuis.put(place, System.currentTimeMillis());
            voitureDeLaPlace.put(place, voiture);
        } else {
            voitureDeLaPlace.remove(place);
            depuis.remove(place);
        }
    }

    public synchronized void ajouterPaiement(String voiture, String place, int minutes, double prix) {
        paiements.add(new String[]{voiture, place, String.valueOf(minutes), String.format(Locale.US, "%.3f", prix)});
        total += prix;
    }

    /** Les chemins A* d'une voiture : de l'entrée à sa place, puis de sa place à la sortie. */
    public synchronized void setChemins(String voiture, List<int[]> aller, List<int[]> retour) {
        chemins.put(voiture, new String[]{smartparking.model.PlanParking.texte(aller), smartparking.model.PlanParking.texte(retour)});
        while (chemins.size() > 60) chemins.remove(chemins.keySet().iterator().next());
    }

    /** Copie de "place -> voiture" (pour l'assistant). */
    public synchronized Map<String, String> voituresParPlace() {
        return new LinkedHashMap<>(voitureDeLaPlace);
    }

    public synchronized void ajouterChat(String role, String texte, List<String> details) {
        chat.add(new Object[]{role, texte, new ArrayList<>(details)});
        while (chat.size() > 40) chat.remove(0);
    }

    public synchronized String modeAssistant() {
        return modeAssistant == null ? "" : modeAssistant;
    }

    public synchronized void setModeAssistant(String mode) {
        modeAssistant = mode;
    }

    public synchronized void setTarif(String t) {
        tarif = t;
    }

    public synchronized void journal(String ligne) {
        journal.addLast(ligne);
        numeroJournal++;
        while (journal.size() > 40) journal.removeFirst();
    }

    /** Tout l'état en JSON (écrit à la main pour rester simple, sans bibliothèque). */
    public synchronized String toJson() {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"nbPlaces\":").append(Main.NB_PLACES).append(',');
        sb.append("\"tarif\":").append(q(tarif)).append(',');
        sb.append(String.format(Locale.US, "\"total\":%.3f,", total));
        sb.append("\"places\":[");
        long maintenant = System.currentTimeMillis();
        for (int i = 1; i <= Main.NB_PLACES; i++) {
            String p = "place-" + i;
            String v = voitureDeLaPlace.get(p);
            if (i > 1) sb.append(',');
            sb.append("{\"nom\":").append(q(p)).append(",\"type\":").append(q(smartparking.model.PlanParking.type(i).name()))
              .append(",\"voiture\":").append(v == null ? "null" : q(v));
            if (v != null) {
                sb.append(",\"minutes\":").append((maintenant - depuis.get(p)) / 1000);
                String[] ch = chemins.get(v);
                if (ch != null) sb.append(",\"aller\":").append(q(ch[0])).append(",\"retour\":").append(q(ch[1]));
            }
            sb.append('}');
        }
        sb.append("],\"paiements\":[");
        for (int i = 0; i < paiements.size(); i++) {
            String[] r = paiements.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"voiture\":").append(q(r[0])).append(",\"place\":").append(q(r[1]))
              .append(",\"minutes\":").append(r[2]).append(",\"prix\":").append(r[3]).append('}');
        }
        sb.append("],\"chemins\":{");
        int ci = 0;
        for (Map.Entry<String, String[]> e : chemins.entrySet()) {
            if (ci++ > 0) sb.append(',');
            sb.append(q(e.getKey())).append(":{\"aller\":").append(q(e.getValue()[0])).append(",\"retour\":").append(q(e.getValue()[1])).append('}');
        }
        sb.append("},\"modeAssistant\":").append(q(modeAssistant)).append(",\"chat\":[");
        for (int i = 0; i < chat.size(); i++) {
            Object[] c = chat.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"role\":").append(q((String) c[0])).append(",\"texte\":").append(q((String) c[1])).append(",\"details\":[");
            @SuppressWarnings("unchecked") List<String> d = (List<String>) c[2];
            for (int j = 0; j < d.size(); j++) { if (j > 0) sb.append(','); sb.append(q(d.get(j))); }
            sb.append("]}");
        }
        sb.append("],\"journalNumero\":").append(numeroJournal).append(",\"journal\":[");
        int k = 0;
        for (String l : journal) {
            if (k++ > 0) sb.append(',');
            sb.append(q(l));
        }
        sb.append("]}");
        return sb.toString();
    }

    /** Met un texte entre guillemets JSON (en échappant les caractères spéciaux). */
    private static String q(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c == '\n') b.append("\\n");
            else if (c < 32) b.append(' ');
            else b.append(c);
        }
        return b.append('"').toString();
    }
}
