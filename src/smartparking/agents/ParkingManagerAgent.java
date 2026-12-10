package smartparking.agents;

import jade.core.AID;
import jade.core.behaviours.CyclicBehaviour;
import jade.core.behaviours.OneShotBehaviour;
import jade.core.behaviours.TickerBehaviour;
import jade.domain.FIPANames;
import jade.gui.GuiAgent;
import jade.gui.GuiEvent;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;
import jade.proto.ContractNetInitiator;
import jade.wrapper.AgentController;
import smartparking.EtatParking;
import smartparking.Services;
import smartparking.gui.ParkingFrame;
import smartparking.llm.Json;
import smartparking.model.PlanParking;
import smartparking.model.Preferences;
import smartparking.model.TypePlace;
import smartparking.web.Web3DServer;

import javax.swing.SwingUtilities;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Vector;

/**
 * ParkingManagerAgent : le gestionnaire du parking. Il attribue une place libre à chaque voiture.
 *
 * Il fait 4 choses :
 *  1) Il reçoit les demandes de place des voitures et les met dans une file d'attente.
 *  2) Pour chaque demande, il lance un APPEL D'OFFRES (Contract Net) vers toutes les places :
 *       CFP -> les places libres PROPOSENT leur distance, les autres REFUSENT
 *       -> il ACCEPTE la place la plus proche de l'entrée et REJETTE les autres
 *       -> il répond à la voiture : "va à la place-X" (ou "complet").
 *  3) Il reçoit l'état des places et les paiements, et met la fenêtre à jour.
 *  4) C'est aussi un GuiAgent : les boutons de la fenêtre (et de la page 3D) lui envoient
 *     des "GuiEvent" (Ajouter une voiture, Quitter le parking).
 *  5) Option "3d" : il démarre un petit serveur Web pour l'interface 3D (http://localhost:8080).
 *  6) Il transmet les questions de l'utilisateur au LLMManagerAgent (REQUEST "assistant") et,
 *     si l'assistant demande une réservation, il crée la voiture avec les préférences comprises.
 *  7) Pour chaque place attribuée, il calcule le chemin réel avec A* (entrée -> place -> sortie).
 */
public class ParkingManagerAgent extends GuiAgent {

    // Types d'événements envoyés par la fenêtre
    public static final int EVT_AJOUTER_VOITURE = 1;
    public static final int EVT_QUITTER = 2;
    public static final int EVT_QUESTION = 3;     // une question écrite à l'assistant IA

    private ParkingFrame fenetre;
    private final EtatParking etat = EtatParking.INSTANCE;   // ce qu'affiche la page 3D
    private int compteurVoitures = 0;

    /** File des demandes de place en attente (le message REQUEST de chaque voiture). */
    private final Deque<ACLMessage> fileDemandes = new ArrayDeque<>();
    /** Vrai pendant un appel d'offres : on en fait un seul à la fois pour ne jamais donner 2 fois la même place. */
    private boolean appelEnCours = false;

