package smartparking.agents;

import jade.core.Agent;
import jade.core.behaviours.CyclicBehaviour;
import jade.core.behaviours.OneShotBehaviour;
import jade.core.behaviours.ThreadedBehaviourFactory;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;
import smartparking.EtatParking;
import smartparking.Services;
import smartparking.llm.AgenticLoop;
import smartparking.llm.Json;
import smartparking.llm.KnowledgeBase;
import smartparking.llm.LlmErrors;
import smartparking.llm.OpenAiCompatibleClient;
import smartparking.llm.Tool;
import smartparking.model.PlanParking;
import smartparking.model.Preferences;
import smartparking.model.TypePlace;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * LLMManagerAgent : l'assistant intelligent du parking.
 *
 *  - Il COMPREND les demandes écrites en français
 *      « Je veux une place électrique près de la sortie pour 2 heures »
 *  - Il RAISONNE sur les préférences : type de place, critère (entrée / sortie / prix), durée,
 *    places libres compatibles, prix estimé.
 *  - Il consulte le RAG (règlement, tarifs, services) pour répondre aux questions, sans rien inventer.
 *  - S'il comprend une demande de réservation, il demande au ParkingManagerAgent de réserver
 *    (champ "reserver" de sa réponse). C'est TOUJOURS le ParkingManagerAgent qui gère réellement les places.
 *
 * Deux modes :
 *  - LLM réel (Groq, Ollama…) si les variables LLM_API_KEY / LLM_BASE_URL sont définies :
 *    boucle agentique ReAct avec 5 outils (documentation, état, prix, trajet A*, réservation) ;
 *  - Règles (sans clé, sans Internet) : un raisonneur à mots-clés, qui suit les mêmes étapes.
 *    Si le LLM réel échoue (clé, quota, réseau), l'agent bascule automatiquement sur les règles.
 *
 * Messages : REQUEST "assistant" (manager -> assistant), INFORM "assistant" (assistant -> manager).
 */
public class LLMManagerAgent extends Agent {

    private KnowledgeBase rag;
    private OpenAiCompatibleClient llm;           // null = mode règles
    private final ThreadedBehaviourFactory fils = new ThreadedBehaviourFactory();

    @Override
    protected void setup() {
        Services.inscrire(this, Services.SERVICE_ASSISTANT);
        rag = new KnowledgeBase();
        llm = OpenAiCompatibleClient.depuisEnvironnement();
        String mode = llm == null ? "Règles (sans LLM)" : "LLM : " + llm.name();
        EtatParking.INSTANCE.setModeAssistant(mode);
        Services.log(getLocalName(), "Assistant prêt. Mode " + mode + ". RAG : " + rag.size() + " passages.");

        MessageTemplate modele = MessageTemplate.and(
                MessageTemplate.MatchConversationId(Services.CONV_ASSISTANT),
                MessageTemplate.MatchPerformative(ACLMessage.REQUEST));
        addBehaviour(new CyclicBehaviour(this) {
            @Override
            public void action() {
                ACLMessage msg = receive(modele);
                if (msg == null) {
                    block();
                    return;
                }
                // Un appel au LLM peut durer plusieurs secondes : on le fait dans un fil (thread) à part,
                // pour que l'agent continue de recevoir ses messages.
                addBehaviour(fils.wrap(new OneShotBehaviour(myAgent) {
                    @Override
                    public void action() {
                        repondre(msg);
                    }
                }));
            }
        });
    }

    /** Traite une question et répond au manager (INFORM). */
    private void repondre(ACLMessage msg) {
        Map<String, Object> demande = Json.parseObject(msg.getContent());
        String question = Json.getString(demande, "question", "");
        List<Object> places = Json.getList(demande, "places");
        Reponse r;
        if (llm != null) {
            r = avecLLM(question, places);
            if (r.erreur != null) {
                Reponse secours = avecRegles(question, places);
                secours.raisonnement.add(0, "LLM indisponible : " + LlmErrors.explain(r.erreur) + " → réponse par règles");
                r = secours;
            }
        } else {
            r = avecRegles(question, places);
        }
        ACLMessage rep = msg.createReply();
        rep.setPerformative(ACLMessage.INFORM);
        rep.setContent(Json.stringify(Json.obj("reponse", r.texte, "raisonnement", new ArrayList<Object>(r.raisonnement),
                "reserver", r.reserver == null ? "" : r.reserver.toString())));
        send(rep);
        Services.log(getLocalName(), "Réponse envoyée au manager" + (r.reserver != null ? " avec une demande de réservation." : "."));
    }

