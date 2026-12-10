package smartparking.agents;

import jade.core.AID;
import jade.core.Agent;
import jade.core.behaviours.CyclicBehaviour;
import jade.core.behaviours.OneShotBehaviour;
import jade.lang.acl.ACLMessage;
import smartparking.Services;
import smartparking.model.PlanParking;
import smartparking.model.Preferences;

import java.util.List;
import java.util.Locale;

/**
 * CarAgent : une voiture qui cherche une place.
 *
 * Sa vie, étape par étape :
 *  1. Elle arrive (l'agent est créé) et demande une place au manager, avec
 *     ses préférences : type de place, critère, durée                     (REQUEST "demande-place")
 *  2. Le manager répond : "va à la place-3 par ce chemin A*" (INFORM) ou "complet" (REFUSE)
 *  3. Elle va se garer : elle prévient la place                            (REQUEST "stationner")
 *  4. La place confirme : la voiture est garée, on note l'heure d'arrivée (INFORM)
 *  5. Quand le manager lui dit de partir (REQUEST "depart"), elle demande
 *     son prix à la caisse                                                 (REQUEST "prix")
 *  6. La caisse répond le prix                                             (INFORM)
 *  7. Elle libère la place                                                 (REQUEST "depart" à la place)
 *  8. Elle informe le manager de son paiement, puis disparaît              (INFORM "paiement")
 */
public class CarAgent extends Agent {

    private AID manager;
    private Preferences preferences;   // type de place, critère, durée (donnés par l'assistant IA, ou par défaut)
    private AID caisse;
    private String place = null;       // nom de la place obtenue, ex. "place-3"
    private long heureArrivee;         // moment où la voiture s'est garée (en millisecondes)
    private int minutes;               // durée de stationnement
    private double prix;               // prix payé

    @Override
    protected void setup() {
        // ---- Les préférences de la voiture (argument donné à la création, sinon : par défaut) ----
        Object[] args = getArguments();
        preferences = Preferences.lire(args != null && args.length > 0 ? String.valueOf(args[0]) : null);

        // ---- Étape 1 : trouver le manager et la caisse dans les pages jaunes ----
        List<AID> managers = Services.chercher(this, Services.SERVICE_MANAGER);
        List<AID> caisses = Services.chercher(this, Services.SERVICE_PAYMENT);
        if (managers.isEmpty() || caisses.isEmpty()) {
            Services.log(getLocalName(), "Pas de manager ou de caisse : je repars.");
            doDelete();
            return;
        }
        manager = managers.get(0);
        caisse = caisses.get(0);

        // ---- Étape 1 (suite) : demander une place ----
        addBehaviour(new OneShotBehaviour(this) {
            @Override
            public void action() {
                ACLMessage demande = new ACLMessage(ACLMessage.REQUEST);
                demande.addReceiver(manager);
                demande.setConversationId(Services.CONV_DEMANDE_PLACE);
                demande.setContent(preferences.toString());          // ex. "type=ELECTRIQUE;critere=PROCHE_SORTIE;duree=120"
                send(demande);
                Services.log(getLocalName(), "J'arrive et je demande une place au manager"
                        + (preferences.particulieres() ? " (préférences : " + preferences.enFrancais() + ")." : "."));
            }
        });

        // ---- Étapes 2 à 8 : réagir aux réponses ----
        addBehaviour(new CyclicBehaviour(this) {
            @Override
            public void action() {
                ACLMessage msg = receive();
                if (msg == null) {
                    block();
                    return;
                }
                String conv = msg.getConversationId() == null ? "" : msg.getConversationId();
                int perf = msg.getPerformative();

                // Étape 2 : réponse du manager à ma demande de place
                if (conv.equals(Services.CONV_DEMANDE_PLACE)) {
                    if (perf == ACLMessage.INFORM) {
                        String[] parties = msg.getContent().split(";", 2);      // "place-3;3,0 3,1 2,1 ..."
                        place = parties[0];
                        int cases = parties.length > 1 ? PlanParking.longueur(PlanParking.lire(parties[1])) : 0;
                        Services.log(getLocalName(), "Le manager m'attribue " + place + ". J'y vais (" + cases + " cases à parcourir).");
                        // Étape 3 : prévenir la place que je me gare
                        ACLMessage garer = new ACLMessage(ACLMessage.REQUEST);
                        garer.addReceiver(new AID(place, AID.ISLOCALNAME));
                        garer.setConversationId(Services.CONV_STATIONNER);
                        garer.setContent("je-me-gare");
                        send(garer);
                    } else if (perf == ACLMessage.REFUSE) {
                        Services.log(getLocalName(), "Parking complet : je repars.");
                        doDelete();
                    }
                }
                // Étape 4 : la place confirme que je suis garée
                else if (conv.equals(Services.CONV_STATIONNER) && perf == ACLMessage.INFORM) {
                    heureArrivee = System.currentTimeMillis();
                    Services.log(getLocalName(), "Je suis garée à " + place + ".");
                }
                // Étape 5 : le manager me demande de partir
                else if (conv.equals(Services.CONV_DEPART) && perf == ACLMessage.REQUEST) {
                    ACLMessage ok = msg.createReply();
                    ok.setPerformative(ACLMessage.AGREE);
                    send(ok);
                    // durée : 1 seconde réelle = 1 minute
                    if (heureArrivee == 0) heureArrivee = System.currentTimeMillis(); // pas encore garée
                    minutes = (int) ((System.currentTimeMillis() - heureArrivee) / 1000);
                    if (minutes < 1) minutes = 1;
                    ACLMessage demandePrix = new ACLMessage(ACLMessage.REQUEST);
                    demandePrix.addReceiver(caisse);
                    demandePrix.setConversationId(Services.CONV_PRIX);
                    demandePrix.setContent(minutes + ";" + place);          // la durée et la place (le prix dépend du type)
                    send(demandePrix);
                    Services.log(getLocalName(), "Je pars après " + minutes + " min : je demande mon prix à la caisse.");
                }
                // Étape 6 : la caisse donne le prix -> Étape 7 : je libère la place
                else if (conv.equals(Services.CONV_PRIX) && perf == ACLMessage.INFORM) {
                    prix = Double.parseDouble(msg.getContent());
                    Services.log(getLocalName(), String.format(Locale.FRANCE, "Je paie %.3f DT.", prix));
                    ACLMessage liberer = new ACLMessage(ACLMessage.REQUEST);
                    liberer.addReceiver(new AID(place, AID.ISLOCALNAME));
                    liberer.setConversationId(Services.CONV_DEPART);
                    liberer.setContent("je-pars");
                    send(liberer);
                }
                // Étape 8 : la place est libérée -> j'informe le manager et je disparais
                else if (conv.equals(Services.CONV_DEPART) && perf == ACLMessage.INFORM) {
                    ACLMessage paiement = new ACLMessage(ACLMessage.INFORM);
                    paiement.addReceiver(manager);
                    paiement.setConversationId(Services.CONV_PAIEMENT);
                    paiement.setContent(place + ";" + minutes + ";" + String.format(Locale.US, "%.3f", prix));
                    send(paiement);
                    Services.log(getLocalName(), "Au revoir !");
                    doDelete();   // l'agent voiture est supprimé de la plateforme
                }
            }
        });
    }
}