    @Override
    protected void setup() {
        Services.inscrire(this, Services.SERVICE_MANAGER);

        // ---- Ouvrir la fenêtre Swing (dans le thread de Swing) ----
        final ParkingManagerAgent moi = this;
        try {
            SwingUtilities.invokeAndWait(() -> fenetre = new ParkingFrame(moi));
        } catch (Exception e) {
            e.printStackTrace();
        }
        Services.log(getLocalName(), "Parking ouvert : " + Services.chercher(this, Services.SERVICE_PLACE).size() + " places.");

        // ---- Demander le tarif à la caisse (QUERY_REF) pour l'afficher ----
        addBehaviour(new OneShotBehaviour(this) {
            @Override
            public void action() {
                List<AID> caisses = Services.chercher(myAgent, Services.SERVICE_PAYMENT);
                if (caisses.isEmpty()) return;
                ACLMessage q = new ACLMessage(ACLMessage.QUERY_REF);
                q.addReceiver(caisses.get(0));
                q.setConversationId(Services.CONV_TARIF);
                q.setContent("tarif");
                send(q);
            }
        });

        // ---- Option 3D : démarrer le serveur Web et ouvrir le navigateur ----
        Object[] args = getArguments();
        if (args != null && args.length > 1 && Boolean.TRUE.equals(args[1])) {
            try {
                new Web3DServer(this, etat).demarrer(8080);
                Services.log(getLocalName(), "Interface 3D : ouvrez http://localhost:8080");
                if (java.awt.Desktop.isDesktopSupported()
                        && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                    java.awt.Desktop.getDesktop().browse(new java.net.URI("http://localhost:8080"));
                }
            } catch (Exception e) {
                Services.log(getLocalName(), "Serveur 3D impossible (port 8080 occupé ?) : " + e.getMessage());
            }
        }

        // ---- Mode démonstration : des voitures arrivent et partent toutes seules ----
        if (args != null && args.length > 0 && Boolean.TRUE.equals(args[0])) {
            final Random hasard = new Random(7);
            addBehaviour(new TickerBehaviour(this, 1500) {
                @Override
                protected void onTick() {
                    // les 12 premiers tours : une voiture arrive (le parking n'a que 10 places !)
                    // ensuite : on garde entre 5 et 10 voitures, avec des arrivées et des départs au hasard
                    int occupees = fenetre.nombreOccupees();
                    if (getTickCount() <= 12 || occupees < 5 || (occupees < 10 && hasard.nextInt(10) < 5)
                            || (occupees == 10 && hasard.nextInt(10) < 2)) {
                        GuiEvent ev = new GuiEvent(this, EVT_AJOUTER_VOITURE);
                        int r = hasard.nextInt(10);                 // quelques voitures avec des préférences
                        if (r == 0) ev.addParameter("type=ELECTRIQUE;critere=PROCHE_SORTIE;duree=60");
                        else if (r == 1) ev.addParameter("type=PMR;critere=PROCHE_ENTREE;duree=45");
                        else if (r == 2) ev.addParameter("type=COUVERTE;critere=PROCHE_ENTREE;duree=90");
                        onGuiEvent(ev);
                    } else {
                        String partante = fenetre.voitureAuHasard(hasard);
                        if (partante != null) {
                            GuiEvent ev = new GuiEvent(this, EVT_QUITTER);
                            ev.addParameter(partante);
                            onGuiEvent(ev);
                        }
                    }
                }
            });
        }

        // ---- Recevoir les messages des voitures, des places et de la caisse ----
        // Attention : on ne lit QUE nos conversations, pour ne pas voler les messages du Contract Net.
        final MessageTemplate modele = MessageTemplate.or(
                MessageTemplate.or(MessageTemplate.MatchConversationId(Services.CONV_DEMANDE_PLACE),
                        MessageTemplate.MatchConversationId(Services.CONV_ETAT_PLACE)),
                MessageTemplate.or(MessageTemplate.MatchConversationId(Services.CONV_PAIEMENT),
                        MessageTemplate.or(MessageTemplate.MatchConversationId(Services.CONV_TARIF),
                                MessageTemplate.or(MessageTemplate.MatchConversationId(Services.CONV_DEPART),
                                        MessageTemplate.MatchConversationId(Services.CONV_ASSISTANT)))));

        addBehaviour(new CyclicBehaviour(this) {
            @Override
            public void action() {
                ACLMessage msg = receive(modele);
                if (msg == null) {
                    block();
                    return;
                }
                String conv = msg.getConversationId();
                String qui = msg.getSender().getLocalName();

                if (Services.CONV_DEMANDE_PLACE.equals(conv) && msg.getPerformative() == ACLMessage.REQUEST) {
                    // 1) Une voiture demande une place : on la met dans la file
                    fileDemandes.addLast(msg);
                    lancerAppelSuivant();
                } else if (Services.CONV_ETAT_PLACE.equals(conv)) {
                    // 3) Une place a changé d'état : "LIBRE", "RESERVEE;car-3" ou "OCCUPEE;car-3"
                    String[] parties = msg.getContent().split(";");
                    String statut = parties[0];
                    boolean occupee = !statut.equals("LIBRE");          // réservée = déjà prise (rouge)
                    String voiture = occupee && parties.length > 1 ? parties[1] : null;
                    etat.majPlace(qui, occupee, voiture);
                    SwingUtilities.invokeLater(() -> fenetre.majPlace(qui, statut, voiture));
                } else if (Services.CONV_PAIEMENT.equals(conv)) {
                    // 3) Une voiture est partie et a payé : "place-3;45;1.500"
                    String[] p = msg.getContent().split(";");
                    String place = p[0];
                    int minutes = Integer.parseInt(p[1]);
                    double prix = Double.parseDouble(p[2]);
                    Services.log(getLocalName(), qui + " a quitté " + place + " et payé " + p[2] + " DT.");
                    etat.ajouterPaiement(qui, place, minutes, prix);
                    SwingUtilities.invokeLater(() -> fenetre.ajouterPaiement(qui, place, minutes, prix));
                } else if (Services.CONV_TARIF.equals(conv) && msg.getPerformative() == ACLMessage.INFORM) {
                    String tarif = msg.getContent();
                    etat.setTarif(tarif);
                    SwingUtilities.invokeLater(() -> fenetre.afficherTarif(tarif));
                } else if (Services.CONV_ASSISTANT.equals(conv) && msg.getPerformative() == ACLMessage.INFORM) {
                    recevoirReponseAssistant(msg);
                }
                // les AGREE des voitures (conversation "depart") sont simplement ignorés
            }
        });
    }

