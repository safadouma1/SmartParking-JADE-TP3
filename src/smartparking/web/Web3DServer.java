package smartparking.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jade.gui.GuiEvent;
import smartparking.EtatParking;
import smartparking.agents.ParkingManagerAgent;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * Un petit serveur Web (inclus dans Java, rien à installer) pour l'interface 3D.
 *
 * Il sert :
 *   /                -> la page 3D (fichiers du dossier web/ : index.html, app.js, Three.js...)
 *   /api/etat        -> l'état du parking en JSON (lu toutes les 300 ms par la page)
 *   /api/ajouter     -> bouton "Ajouter une voiture"
 *   /api/quitter?voiture=car-3 -> bouton "Quitter le parking"
 *
 * Comme la fenêtre Swing, la page 3D ne parle JAMAIS directement aux agents :
 * les boutons deviennent des GuiEvent envoyés au ParkingManagerAgent, qui envoie
 * ensuite les vrais messages JADE.
 */
public class Web3DServer {

    private final ParkingManagerAgent manager;
    private final EtatParking etat;
    private HttpServer serveur;

    public Web3DServer(ParkingManagerAgent manager, EtatParking etat) {
        this.manager = manager;
        this.etat = etat;
    }

    public void demarrer(int port) throws IOException {
        serveur = HttpServer.create(new InetSocketAddress(port), 0);

        serveur.createContext("/api/etat", ex -> envoyer(ex, 200, "application/json; charset=utf-8",
                etat.toJson().getBytes(StandardCharsets.UTF_8)));

        serveur.createContext("/api/ajouter", ex -> {
            manager.postGuiEvent(new GuiEvent(this, ParkingManagerAgent.EVT_AJOUTER_VOITURE));
            envoyer(ex, 200, "text/plain", "ok".getBytes(StandardCharsets.UTF_8));
        });

        serveur.createContext("/api/quitter", ex -> {
            String requete = ex.getRequestURI().getRawQuery();          // "voiture=car-3"
            String voiture = requete != null && requete.startsWith("voiture=")
                    ? URLDecoder.decode(requete.substring(8), "UTF-8") : null;
            if (voiture != null && voiture.matches("car-\\d+")) {
                GuiEvent ev = new GuiEvent(this, ParkingManagerAgent.EVT_QUITTER);
                ev.addParameter(voiture);
                manager.postGuiEvent(ev);
                envoyer(ex, 200, "text/plain", "ok".getBytes(StandardCharsets.UTF_8));
            } else {
                envoyer(ex, 400, "text/plain", "voiture invalide".getBytes(StandardCharsets.UTF_8));
            }
        });

        // Une question écrite à l'assistant IA (POST, texte brut) -> ParkingManagerAgent -> LLMManagerAgent
        serveur.createContext("/api/question", ex -> {
            String q = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (q.isEmpty() || q.length() > 500) {
                envoyer(ex, 400, "text/plain", "question invalide".getBytes(StandardCharsets.UTF_8));
                return;
            }
            GuiEvent ev = new GuiEvent(this, ParkingManagerAgent.EVT_QUESTION);
            ev.addParameter(q);
            manager.postGuiEvent(ev);
            envoyer(ex, 200, "text/plain", "ok".getBytes(StandardCharsets.UTF_8));
        });

        // Les fichiers de la page (index.html, app.js, style.css, lib/...)
        serveur.createContext("/", ex -> {
            String chemin = ex.getRequestURI().getPath();
            if (chemin.equals("/")) chemin = "/index.html";
            if (chemin.contains("..")) { envoyer(ex, 403, "text/plain", new byte[0]); return; }
            try (InputStream in = Web3DServer.class.getResourceAsStream("/web" + chemin)) {
                if (in == null) {
                    envoyer(ex, 404, "text/plain", "introuvable".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) buf.write(b, 0, n);
                envoyer(ex, 200, typeDe(chemin), buf.toByteArray());
            }
        });

        serveur.start();
    }

    private static String typeDe(String chemin) {
        if (chemin.endsWith(".html")) return "text/html; charset=utf-8";
        if (chemin.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (chemin.endsWith(".css")) return "text/css; charset=utf-8";
        return "application/octet-stream";
    }

    private static void envoyer(HttpExchange ex, int code, String type, byte[] corps) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(code, corps.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(corps);
        }
    }
}