    /** Le résultat du raisonnement. */
    private static class Reponse {
        String texte = "";
        final List<String> raisonnement = new ArrayList<>();
        Preferences reserver = null;     // non null = demander une réservation au manager
        String erreur = null;
    }

    // =====================================================================================
    //  Mode 1 : LLM réel avec outils (boucle agentique ReAct)
    // =====================================================================================

    private Reponse avecLLM(String question, List<Object> places) {
        Reponse r = new Reponse();
        List<Tool> outils = new ArrayList<>();

        outils.add(new Tool("rechercher_documentation",
                "RAG : cherche dans le règlement, les tarifs et les services du parking. À utiliser pour toute question sur les règles, les prix ou les services.",
                Tool.schema("question", "string", "la question, en français"), false, a -> {
                    List<Object> res = new ArrayList<>();
                    for (KnowledgeBase.Passage p : rag.search(Json.getString(a, "question", question), 3)) {
                        res.add(Json.obj("source", p.source, "titre", p.title, "texte", p.text));
                        r.raisonnement.add("RAG : " + p.source + " › " + p.title);
                    }
                    return Json.obj("passages", res);
                }));

        outils.add(new Tool("etat_parking", "Liste des 10 places : nom, type (STANDARD, PMR, ELECTRIQUE, COUVERTE), libre ou non.",
                Tool.schema(), false, a -> {
                    r.raisonnement.add("Outil : état du parking (" + libres(places).size() + " places libres)");
                    return Json.obj("places", places, "libres", libres(places).size());
                }));

        outils.add(new Tool("estimer_prix", "Prix estimé d'un stationnement (en DT).",
                Tool.schema("type", "string", "STANDARD, PMR, ELECTRIQUE ou COUVERTE",
                        "duree_minutes", "integer", "durée en minutes"), false, a -> {
                    TypePlace t = TypePlace.lire(Json.getString(a, "type", "STANDARD"));
                    int min = Json.getInt(a, "duree_minutes", 60);
                    double prix = PaymentAgent.calculerPrix(min, t);
                    r.raisonnement.add("Outil : prix estimé " + dt(prix) + " (" + min + " min, " + (t == null ? "standard" : t.name().toLowerCase()) + ")");
                    return Json.obj("prix_dt", prix, "quarts_heure", (int) Math.max(1, Math.ceil(min / 15.0)),
                            "tarif_quart_heure", t == null ? 0.5 : t.prixQuartHeure);
                }));

        outils.add(new Tool("calculer_trajet", "PathFinder A* : longueur du chemin (en cases) de l'entrée à une place et de la place à la sortie.",
                Tool.schema("place", "string", "ex. place-3"), false, a -> {
                    int n = PlanParking.numero(Json.getString(a, "place", "place-1"));
                    int e = PlanParking.longueur(PlanParking.cheminEntree(n)), s = PlanParking.longueur(PlanParking.cheminSortie(n));
                    r.raisonnement.add("Outil : A* place-" + n + " → " + e + " cases depuis l'entrée, " + s + " jusqu'à la sortie");
                    return Json.obj("place", "place-" + n, "type", PlanParking.type(n).name(), "depuis_entree", e, "jusqu_sortie", s);
                }));

        outils.add(new Tool("reserver_place",
                "Demande au ParkingManagerAgent de réserver une place avec ces préférences (il lancera l'appel d'offres Contract Net).",
                Tool.schema("type", "string", "STANDARD, PMR, ELECTRIQUE, COUVERTE ou ANY",
                        "critere", "string", "PROCHE_ENTREE, PROCHE_SORTIE ou MOINS_CHER",
                        "duree_minutes", "integer", "durée prévue en minutes"), true, a -> {
                    Preferences p = Preferences.lire("type=" + Json.getString(a, "type", "ANY") + ";critere="
                            + Json.getString(a, "critere", Preferences.PROCHE_ENTREE) + ";duree=" + Json.getInt(a, "duree_minutes", 60));
                    r.reserver = p;
                    r.raisonnement.add("Préférences comprises : " + p.enFrancais());
                    List<Object> cands = new ArrayList<>();
                    for (int n : candidats(places, p)) cands.add("place-" + n);
                    return Json.obj("ok", true, "preferences", p.toString(), "places_probables", cands);
                }));

        String systeme = "Tu es l'assistant intelligent du parking « Smart Parking » (système multi-agent JADE). "
                + "Réponds en français simple, en 2 à 5 phrases, sans tableau. "
                + "Pour toute question sur les règles, les tarifs ou les services, appelle d'abord rechercher_documentation et n'invente rien. "
                + "Si l'utilisateur veut se garer ou réserver, déduis ses préférences : type (STANDARD, PMR, ELECTRIQUE, COUVERTE ou ANY), "
                + "critère (PROCHE_ENTREE, PROCHE_SORTIE ou MOINS_CHER) et durée en minutes (60 par défaut), "
                + "puis appelle reserver_place, et donne le prix estimé avec estimer_prix. "
                + "Les places PMR sont seulement pour les personnes à mobilité réduite. "
                + "C'est le ParkingManagerAgent qui attribue la place par appel d'offres : ne promets pas une place précise, "
                + "parle de la place « probable ».";
        AgenticLoop boucle = new AgenticLoop(llm, outils, 6, 1);
        AgenticLoop.Result res = boucle.run(systeme, question);
        if (res.error != null) {
            r.erreur = res.error;
            return r;
        }
        r.raisonnement.add(0, "Modèle : " + llm.name());
        r.texte = res.answer == null || res.answer.trim().isEmpty() ? "Je n'ai pas de réponse." : res.answer.trim();
        Services.log(getLocalName(), "LLM : " + res.trace.size() + " outil(s) utilisé(s)" + (r.reserver != null ? ", préférences : " + r.reserver.enFrancais() : "") + ".");
        return r;
    }