    /** 2) Lancer un appel d'offres (Contract Net) pour la prochaine voiture de la file. */
    private void lancerAppelSuivant() {
        if (appelEnCours || fileDemandes.isEmpty()) return;
        final ACLMessage demande = fileDemandes.pollFirst();
        final String voiture = demande.getSender().getLocalName();

        List<AID> places = Services.chercher(this, Services.SERVICE_PLACE);
        ACLMessage cfp = new ACLMessage(ACLMessage.CFP);
        for (AID p : places) cfp.addReceiver(p);
        cfp.setProtocol(FIPANames.InteractionProtocol.FIPA_CONTRACT_NET);
        Preferences pref = Preferences.lire(demande.getContent());      // préférences envoyées par la voiture
        cfp.setContent(voiture + ";" + pref);                           // "car-3;type=...;critere=...;duree=..."
        cfp.setReplyByDate(new Date(System.currentTimeMillis() + 2000)); // les places ont 2 s pour répondre
        appelEnCours = true;
        Services.log(getLocalName(), "Appel d'offres (CFP) à " + places.size() + " places pour " + voiture
                + (pref.particulieres() ? " (préférences : " + pref.enFrancais() + ")." : "."));

        addBehaviour(new ContractNetInitiator(this, cfp) {

            /** Toutes les réponses sont arrivées : on choisit l'offre au plus petit coût. */
            @Override
            @SuppressWarnings({"rawtypes", "unchecked"})
            protected void handleAllResponses(Vector reponses, Vector acceptations) {
                ACLMessage meilleure = null;
                double meilleurCout = Double.MAX_VALUE;
                int nbOffres = 0;
                for (Object o : reponses) {
                    ACLMessage r = (ACLMessage) o;
                    if (r.getPerformative() == ACLMessage.PROPOSE) {
                        nbOffres++;
                        double cout = Double.parseDouble(r.getContent().split(";")[0]);   // "4.0;STANDARD"
                        // plus petit coût ; en cas d'égalité, le plus petit numéro de place (résultat reproductible)
                        if (cout < meilleurCout || (cout == meilleurCout && meilleure != null
                                && PlanParking.numero(r.getSender().getLocalName()) < PlanParking.numero(meilleure.getSender().getLocalName()))) {
                            meilleurCout = cout;
                            meilleure = r;
                        }
                    }
                }
                // ACCEPT pour la meilleure offre, REJECT pour les autres
                for (Object o : reponses) {
                    ACLMessage r = (ACLMessage) o;
                    if (r.getPerformative() != ACLMessage.PROPOSE) continue;
                    ACLMessage decision = r.createReply();
                    decision.setPerformative(r == meilleure ? ACLMessage.ACCEPT_PROPOSAL : ACLMessage.REJECT_PROPOSAL);
                    acceptations.add(decision);
                }
                if (meilleure == null) {
                    // Aucune place libre : on répond REFUSE à la voiture
                    Services.log(getLocalName(), "Aucune offre : parking complet pour " + voiture + ".");
                    ACLMessage refus = demande.createReply();
                    refus.setPerformative(ACLMessage.REFUSE);
                    refus.setContent("complet");
                    send(refus);
                    SwingUtilities.invokeLater(() -> fenetre.parkingComplet(voiture));
                } else {
                    Services.log(getLocalName(), nbOffres + " offres reçues. Meilleure : "
                            + meilleure.getSender().getLocalName() + " (coût " + String.format(Locale.FRANCE, "%.1f", meilleurCout) + ").");
                }
            }

            /** La place choisie confirme sa réservation : on donne la place à la voiture. */
            @Override
            protected void handleInform(ACLMessage inform) {
                String place = inform.getSender().getLocalName();
                // PathFinder (A*) : le chemin réel de l'entrée jusqu'à la place, puis de la place à la sortie
                int n = PlanParking.numero(place);
                List<int[]> aller = PlanParking.cheminEntree(n);
                List<int[]> retour = PlanParking.cheminSortie(n);
                ACLMessage reponse = demande.createReply();
                reponse.setPerformative(ACLMessage.INFORM);
                reponse.setContent(place + ";" + PlanParking.texte(aller));      // la place + le chemin à suivre
                send(reponse);
                Services.log(getLocalName(), voiture + " -> " + place + " (" + PlanParking.type(n).name()
                        + ", chemin A* : " + PlanParking.longueur(aller) + " cases)");
                etat.setChemins(voiture, aller, retour);
                SwingUtilities.invokeLater(() -> fenetre.placeAttribuee(voiture, place, aller));
            }

            /** La place n'était finalement plus libre : on remet la voiture en tête de file. */
            @Override
            protected void handleFailure(ACLMessage failure) {
                Services.log(getLocalName(), "Échec de réservation, nouvel essai pour " + voiture + ".");
                fileDemandes.addFirst(demande);
            }

            /** Fin de l'appel d'offres : on passe à la voiture suivante. */
            @Override
            public int onEnd() {
                appelEnCours = false;
                lancerAppelSuivant();
                return super.onEnd();
            }
        });
    }

