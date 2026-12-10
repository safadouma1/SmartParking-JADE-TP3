package smartparking;

import jade.core.Profile;
import jade.core.ProfileImpl;
import jade.core.Runtime;
import jade.wrapper.AgentController;
import jade.wrapper.ContainerController;

/**
 * Point de départ du programme.
 *
 * ÉTAPE 1 : démarrer la plateforme JADE (le "conteneur principal").
 * ÉTAPE 2 : créer les agents qui existent dès le début :
 *           - 1 PaymentAgent (la caisse)
 *           - 10 ParkingSpotAgent (les places)
 *           - 1 LLMManagerAgent (l'assistant intelligent : comprend les demandes, RAG)
 *           - 1 ParkingManagerAgent (le gestionnaire, qui ouvre aussi la fenêtre Swing)
 * Les CarAgent (voitures) sont créés plus tard, quand on clique sur "Ajouter une voiture".
 *
 * Options :
 *   "sniffer" : ouvre en plus le Sniffer de JADE pour voir tous les messages échangés ;
 *   "demo"    : des voitures arrivent et partent toutes seules (démonstration automatique) ;
 *   "3d"      : ouvre aussi l'interface 3D dans le navigateur (http://localhost:8080).
 */
public class Main {

    /** Nombre de places du parking. */
    public static final int NB_PLACES = 10;

    public static void main(String[] args) throws Exception {
        boolean sniffer = false, demo = false, web = false;
        for (String a : args) {
            if (a.equalsIgnoreCase("sniffer")) sniffer = true;
            if (a.equalsIgnoreCase("demo")) demo = true;
            if (a.equalsIgnoreCase("3d") || a.equalsIgnoreCase("web")) web = true;
        }

        // ---- ÉTAPE 1 : la plateforme JADE ----
        Runtime rt = Runtime.instance();
        Profile profil = new ProfileImpl();
        profil.setParameter(Profile.MAIN_HOST, "localhost");
        profil.setParameter(Profile.GUI, "false");          // pas d'interface RMA de JADE par défaut
        ContainerController conteneur = rt.createMainContainer(profil);

        // ---- ÉTAPE 2 : les agents ----
        // La caisse
        AgentController payment = conteneur.createNewAgent("payment", "smartparking.agents.PaymentAgent", null);
        payment.start();

        // Les places : place-1 ... place-10 (le numéro = distance à l'entrée)
        for (int i = 1; i <= NB_PLACES; i++) {
            Object[] arguments = {i};                        // on donne son numéro à chaque place
            AgentController place = conteneur.createNewAgent("place-" + i, "smartparking.agents.ParkingSpotAgent", arguments);
            place.start();
        }

        // L'assistant intelligent (LLM + RAG)
        AgentController assistant = conteneur.createNewAgent("assistant", "smartparking.agents.LLMManagerAgent", null);
        assistant.start();

        // Petite pause pour que les places aient le temps de s'inscrire aux pages jaunes (DF)
        Thread.sleep(500);

        // Le gestionnaire (il ouvre la fenêtre Swing)
        AgentController manager = conteneur.createNewAgent("manager", "smartparking.agents.ParkingManagerAgent",
                new Object[]{demo, web});
        manager.start();

        // Option : le Sniffer de JADE, pour voir les messages en direct
        if (sniffer) {
            AgentController sn = conteneur.createNewAgent("sniffer", "jade.tools.sniffer.Sniffer",
                    new Object[]{"manager;payment;assistant;place-*;car-*"});
            sn.start();
        }
    }
}