    // =====================================================================================
    //  Mode 2 : raisonneur à règles (sans LLM) — mêmes étapes, mots-clés en français
    // =====================================================================================

    private Reponse avecRegles(String question, List<Object> places) {
        Reponse r = new Reponse();
        String q = normaliser(question);
        String intention = intention(q);
        Preferences p = preferences(q);
        r.raisonnement.add("Mode règles · intention comprise : " + intention.toLowerCase(Locale.ROOT));
        Services.log(getLocalName(), "Intention : " + intention.toLowerCase(Locale.ROOT) + " ; préférences : " + p.enFrancais() + ".");

        switch (intention) {
            case "RESERVER": {
                r.raisonnement.add("Préférences : " + p.enFrancais());
                List<Integer> cands = candidats(places, p);
                List<Integer> touteLibre = libres(places);
                double prixEstime;
                if (touteLibre.isEmpty()) {
                    r.texte = "Désolé, le parking est complet : aucune place n'est libre pour le moment. Réessayez dans quelques minutes.";
                    r.raisonnement.add("Aucune place libre → pas de réservation");
                    return r;
                }
                if (p.type == TypePlace.PMR && (cands.isEmpty() || PlanParking.type(cands.get(0)) != TypePlace.PMR)) {
                    r.texte = "Désolé, aucune place PMR n'est libre pour le moment (P1 et P6 sont occupées).";
                    r.raisonnement.add("Aucune place PMR libre → pas de réservation");
                    return r;
                }
                if (cands.isEmpty()) {
                    r.texte = "Désolé, les seules places libres sont des places PMR, réservées aux personnes à mobilité réduite.";
                    r.raisonnement.add("Seules des places PMR sont libres → pas de réservation (règlement)");
                    ajouterSource(r, "places PMR reservees carte");
                    return r;
                }
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < Math.min(3, cands.size()); i++) {
                    int n = cands.get(i);
                    sb.append(i > 0 ? ", " : "").append("P").append(n).append(" (")
                      .append(PlanParking.type(n).name().toLowerCase()).append(", coût ")
                      .append(String.format(Locale.FRANCE, "%.0f", PlanParking.coutOffre(n, p))).append(")");
                }
                r.raisonnement.add("Places libres compatibles, classées comme dans l'appel d'offres : " + sb);
                int probable = cands.get(0);
                TypePlace tProbable = PlanParking.type(probable);
                prixEstime = PaymentAgent.calculerPrix(p.duree, tProbable);
                int quarts = (int) Math.max(1, Math.ceil(p.duree / 15.0));
                r.raisonnement.add("Prix estimé : " + quarts + " quarts d'heure × " + String.format(Locale.FRANCE, "%.3f", tProbable.prixQuartHeure)
                        + " DT = " + dt(prixEstime));
                ajouterSource(r, "tarifs " + (tProbable == TypePlace.STANDARD ? "standard" : tProbable.name().toLowerCase()));
                String chemin = Preferences.PROCHE_SORTIE.equals(p.critere)
                        ? PlanParking.longueur(PlanParking.cheminSortie(probable)) + " cases de la sortie"
                        : PlanParking.longueur(PlanParking.cheminEntree(probable)) + " cases de l'entrée";
                String avertissement = (p.type != null && tProbable != p.type)
                        ? " Il n'y a plus de place " + p.type.name().toLowerCase() + " libre : je demande la meilleure autre place." : "";
                r.texte = "C'est noté ! Je demande au gestionnaire une " + p.enFrancais().replace("n'importe quelle place", "place") + "."
                        + avertissement + " Il lance l'appel d'offres : la place probable est P" + probable + " ("
                        + tProbable.name().toLowerCase() + ", " + chemin + " par le chemin A*). Prix estimé : " + dt(prixEstime) + ".";
                r.reserver = p;
                return r;
            }
            case "PRIX": {
                ajouterSource(r, question);
                TypePlace t = p.type == null ? TypePlace.STANDARD : p.type;
                StringBuilder sb = new StringBuilder("Le prix se paie par quart d'heure commencé : standard 0,500 DT, PMR 0,250 DT, "
                        + "électrique 0,750 DT (recharge incluse) et couverte 0,750 DT.");
                if (dureeDonnee(q)) {
                    double prix = PaymentAgent.calculerPrix(p.duree, t);
                    sb.append(" Pour ").append(p.enFrancais().replaceAll("^.*?, .*?, ", "")).append(" sur une place ")
                      .append(t.name().toLowerCase()).append(", cela fait ").append(dt(prix)).append(".");
                    r.raisonnement.add("Calcul : " + (int) Math.max(1, Math.ceil(p.duree / 15.0)) + " quarts d'heure × "
                            + String.format(Locale.FRANCE, "%.3f", t.prixQuartHeure) + " DT = " + dt(prix));
                } else {
                    sb.append(" La place standard reste la moins chère (2 DT de l'heure).");
                }
                r.texte = sb.toString();
                return r;
            }
            case "DISPONIBILITE": {
                List<Integer> l = libres(places);
                StringBuilder sb = new StringBuilder();
                for (int n : l) sb.append(sb.length() > 0 ? ", " : "").append("P").append(n).append(" (").append(PlanParking.type(n).name().toLowerCase()).append(")");
                r.raisonnement.add("Outil : état du parking → " + l.size() + " places libres");
                r.texte = l.isEmpty() ? "Le parking est complet pour le moment."
                        : "Il reste " + l.size() + " place" + (l.size() > 1 ? "s" : "") + " libre" + (l.size() > 1 ? "s" : "") + " : " + sb + ".";
                return r;
            }
            default: {
                List<KnowledgeBase.Passage> ps = rag.search(question, 2);
                if (ps.isEmpty()) {
                    r.texte = "Je peux vous aider à réserver une place (standard, PMR, électrique ou couverte), "
                            + "vous donner les tarifs, les places libres ou les règles du parking. Que souhaitez-vous ?";
                    r.raisonnement.add("RAG : aucun passage trouvé");
                    return r;
                }
                for (KnowledgeBase.Passage pa : ps) r.raisonnement.add("RAG : " + pa.source + " › " + pa.title);
                r.texte = premieresPhrases(ps.get(0).text, 3) + " (Source : " + ps.get(0).source + " › " + ps.get(0).title + ")";
                return r;
            }
        }
    }

    private void ajouterSource(Reponse r, String requete) {
        List<KnowledgeBase.Passage> ps = rag.search(requete, 1);
        if (!ps.isEmpty()) r.raisonnement.add("RAG : " + ps.get(0).source + " › " + ps.get(0).title);
    }

    /** Ce que veut l'utilisateur. */
    static String intention(String q) {
        boolean veut = q.matches(".*(reserv|garer|gare |stationner|je veux|je voudrais|je cherche|trouve|besoin|donne.moi|place pour|il me faut).*");
        boolean prix = q.matches(".*(prix|tarif|combien coute|combien ca coute|cout|payer|cher|dinar| dt\\b).*");
        boolean dispo = q.matches(".*(libre|disponible|combien de place|reste|occupe|complet).*");
        if (veut && !q.matches("^(quel|quels|quelle|est.ce|combien|comment|pourquoi|puis.je|peut.on|ou ).*")) return "RESERVER";
        if (prix) return "PRIX";
        if (dispo) return "DISPONIBILITE";
        if (veut) return "RESERVER";
        return "INFORMATION";
    }

    /** Les préférences, lues dans la phrase. */
    static Preferences preferences(String q) {
        Preferences p = new Preferences();
        if (q.matches(".*(electri|borne|recharg|tesla|hybride).*")) p.type = TypePlace.ELECTRIQUE;
        else if (q.matches(".*(pmr|handicap|fauteuil|mobilite reduite|invalide).*")) p.type = TypePlace.PMR;
        else if (q.matches(".*(ombre|couvert|abri|soleil|pluie|toit|chaleur).*")) p.type = TypePlace.COUVERTE;
        else if (q.matches(".*(standard|normale).*")) p.type = TypePlace.STANDARD;
        if (q.matches(".*sortie.*")) p.critere = Preferences.PROCHE_SORTIE;
        else if (q.matches(".*(pas cher|moins cher|economique|petit budget|bon marche|le moins|pas trop cher).*")) p.critere = Preferences.MOINS_CHER;
        p.duree = duree(q);
        return p;
    }

    static boolean dureeDonnee(String q) {
        return q.matches(".*(\\d+\\s*(h|heure|min)|demi|une heure|deux heures|trois heures|quatre heures|nuit|journee|matinee|apres.midi).*");
    }

    /** La durée en minutes ("2h", "30 min", "1h30", "deux heures", "la nuit"…), 60 par défaut. */
    static int duree(String q) {
        Matcher m = Pattern.compile("(\\d+)\\s*h(?:eures?)?\\s*(\\d{1,2})?").matcher(q);
        if (m.find()) return Integer.parseInt(m.group(1)) * 60 + (m.group(2) == null ? 0 : Integer.parseInt(m.group(2)));
        m = Pattern.compile("(\\d+)\\s*min").matcher(q);
        if (m.find()) return Integer.parseInt(m.group(1));
        if (q.contains("demi")) return 30;
        String[] mots = {"une heure", "deux heures", "trois heures", "quatre heures", "cinq heures"};
        for (int i = 0; i < mots.length; i++) if (q.contains(mots[i])) return (i + 1) * 60;
        if (q.contains("nuit")) return 600;
        if (q.contains("journee")) return 480;
        if (q.contains("matinee") || q.matches(".*apres.midi.*")) return 240;
        return 60;
    }

    // =====================================================================================
    //  Outils communs
    // =====================================================================================

    /** Numéros des places libres. */
    @SuppressWarnings("unchecked")
    private static List<Integer> libres(List<Object> places) {
        List<Integer> res = new ArrayList<>();
        for (Object o : places) {
            Map<String, Object> m = (Map<String, Object>) o;
            if (Json.getBool(m, "libre", false)) res.add(PlanParking.numero(Json.getString(m, "nom", "place-1")));
        }
        return res;
    }

    /** Places libres qui acceptent ces préférences, classées par coût (comme l'appel d'offres). */
    private static List<Integer> candidats(List<Object> places, Preferences p) {
        List<Integer> res = new ArrayList<>();
        for (int n : libres(places)) if (PlanParking.accepte(n, p)) res.add(n);
        res.sort((a, b) -> Double.compare(PlanParking.coutOffre(a, p), PlanParking.coutOffre(b, p)));
        return res;
    }

    static String normaliser(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('’', '\'').replaceAll("\\s+", " ").trim();
    }

    private static String premieresPhrases(String texte, int n) {
        String[] ph = texte.replace("\n", " ").split("(?<=[.!?])\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(n, ph.length); i++) sb.append(i > 0 ? " " : "").append(ph[i]);
        return sb.toString();
    }

    private static String dt(double v) {
        return String.format(Locale.FRANCE, "%.3f DT", v);
    }

    @Override
    protected void takeDown() {
        Services.desinscrire(this);
    }
}
