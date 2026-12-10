package smartparking.agents;

import jade.core.Agent;
import jade.core.behaviours.CyclicBehaviour;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;
import smartparking.Services;
import smartparking.model.PlanParking;
import smartparking.model.TypePlace;

import java.util.Locale;

/**
 * PaymentAgent : la caisse du parking. Il calcule le prix à payer.
 *
 * Tarif : par quart d'heure commencé, selon le type de place (voir TypePlace et le document RAG "tarifs.md") :
 *   standard 0,500 DT · PMR 0,250 DT · électrique 0,750 DT (recharge incluse) · couverte 0,750 DT.
 * Dans la simulation, 1 seconde réelle = 1 minute de stationnement.
 *
 * Il répond à deux sortes de messages :
 *  - REQUEST  "prix"  (contenu = "minutes;place", ex. "45;place-3")  ->  INFORM  (contenu = prix, ex. "1.500")
 *  - QUERY_REF "tarif"                                ->  INFORM  (contenu = texte du tarif)
 */
public class PaymentAgent extends Agent {

    public static final double PRIX_QUART_HEURE = 0.5;   // en dinars (DT)

    @Override
    protected void setup() {
        // 1) On s'inscrit aux pages jaunes pour que les voitures et le manager nous trouvent
        Services.inscrire(this, Services.SERVICE_PAYMENT);
        Services.log(getLocalName(), "Caisse ouverte. " + texteTarif());

        // 2) Un comportement cyclique : il tourne en boucle et traite les messages reçus
        addBehaviour(new CyclicBehaviour(this) {
            @Override
            public void action() {
                // On ne lit que les messages "prix" ou "tarif"
                MessageTemplate modele = MessageTemplate.or(
                        MessageTemplate.MatchConversationId(Services.CONV_PRIX),
                        MessageTemplate.MatchConversationId(Services.CONV_TARIF));
                ACLMessage msg = receive(modele);
                if (msg == null) {   // aucun message : on s'endort jusqu'au prochain
                    block();
                    return;
                }
                ACLMessage reponse = msg.createReply();
                if (msg.getPerformative() == ACLMessage.REQUEST && Services.CONV_PRIX.equals(msg.getConversationId())) {
                    // --- calcul du prix ---
                    String[] parties = msg.getContent().trim().split(";");
                    int minutes = Integer.parseInt(parties[0]);
                    TypePlace type = parties.length > 1 ? PlanParking.type(parties[1]) : TypePlace.STANDARD;
                    double prix = calculerPrix(minutes, type);
                    reponse.setPerformative(ACLMessage.INFORM);
                    reponse.setContent(String.format(Locale.US, "%.3f", prix));
                    Services.log(getLocalName(), msg.getSender().getLocalName() + " : " + minutes + " min -> "
                            + String.format(Locale.FRANCE, "%.3f DT", prix) + " (place " + type.name().toLowerCase() + ")");
                } else if (msg.getPerformative() == ACLMessage.QUERY_REF) {
                    // --- demande du tarif ---
                    reponse.setPerformative(ACLMessage.INFORM);
                    reponse.setContent(texteTarif());
                } else {
                    reponse.setPerformative(ACLMessage.NOT_UNDERSTOOD);
                }
                send(reponse);
            }
        });
    }

    /** Le calcul du prix : un quart d'heure commencé est dû, au tarif du type de place. */
    public static double calculerPrix(int minutes, TypePlace type) {
        int quarts = (int) Math.ceil(minutes / 15.0);   // ex. 20 min -> 2 quarts d'heure
        if (quarts < 1) quarts = 1;                     // minimum : 1 quart d'heure
        return quarts * (type == null ? PRIX_QUART_HEURE : type.prixQuartHeure);
    }

    /** Prix d'une place standard. */
    public static double calculerPrix(int minutes) {
        return calculerPrix(minutes, TypePlace.STANDARD);
    }

    private static String texteTarif() {
        return "Tarif par quart d'heure commencé : standard 0,500 DT · PMR 0,250 DT · électrique 0,750 DT · "
                + "couverte 0,750 DT. Simulation : 1 seconde = 1 minute.";
    }

    @Override
    protected void takeDown() {
        Services.desinscrire(this);
    }
}
