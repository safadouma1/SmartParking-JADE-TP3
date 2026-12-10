package smartparking;

import jade.core.AID;
import jade.core.Agent;
import jade.domain.DFService;
import jade.domain.FIPAAgentManagement.DFAgentDescription;
import jade.domain.FIPAAgentManagement.ServiceDescription;
import jade.domain.FIPAException;

import java.util.ArrayList;
import java.util.List;

/**
 * Petits outils partagés par tous les agents.
 *
 * 1) Les noms de "services" publiés dans les pages jaunes de JADE (le DF).
 * 2) Les "conversation-id" : une étiquette mise sur chaque message pour savoir
 *    à quelle discussion il appartient (demande de place, stationnement, départ...).
 * 3) Deux méthodes pour s'inscrire au DF et pour chercher un service.
 */
public final class Services {

    private Services() { }

    // ---- 1) Services publiés dans le DF (pages jaunes) ----
    public static final String SERVICE_PLACE = "parking-spot";
    public static final String SERVICE_MANAGER = "parking-manager";
    public static final String SERVICE_PAYMENT = "parking-payment";
    public static final String SERVICE_ASSISTANT = "parking-assistant";

    // ---- 2) Étiquettes de conversation ----
    public static final String CONV_DEMANDE_PLACE = "demande-place";   // voiture -> manager
    public static final String CONV_STATIONNER = "stationner";         // voiture -> place
    public static final String CONV_DEPART = "depart";                 // manager -> voiture, voiture -> place
    public static final String CONV_PRIX = "prix";                     // voiture -> caisse
    public static final String CONV_TARIF = "tarif";                   // manager -> caisse
    public static final String CONV_ETAT_PLACE = "etat-place";         // place -> manager
    public static final String CONV_PAIEMENT = "paiement";             // voiture -> manager
    public static final String CONV_ASSISTANT = "assistant";           // manager <-> LLMManagerAgent

    // ---- 3) Pages jaunes ----

    /** Inscrit l'agent au DF avec un type de service. */
    public static void inscrire(Agent agent, String typeService) {
        DFAgentDescription dfd = new DFAgentDescription();
        dfd.setName(agent.getAID());
        ServiceDescription sd = new ServiceDescription();
        sd.setType(typeService);
        sd.setName(agent.getLocalName());
        dfd.addServices(sd);
        try {
            DFService.register(agent, dfd);
        } catch (FIPAException e) {
            e.printStackTrace();
        }
    }

    /** Désinscrit l'agent du DF (à appeler dans takeDown()). */
    public static void desinscrire(Agent agent) {
        try {
            DFService.deregister(agent);
        } catch (FIPAException ignored) {
            // déjà désinscrit : rien à faire
        }
    }

    /** Cherche dans le DF tous les agents qui offrent un service. */
    public static List<AID> chercher(Agent agent, String typeService) {
        List<AID> resultat = new ArrayList<>();
        DFAgentDescription modele = new DFAgentDescription();
        ServiceDescription sd = new ServiceDescription();
        sd.setType(typeService);
        modele.addServices(sd);
        try {
            for (DFAgentDescription d : DFService.search(agent, modele)) {
                resultat.add(d.getName());
            }
        } catch (FIPAException e) {
            e.printStackTrace();
        }
        return resultat;
    }

    /** Affiche une ligne dans la console et dans le journal des interfaces (affichage seulement). */
    public static void log(String qui, String texte) {
        String ligne = "[" + qui + "] " + texte;
        System.out.println(ligne);
        smartparking.gui.ParkingFrame.ajouterJournal(ligne);   // fenêtre Swing
        EtatParking.INSTANCE.journal(ligne);                    // page 3D
    }
}