    /** 4) Les boutons de la fenêtre arrivent ici (dans le thread de l'agent). */
    @Override
    protected void onGuiEvent(GuiEvent ev) {
        if (ev.getType() == EVT_AJOUTER_VOITURE) {
            // Créer un nouvel agent voiture dans le même conteneur JADE
            compteurVoitures++;
            String nom = "car-" + compteurVoitures;
            Object[] prefs = ev.getAllParameter().hasNext() ? new Object[]{ev.getParameter(0)} : null;   // préférences éventuelles
            try {
                AgentController voiture = getContainerController().createNewAgent(nom, "smartparking.agents.CarAgent", prefs);
                voiture.start();
            } catch (Exception e) {
                Services.log(getLocalName(), "Impossible de créer " + nom + " : " + e.getMessage());
            }
        } else if (ev.getType() == EVT_QUITTER) {
            // Demander à la voiture choisie de partir
            String nom = (String) ev.getParameter(0);
            ACLMessage depart = new ACLMessage(ACLMessage.REQUEST);
            depart.addReceiver(new AID(nom, AID.ISLOCALNAME));
            depart.setConversationId(Services.CONV_DEPART);
            depart.setContent("veuillez-partir");
            send(depart);
            Services.log(getLocalName(), "Demande de départ envoyée à " + nom + ".");
        } else if (ev.getType() == EVT_QUESTION) {
            poserQuestion((String) ev.getParameter(0));
        }
    }

    // =====================================================================================
    //  L'assistant IA : le manager transmet la question au LLMManagerAgent (message ACL)
    // =====================================================================================

    /** Envoie la question au LLMManagerAgent, avec l'état actuel des places (le LLM n'a pas d'autre accès). */
    private void poserQuestion(String question) {
        etat.ajouterChat("user", question, new ArrayList<>());
        SwingUtilities.invokeLater(() -> fenetre.ajouterChat("user", question, new ArrayList<>()));
        List<AID> assistants = Services.chercher(this, Services.SERVICE_ASSISTANT);
        if (assistants.isEmpty()) {
            List<String> rien = new ArrayList<>();
            etat.ajouterChat("assistant", "L'assistant IA n'est pas démarré.", rien);
            SwingUtilities.invokeLater(() -> fenetre.ajouterChat("assistant", "L'assistant IA n'est pas démarré.", rien));
            return;
        }
        List<Object> places = new ArrayList<>();
        Map<String, String> occ = etat.voituresParPlace();
        for (int i = 1; i <= smartparking.Main.NB_PLACES; i++) {
            String v = occ.get("place-" + i);
            places.add(Json.obj("nom", "place-" + i, "type", PlanParking.type(i).name(), "libre", v == null,
                    "voiture", v == null ? "" : v));
        }
        ACLMessage req = new ACLMessage(ACLMessage.REQUEST);
        req.addReceiver(assistants.get(0));
        req.setConversationId(Services.CONV_ASSISTANT);
        req.setContent(Json.stringify(Json.obj("question", question, "places", places)));
        send(req);
        Services.log(getLocalName(), "Question transmise à l'assistant : « " + question + " »");
    }

    /** La réponse de l'assistant : un texte, son raisonnement, et peut-être une réservation à faire. */
    @SuppressWarnings("unchecked")
    private void recevoirReponseAssistant(ACLMessage msg) {
        Map<String, Object> r = Json.parseObject(msg.getContent());
        String texte = Json.getString(r, "reponse", "");
        List<String> details = new ArrayList<>();
        for (Object o : Json.getList(r, "raisonnement")) details.add(String.valueOf(o));
        etat.ajouterChat("assistant", texte, details);
        SwingUtilities.invokeLater(() -> fenetre.ajouterChat("assistant", texte, details));
        Object action = r.get("reserver");
        if (action instanceof String && !((String) action).isEmpty()) {
            // L'assistant a compris une demande de réservation : on crée la voiture avec ces préférences
            Services.log(getLocalName(), "Réservation demandée par l'assistant (" + Preferences.lire((String) action).enFrancais() + ").");
            GuiEvent ev = new GuiEvent(this, EVT_AJOUTER_VOITURE);
            ev.addParameter(action);
            onGuiEvent(ev);
        }
    }

    @Override
    protected void takeDown() {
        Services.desinscrire(this);
    }
}
