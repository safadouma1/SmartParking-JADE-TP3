package smartparking.agents;

import jade.core.AID;
import jade.core.Agent;
import jade.core.behaviours.CyclicBehaviour;
import jade.domain.FIPANames;
import jade.domain.FIPAAgentManagement.FailureException;
import jade.domain.FIPAAgentManagement.RefuseException;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;
import jade.proto.ContractNetResponder;
import smartparking.Services;
import smartparking.model.PlanParking;
import smartparking.model.Preferences;
import smartparking.model.TypePlace;

import java.util.List;
import java.util.Locale;

/**
 * ParkingSpotAgent : une place de parking. Elle sait si elle est LIBRE ou OCCUPÉE.
 *
 * Elle a un TYPE (standard, PMR, électrique, couverte) et connaît ses distances réelles à l'entrée
 * et à la sortie, calculées avec l'algorithme A* (PathFinder).
 *
 * Elle participe à trois discussions :
 *  1) Contract Net (avec le manager) : quand une voiture cherche une place,
 *     - si la place est libre, elle PROPOSE un coût (distance A* + respect des préférences) ;
 *     - si elle est occupée ou réservée, elle REFUSE.
 *     Si le manager ACCEPTE son offre, elle se RÉSERVE pour cette voiture.
 *  2) "stationner" (avec la voiture) : la voiture arrive -> la place devient OCCUPÉE.
 *  3) "depart" (avec la voiture) : la voiture part -> la place redevient LIBRE.
 * À chaque changement, elle prévient le manager (INFORM "etat-place").
 */
public class ParkingSpotAgent extends Agent {

    private enum Etat { LIBRE, RESERVEE, OCCUPEE }

    private int numero;                 // numéro de la place (1 à 10)
    private TypePlace type;             // standard, PMR, électrique ou couverte
    private int distanceEntree;         // longueur du chemin A* depuis l'entrée (en cases)
    private int distanceSortie;         // longueur du chemin A* jusqu'à la sortie
    private Etat etat = Etat.LIBRE;
    private String voiture = null;      // nom de la voiture qui a réservé ou occupé la place

    @Override
    protected void setup() {
        // Le numéro est donné par Main au moment de la création de l'agent
        Object[] args = getArguments();
        numero = (args != null && args.length > 0) ? (Integer) args[0] : 1;
        type = PlanParking.type(numero);
        // La place calcule une fois pour toutes ses distances réelles avec A*
        distanceEntree = PlanParking.longueur(PlanParking.cheminEntree(numero));
        distanceSortie = PlanParking.longueur(PlanParking.cheminSortie(numero));

        Services.inscrire(this, Services.SERVICE_PLACE);

        // ---- Comportement 1 : répondre aux appels d'offres (Contract Net) ----
        MessageTemplate modeleCnp = ContractNetResponder.createMessageTemplate(FIPANames.InteractionProtocol.FIPA_CONTRACT_NET);
        addBehaviour(new ContractNetResponder(this, modeleCnp) {

            /**
             * Le manager envoie un CFP : "qui a une place libre pour car-3, avec ces préférences ?"
             * Contenu du CFP : "car-3;type=ELECTRIQUE;critere=PROCHE_SORTIE;duree=120"
             */
            @Override
            protected ACLMessage handleCfp(ACLMessage cfp) throws RefuseException {
                if (etat != Etat.LIBRE) {
                    throw new RefuseException("place-non-libre");       // -> le manager reçoit un REFUSE
                }
                String[] parties = cfp.getContent().split(";", 2);
                Preferences pref = Preferences.lire(parties.length > 1 ? parties[1] : "");
                // Règle du parking : une place PMR n'accepte que les voitures PMR
                if (!PlanParking.accepte(numero, pref)) {
                    throw new RefuseException("place-reservee-PMR");
                }
                double cout = calculerCout(pref);
                ACLMessage offre = cfp.createReply();
                offre.setPerformative(ACLMessage.PROPOSE);
                offre.setContent(String.format(Locale.US, "%.1f", cout) + ";" + type.name());   // offre = coût ; type
                return offre;
            }

            /** Le manager a choisi notre offre : on réserve la place pour la voiture. */
            @Override
            protected ACLMessage handleAcceptProposal(ACLMessage cfp, ACLMessage offre, ACLMessage accept)
                    throws FailureException {
                if (etat != Etat.LIBRE) {
                    throw new FailureException("place-deja-prise");     // -> le manager reçoit un FAILURE
                }
                etat = Etat.RESERVEE;
                voiture = cfp.getContent().split(";")[0];                // le CFP commence par le nom de la voiture
                Services.log(getLocalName(), "Réservée pour " + voiture);
                prevenirManager();
                ACLMessage confirmation = accept.createReply();
                confirmation.setPerformative(ACLMessage.INFORM);
                confirmation.setContent(getLocalName());
                return confirmation;
            }

            @Override
            protected void handleRejectProposal(ACLMessage cfp, ACLMessage offre, ACLMessage reject) {
                // Notre offre n'a pas été retenue : rien à faire, on reste libre
            }
        });

        // ---- Comportement 2 : la voiture se gare ou s'en va ----
        addBehaviour(new CyclicBehaviour(this) {
            @Override
            public void action() {
                MessageTemplate modele = MessageTemplate.or(
                        MessageTemplate.MatchConversationId(Services.CONV_STATIONNER),
                        MessageTemplate.MatchConversationId(Services.CONV_DEPART));
                ACLMessage msg = receive(modele);
                if (msg == null) {
                    block();
                    return;
                }
                String qui = msg.getSender().getLocalName();
                ACLMessage reponse = msg.createReply();

                if (Services.CONV_STATIONNER.equals(msg.getConversationId())) {
                    // La voiture demande à se garer : seulement si la place lui est réservée
                    if (etat == Etat.RESERVEE && qui.equals(voiture)) {
                        etat = Etat.OCCUPEE;
                        reponse.setPerformative(ACLMessage.INFORM);
                        reponse.setContent("garee");
                        Services.log(getLocalName(), "Occupée par " + qui);
                        prevenirManager();
                    } else {
                        reponse.setPerformative(ACLMessage.REFUSE);
                        reponse.setContent("place-non-reservee-pour-vous");
                    }
                } else {
                    // La voiture part : la place redevient libre
                    if (qui.equals(voiture)) {
                        etat = Etat.LIBRE;
                        voiture = null;
                        reponse.setPerformative(ACLMessage.INFORM);
                        reponse.setContent("liberee");
                        Services.log(getLocalName(), qui + " est partie : place LIBRE");
                        prevenirManager();
                    } else {
                        reponse.setPerformative(ACLMessage.REFUSE);
                        reponse.setContent("vous-n-etes-pas-ici");
                    }
                }
                send(reponse);
            }
        });
    }

    /** Le coût proposé dans l'offre (voir PlanParking.coutOffre : distance A* + respect des préférences). */
    private double calculerCout(Preferences pref) {
        return PlanParking.coutOffre(numero, pref);
    }

    /** Envoie l'état de la place au manager : "LIBRE", "RESERVEE;car-3" ou "OCCUPEE;car-3". */
    private void prevenirManager() {
        List<AID> managers = Services.chercher(this, Services.SERVICE_MANAGER);
        if (managers.isEmpty()) return;
        ACLMessage info = new ACLMessage(ACLMessage.INFORM);
        info.setConversationId(Services.CONV_ETAT_PLACE);
        info.setContent(etat == Etat.LIBRE ? "LIBRE" : etat + ";" + voiture);   // "RESERVEE;car-3" ou "OCCUPEE;car-3"
        for (AID m : managers) info.addReceiver(m);
        send(info);
    }

    @Override
    protected void takeDown() {
        Services.desinscrire(this);
    }
}
