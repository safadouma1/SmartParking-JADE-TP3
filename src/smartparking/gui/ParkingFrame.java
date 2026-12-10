package smartparking.gui;

import jade.gui.GuiEvent;
import smartparking.EtatParking;
import smartparking.Main;
import smartparking.model.PlanParking;
import smartparking.agents.ParkingManagerAgent;
import smartparking.agents.PaymentAgent;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.IllegalComponentStateException;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * La fenêtre principale (tableau de bord), dessinée en Java Swing.
 *
 *  - À gauche : le menu (Dashboard, Reservations, Statistics, Agents Info, Settings, About).
 *  - En haut : le message de bienvenue, l'état de la simulation, l'heure.
 *  - 4 indicateurs : places totales, libres, occupées, prix par heure.
 *  - Le parking vu de dessus : VERT = libre, ROUGE = occupée.
 *  - Quick Actions : "Add a Car" et "Leave Parking".
 *  - Active Agents, Reservations, Recent Activity.
 *
 * Important : la fenêtre ne parle JAMAIS directement aux agents.
 * Les boutons envoient des GuiEvent au ParkingManagerAgent, qui envoie ensuite les messages JADE.
 * Inversement, le manager appelle les méthodes "maj..." de la fenêtre quand il reçoit des messages.
 */
public class ParkingFrame extends JFrame {

    private static ParkingFrame instance;                     // pour le journal
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter HMS = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final ParkingManagerAgent agent;

    // ---- données affichées ----
    /** Une ligne du tableau "Reservations". */
    static class Reservation {
        String voiture, place, statut = "Reserved";
        LocalTime entree = LocalTime.now();
        long debut = System.currentTimeMillis();
        int minutes;
        double prix = -1;
    }
    private final List<Reservation> reservations = new ArrayList<>();
    private final Map<String, String> voitureDeLaPlace = new LinkedHashMap<>();
    private final List<String[]> activites = new ArrayList<>();     // {heure, texte, type}
    private final List<String> journal = new ArrayList<>();
    private final List<Integer> historique = new ArrayList<>();     // places occupées, chaque seconde
    private double total = 0;
    private int refusees = 0;
    private String tarif = "Tarif : en attente de la caisse…";

    // ---- composants ----
    private final ParkingLotPanel parking = new ParkingLotPanel();
    private final JLabel kTotal = valeurKpi(String.valueOf(Main.NB_PLACES));
    private final JLabel kLibres = valeurKpi(String.valueOf(Main.NB_PLACES));
    private final JLabel kOccupees = valeurKpi("0");
    private final JLabel heure = new JLabel();
    private final JLabel nbVoitures = new JLabel();
    private final TableauReservations tableau = new TableauReservations(false);
    private final TableauReservations tableauComplet = new TableauReservations(true);
    private final ListeActivites listeActivites = new ListeActivites();
    private final CardLayout pages = new CardLayout();
    private final JPanel contenu = new JPanel(pages);
    private final Menu menu = new Menu();
    private final Statistiques statistiques = new Statistiques();
    private final JTextArea texteReglages = new JTextArea();
    private final AssistantPanel assistant = new AssistantPanel(this::poserQuestion);
    private String modeAssistant = "…";

    public ParkingFrame(ParkingManagerAgent agent) {
        super("Smart Parking – JADE Multi-Agent System");
        this.agent = agent;
        instance = this;
        setUndecorated(true);                                   // barre de titre dessinée par nous (comme l'image)
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        getContentPane().setBackground(Theme.FOND);
        setLayout(new BorderLayout());

        add(menu, BorderLayout.WEST);
        contenu.setOpaque(false);
        contenu.add(pageDashboard(), "Dashboard");
        contenu.add(pageSimple("AI Assistant", "LLMManagerAgent : comprend vos demandes, raisonne sur vos préférences et consulte le RAG (règles, tarifs, services)",
                assistant), "AI Assistant");
        contenu.add(pageSimple("Reservations", "Toutes les réservations (arrivées, voitures garées, départs et prix)",
                new JScrollPane(tableauComplet)), "Reservations");
        contenu.add(pageSimple("Statistics", "Indicateurs calculés à partir des messages reçus par le ParkingManagerAgent",
                statistiques), "Statistics");
        contenu.add(pageSimple("Agents Info", "Les 5 types d'agents JADE, le PathFinder A* et le RAG",
                agentsInfo()), "Agents Info");
        contenu.add(pageSimple("Settings", "Paramètres de la simulation", reglages()), "Settings");
        contenu.add(pageSimple("About", "À propos du projet", aPropos()), "About");
        JPanel droite = new JPanel(new BorderLayout());
        droite.setBackground(Theme.FOND);
        droite.add(entete(), BorderLayout.NORTH);
        droite.add(contenu, BorderLayout.CENTER);
        add(droite, BorderLayout.CENTER);

        parking.setSurClicVoiture(this::proposerDepart);

        // horloge, prix estimés et statistiques : mis à jour chaque seconde
        new Timer(1000, e -> {
            heure.setText(LocalTime.now().format(HMS));
            historique.add(voitureDeLaPlace.size());
            if (historique.size() > 300) historique.remove(0);
            tableau.repaint();
            tableauComplet.rafraichir();
            statistiques.repaint();
            String m = EtatParking.INSTANCE.modeAssistant();
            if (!m.isEmpty() && !m.equals(modeAssistant)) {
                modeAssistant = m;
                assistant.setMode(m);
                texteReglages.setText(texteReglages());
            }
        }).start();
        heure.setText(LocalTime.now().format(HMS));
        majCompteurs();

        // taille : comme l'image, mais adaptée à l'écran
        Dimension ecran = Toolkit.getDefaultToolkit().getScreenSize();
        setSize(Math.min(1560, ecran.width - 40), Math.min(900, ecran.height - 60));
        setMinimumSize(new Dimension(1180, 700));
        setLocationRelativeTo(null);
        coinsArrondis();
        setVisible(true);
    }

    // =====================================================================================
    //  Mises à jour appelées par le ParkingManagerAgent (dans le thread de Swing)
    // =====================================================================================

    /** Une place change d'état : statut = "LIBRE", "RESERVEE" ou "OCCUPEE". */
    public synchronized void majPlace(String place, String statut, String voiture) {
        String p = place.replace("place-", "P");
        if ("LIBRE".equals(statut)) {
            String ancienne = voitureDeLaPlace.remove(place);
            if (ancienne != null) {
                Reservation r = trouver(ancienne);
                if (r != null && !"Left".equals(r.statut)) r.statut = "Left";
                activite("CarAgent " + ancienne + " left " + p, "car");
            }
            parking.setPlace(place, null);
        } else {
            voitureDeLaPlace.put(place, voiture);
            parking.setPlace(place, voiture);
            Reservation r = trouver(voiture);
            if (r == null) {
                r = new Reservation();
                r.voiture = voiture;
                r.place = p;
                reservations.add(r);
                activite("Reservation confirmed for " + voiture + " (" + p + ")", "spot");
            }
            if ("OCCUPEE".equals(statut) && !"Parked".equals(r.statut)) {
                r.statut = "Parked";
                r.debut = System.currentTimeMillis();
                activite("CarAgent " + voiture + " parked at " + p, "car");
            }
        }
        majCompteurs();
    }

    /** Une voiture est partie et a payé. */
    public synchronized void ajouterPaiement(String voiture, String place, int minutes, double prix) {
        Reservation r = trouver(voiture);
        if (r != null) {
            r.statut = "Left";
            r.minutes = minutes;
            r.prix = prix;
        }
        total += prix;
        activite("PaymentAgent processed payment: " + dt(prix) + " (" + voiture + ")", "payment");
        majCompteurs();
    }

    /** Le manager a attribué une place (Contract Net terminé). */
    public void placeAttribuee(String voiture, String place, List<int[]> chemin) {
        activite("ParkingManagerAgent assigned " + place.replace("place-", "P") + " (" + PlanParking.type(place).libelle
                + ") to " + voiture + " — A* path: " + (chemin.size() - 1) + " cells", "manager");
        parking.setChemin(place, chemin);
    }

    /** Un message de la conversation avec l'assistant IA (question de l'utilisateur ou réponse du LLMManagerAgent). */
    public void ajouterChat(String role, String texte, List<String> details) {
        assistant.bulle(role, texte, details);
        if ("assistant".equals(role)) activite("LLMManagerAgent answered: " + (texte.length() > 70 ? texte.substring(0, 70) + "…" : texte), "manager");
    }

    /** Envoie une question écrite au ParkingManagerAgent (qui la transmet au LLMManagerAgent). */
    private void poserQuestion(String question) {
        GuiEvent ev = new GuiEvent(this, ParkingManagerAgent.EVT_QUESTION);
        ev.addParameter(question);
        agent.postGuiEvent(ev);
    }

    private static double prixEstime(Reservation r, int minutes) {
        try {
            return PaymentAgent.calculerPrix(minutes, PlanParking.type(r.place));
        } catch (RuntimeException e) {
            return PaymentAgent.calculerPrix(minutes);
        }
    }

    /** Aucune place libre : la voiture repart. */
    public void parkingComplet(String voiture) {
        refusees++;
        activite("Parking full: " + voiture + " turned away", "full");
    }

    public void afficherTarif(String t) {
        tarif = t;
        texteReglages.setText(texteReglages());
    }

    /** Pour le mode démonstration : le nom d'une voiture garée, choisie au hasard (ou null). */
    public synchronized String voitureAuHasard(java.util.Random hasard) {
        Object[] noms = voitureDeLaPlace.values().toArray();
        return noms.length == 0 ? null : (String) noms[hasard.nextInt(noms.length)];
    }

    /** Pour le mode démonstration : nombre de places prises. */
    public synchronized int nombreOccupees() {
        return voitureDeLaPlace.size();
    }

    /** Journal détaillé des agents (affiché par "View All" de Recent Activity). */
    public static void ajouterJournal(String ligne) {
        final ParkingFrame f = instance;
        if (f == null) return;
        final String l = LocalTime.now().format(HMS) + "  " + ligne;
        SwingUtilities.invokeLater(() -> {
            f.journal.add(l);
            if (f.journal.size() > 500) f.journal.remove(0);
        });
    }

    private void activite(String texte, String type) {
        activites.add(new String[]{LocalTime.now().format(HM), texte, type});
        if (activites.size() > 200) activites.remove(0);
        listeActivites.repaint();
    }

    private Reservation trouver(String voiture) {
        for (int i = reservations.size() - 1; i >= 0; i--) {
            if (reservations.get(i).voiture.equals(voiture)) return reservations.get(i);
        }
        return null;
    }

    private void majCompteurs() {
        int occ = voitureDeLaPlace.size();
        kLibres.setText(String.valueOf(Main.NB_PLACES - occ));
        kOccupees.setText(String.valueOf(occ));
        nbVoitures.setText("×" + occ);
        tableau.repaint();
        tableauComplet.rafraichir();
        statistiques.repaint();
    }

    // =====================================================================================
    //  Actions (boutons)
    // =====================================================================================

    private void ajouterVoiture() {
        agent.postGuiEvent(new GuiEvent(this, ParkingManagerAgent.EVT_AJOUTER_VOITURE));   // -> onGuiEvent()
    }

    private void faireQuitter(String voiture) {
        GuiEvent ev = new GuiEvent(this, ParkingManagerAgent.EVT_QUITTER);
        ev.addParameter(voiture);
        agent.postGuiEvent(ev);
    }

    /** "Leave Parking" : un petit menu avec les voitures garées. */
    private void choisirVoiturePartante(JComponent bouton) {
        JPopupMenu m = new JPopupMenu();
        synchronized (this) {
            for (Map.Entry<String, String> e : voitureDeLaPlace.entrySet()) {
                Reservation r = trouver(e.getValue());
                if (r == null || !"Parked".equals(r.statut)) continue;
                JMenuItem it = new JMenuItem(e.getValue() + "   (" + e.getKey().replace("place-", "P") + ", "
                        + minutesDe(r) + " min, ≈ " + dt(prixEstime(r, minutesDe(r))) + ")");
                it.setFont(Theme.police(Font.PLAIN, 14));
                it.addActionListener(a -> faireQuitter(e.getValue()));
                m.add(it);
            }
        }
        if (m.getComponentCount() == 0) {
            JMenuItem vide = new JMenuItem("No parked car");
            vide.setEnabled(false);
            m.add(vide);
        }
        styler(m);
        m.show(bouton, 0, bouton.getHeight() + 4);
    }

    private void proposerDepart(String voiture) {
        Reservation r = trouver(voiture);
        if (r == null || !"Parked".equals(r.statut)) return;
        JPopupMenu m = new JPopupMenu();
        JMenuItem it = new JMenuItem("Leave parking: " + voiture + "  (≈ " + dt(prixEstime(r, minutesDe(r))) + ")");
        it.setFont(Theme.police(Font.BOLD, 14));
        it.addActionListener(a -> faireQuitter(voiture));
        m.add(it);
        styler(m);
        Point p = parking.getMousePosition();
        m.show(parking, p == null ? 20 : p.x, p == null ? 20 : p.y);
    }

    /** Petit menu déroulant blanc, aux marges confortables. */
    private static void styler(JPopupMenu m) {
        m.setBackground(Color.WHITE);
        m.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0xD8D1FA), 1),
                BorderFactory.createEmptyBorder(6, 0, 6, 0)));
        for (java.awt.Component c : m.getComponents()) {
            if (c instanceof JMenuItem) {
                JMenuItem it = (JMenuItem) c;
                it.setBackground(Color.WHITE);
                it.setForeground(Theme.TEXTE);
                it.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
                if (!it.getFont().isBold()) it.setFont(Theme.police(Font.PLAIN, 15));
            }
        }
    }

    private static int minutesDe(Reservation r) {
        if (r.prix >= 0) return r.minutes;
        return (int) Math.max(1, (System.currentTimeMillis() - r.debut) / 1000);   // 1 s = 1 min
    }

    private static String dt(double v) {
        return String.format(Locale.FRANCE, "%.3f DT", v);
    }

    // =====================================================================================
    //  Construction de l'interface
    // =====================================================================================

    private static JLabel valeurKpi(String v) {
        JLabel l = new JLabel(v);
        l.setFont(Theme.police(Font.BOLD, 30));
        l.setForeground(Theme.TEXTE);
        return l;
    }

    private static JLabel texte(String t, int style, float taille, Color c) {
        JLabel l = new JLabel(t);
        l.setFont(Theme.police(style, taille));
        l.setForeground(c);
        return l;
    }

    /** En-tête d'une carte : icône + titre, avec un composant optionnel à droite. */
    private static JPanel titreCarte(Icones.Type icone, String titre, JComponent droite) {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        JLabel l = texte(titre, Font.BOLD, 20, Theme.TEXTE);
        l.setIcon(Icones.icone(icone, 30, Theme.VIOLET));
        l.setIconTextGap(12);
        p.add(l, BorderLayout.WEST);
        if (droite != null) p.add(droite, BorderLayout.EAST);
        return p;
    }

    // ---------------------------------------------------------------- barre du haut
    private JComponent entete() {
        JPanel e = new JPanel(new BorderLayout());
        e.setBackground(Theme.FOND);
        e.setBorder(BorderFactory.createEmptyBorder(16, 26, 4, 18));

        // à gauche : icône + bienvenue
        JPanel gauche = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        gauche.setOpaque(false);
        JComponent logo = new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = Theme.lisse(g);
                g2.setColor(new Color(0xDCD6FB));
                g2.fill(new RoundRectangle2D.Double(0, 14, 34, 36, 10, 10));     // petit "bâtiment" derrière
                Icones.dessiner(g2, Icones.Type.VOITURE, 8, 2, 78, Theme.VIOLET);
                g2.dispose();
            }
        };
        logo.setPreferredSize(new Dimension(100, 70));
        JPanel titres = new JPanel();
        titres.setOpaque(false);
        titres.setLayout(new BoxLayout(titres, BoxLayout.Y_AXIS));
        JPanel ligne = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        ligne.setOpaque(false);
        ligne.add(texte("Welcome to Smart Parking !", Font.BOLD, 28, Theme.TEXTE));
        ligne.add(Box.createHorizontalStrut(10));
        ligne.add(new Etincelle());
        titres.add(Box.createVerticalStrut(8));
        ligne.setAlignmentX(LEFT_ALIGNMENT);
        titres.add(ligne);
        JLabel sous = texte("A smart solution, powered by multi-agents", Font.PLAIN, 17, Theme.TEXTE_DOUX);
        sous.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 0));
        sous.setAlignmentX(LEFT_ALIGNMENT);
        titres.add(sous);
        gauche.add(logo);
        gauche.add(Box.createHorizontalStrut(18));
        gauche.add(titres);
        e.add(gauche, BorderLayout.WEST);

        // à droite : état, heure, boutons de fenêtre
        JPanel droite = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 14));
        droite.setOpaque(false);
        droite.add(new Pilule("Simulation Running", Theme.VERT, new Color(0xD6F4DF), 15));
        droite.add(new Separateur());
        heure.setFont(Theme.police(Font.PLAIN, 16));
        heure.setForeground(Theme.TEXTE);
        heure.setIcon(Icones.icone(Icones.Type.HORLOGE, 24, Theme.TEXTE));
        heure.setIconTextGap(10);
        droite.add(heure);
        droite.add(new Separateur());
        droite.add(new BoutonFenetre(0));
        droite.add(new BoutonFenetre(1));
        droite.add(new BoutonFenetre(2));
        e.add(droite, BorderLayout.EAST);

        // on peut déplacer la fenêtre en tirant la barre du haut ; double-clic = agrandir
        MouseAdapter deplacer = new MouseAdapter() {
            private Point depart;
            @Override public void mousePressed(MouseEvent ev) { depart = ev.getPoint(); }
            @Override public void mouseDragged(MouseEvent ev) {
                if (depart == null || getExtendedState() == MAXIMIZED_BOTH) return;
                Point p = getLocation();
                setLocation(p.x + ev.getX() - depart.x, p.y + ev.getY() - depart.y);
            }
            @Override public void mouseClicked(MouseEvent ev) { if (ev.getClickCount() == 2) basculerAgrandir(); }
        };
        e.addMouseListener(deplacer);
        e.addMouseMotionListener(deplacer);
        return e;
    }

    private void basculerAgrandir() {
        setExtendedState(getExtendedState() == MAXIMIZED_BOTH ? NORMAL : MAXIMIZED_BOTH);
    }

    private void coinsArrondis() {
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                try {
                    setShape(getExtendedState() == MAXIMIZED_BOTH ? null
                            : new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 28, 28));
                } catch (UnsupportedOperationException | IllegalComponentStateException ignored) {
                    // certains systèmes ne savent pas arrondir les fenêtres : ce n'est pas grave
                }
            }
        });
    }

    // ---------------------------------------------------------------- page "Dashboard"
    private JComponent pageDashboard() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(0, 18, 14, 14));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.BOTH;

        // ligne 1 : les 4 indicateurs + l'illustration
        JPanel kpis = new JPanel(new GridBagLayout());
        kpis.setOpaque(false);
        GridBagConstraints k = new GridBagConstraints();
        k.fill = GridBagConstraints.BOTH;
        k.weightx = 1;
        k.insets = new Insets(0, 0, 0, 8);
        kpis.add(kpi(Icones.Type.VOITURE, Theme.BLEU, Theme.BLEU_CLAIR, new Color(0xC9D8FB), kTotal, "Total Places"), k);
        kpis.add(kpi(Icones.Type.P, Theme.VERT, Theme.VERT_CLAIR, new Color(0xBDEACB), kLibres, "Free Places"), k);
        kpis.add(kpi(Icones.Type.VOITURE, Theme.ROUGE, Theme.ROUGE_CLAIR, new Color(0xF8C5C7), kOccupees, "Occupied Places"), k);
        JLabel prix = valeurKpi(String.format(Locale.FRANCE, "%.0f DT", PaymentAgent.PRIX_QUART_HEURE * 4));
        kpis.add(kpi(Icones.Type.PIECES, Theme.VIOLET, Theme.VIOLET_CLAIR, new Color(0xD8D1FA), prix, "Price / hour"), k);
        k.weightx = 0;
        k.insets = new Insets(0, 0, 0, 0);
        kpis.add(new Illustration(), k);
        c.gridx = 0; c.gridy = 0; c.gridwidth = 2; c.weightx = 1; c.weighty = 0;
        c.insets = new Insets(0, 0, 6, 0);
        p.add(kpis, c);

        // ligne 2 : le parking + la colonne de droite
        Theme.Carte lot = new Theme.Carte(new BorderLayout(0, 10));
        lot.setBorder(BorderFactory.createEmptyBorder(18, 26, 22, 26));
        JPanel legende = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        legende.setOpaque(false);
        legende.add(new Point2(Theme.VERT_PLACE));
        legende.add(texte("Free  ", Font.PLAIN, 16, Theme.TEXTE));
        legende.add(new Point2(Theme.ROUGE));
        legende.add(texte("Occupied", Font.PLAIN, 16, Theme.TEXTE));
        lot.add(titreCarte(Icones.Type.VOITURE, "Parking Lot", legende), BorderLayout.NORTH);
        lot.add(parking, BorderLayout.CENTER);
        c.gridx = 0; c.gridy = 1; c.gridwidth = 1; c.weightx = 1; c.weighty = 1;
        c.insets = new Insets(0, 0, 4, 10);
        p.add(lot, c);

        JPanel colonne = new JPanel(new GridBagLayout());
        colonne.setOpaque(false);
        GridBagConstraints cc = new GridBagConstraints();
        cc.fill = GridBagConstraints.BOTH;
        cc.weightx = 1;
        cc.gridx = 0;
        cc.gridy = 0; cc.weighty = 0; cc.insets = new Insets(0, 0, 6, 0);
        colonne.add(actionsRapides(), cc);
        cc.gridy = 1; cc.weighty = 1; cc.insets = new Insets(0, 0, 0, 0);
        colonne.add(agentsActifs(), cc);
        colonne.setPreferredSize(new Dimension(440, 10));
        c.gridx = 1; c.weightx = 0; c.insets = new Insets(0, 0, 4, 0);
        p.add(colonne, c);

        // ligne 3 : réservations + activité récente
        JPanel bas = new JPanel(new GridBagLayout());
        bas.setOpaque(false);
        GridBagConstraints b = new GridBagConstraints();
        b.fill = GridBagConstraints.BOTH;
        b.weighty = 1;
        Theme.Carte res = new Theme.Carte(new BorderLayout(0, 8));
        res.setBorder(BorderFactory.createEmptyBorder(16, 26, 16, 26));
        res.add(titreCarte(Icones.Type.LISTE, "Reservations", lien("View All", () -> menu.choisir("Reservations"))), BorderLayout.NORTH);
        res.add(tableau, BorderLayout.CENTER);
        b.weightx = 0.6; b.insets = new Insets(0, 0, 0, 10);
        bas.add(res, b);
        Theme.Carte act = new Theme.Carte(new BorderLayout(0, 8));
        act.setBorder(BorderFactory.createEmptyBorder(16, 26, 16, 26));
        act.add(titreCarte(Icones.Type.CLOCHE, "Recent Activity", lien("View All", this::voirJournal)), BorderLayout.NORTH);
        act.add(listeActivites, BorderLayout.CENTER);
        b.weightx = 0.4; b.insets = new Insets(0, 0, 0, 0);
        bas.add(act, b);
        bas.setPreferredSize(new Dimension(10, 215));
        c.gridx = 0; c.gridy = 2; c.gridwidth = 2; c.weightx = 1; c.weighty = 0;
        c.insets = new Insets(4, 0, 0, 0);
        p.add(bas, c);
        return p;
    }

    private JComponent kpi(Icones.Type icone, Color fort, Color clair, Color bord, JLabel valeur, String legende) {
        Theme.Carte carte = new Theme.Carte(new BorderLayout(14, 0), clair, bord, 22);
        carte.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 12));
        JComponent tuile = new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = Theme.lisse(g);
                int s = Math.min(getWidth(), getHeight());
                if (icone == Icones.Type.P) {
                    g2.setColor(fort);
                    g2.fill(new Ellipse2D.Double(0, 0, s, s));
                    g2.setColor(Color.WHITE);
                    g2.setStroke(new BasicStroke(2.5f));
                    g2.draw(new Ellipse2D.Double(5, 5, s - 10, s - 10));
                    Icones.dessiner(g2, Icones.Type.P, 6, 6, s - 12, Color.WHITE);
                } else {
                    g2.setColor(new Color(255, 255, 255, 170));
                    g2.fill(new RoundRectangle2D.Double(0, 0, s, s, 18, 18));
                    Icones.dessiner(g2, icone, s * 0.14, s * 0.14, s * 0.72, fort);
                }
                g2.dispose();
            }
        };
        tuile.setPreferredSize(new Dimension(58, 58));
        JPanel t = new JPanel(new GridBagLayout());
        t.setOpaque(false);
        t.add(tuile);
        carte.add(t, BorderLayout.WEST);
        JPanel txt = new JPanel();
        txt.setOpaque(false);
        txt.setLayout(new BoxLayout(txt, BoxLayout.Y_AXIS));
        txt.add(valeur);
        txt.add(texte(legende, Font.PLAIN, 15, Theme.TEXTE));
        carte.add(txt, BorderLayout.CENTER);
        carte.setPreferredSize(new Dimension(200, 110));
        return carte;
    }

    private JComponent actionsRapides() {
        Theme.Carte carte = new Theme.Carte(new BorderLayout(0, 14));
        carte.setBorder(BorderFactory.createEmptyBorder(18, 22, 20, 22));
        carte.add(titreCarte(Icones.Type.ECLAIR, "Quick Actions", null), BorderLayout.NORTH);
        JPanel boutons = new JPanel(new GridLayout(1, 2, 12, 0));
        boutons.setOpaque(false);
        BoutonAction ajouter = new BoutonAction("Add a Car", Icones.Type.VOITURE_PLUS, true);
        ajouter.action = this::ajouterVoiture;
        BoutonAction quitter = new BoutonAction("Leave Parking", Icones.Type.VOITURE_SORTIE, false);
        quitter.action = () -> choisirVoiturePartante(quitter);
        boutons.add(ajouter);
        boutons.add(quitter);
        carte.add(boutons, BorderLayout.CENTER);
        return carte;
    }

    private JComponent agentsActifs() {
        Theme.Carte carte = new Theme.Carte(new BorderLayout(0, 8));
        carte.setBorder(BorderFactory.createEmptyBorder(16, 22, 14, 22));
        JPanel enTete = titreCarte(Icones.Type.PERSONNES, "Active Agents", new Pilule("Online", Theme.VERT, new Color(0xD6F4DF), 14));
        ((JLabel) enTete.getComponent(0)).setFont(Theme.police(Font.BOLD, 19));
        carte.add(enTete, BorderLayout.NORTH);
        JPanel liste = new JPanel(new GridLayout(5, 1));
        liste.setOpaque(false);
        nbVoitures.setFont(Theme.police(Font.PLAIN, 13));
        nbVoitures.setForeground(Theme.TEXTE_DOUX);
        liste.add(ligneAgent(Icones.Type.VOITURE, Theme.BLEU, "CarAgent", "Vehicle Agent", nbVoitures));
        liste.add(ligneAgent(Icones.Type.P, Theme.VERT, "ParkingSpotAgent", "Spot Agent", texte("×" + Main.NB_PLACES, Font.PLAIN, 13, Theme.TEXTE_DOUX)));
        liste.add(ligneAgent(Icones.Type.ENGRENAGE, Theme.ORANGE, "ParkingManagerAgent", "Manager Agent", null));
        liste.add(ligneAgent(Icones.Type.PIECES, Theme.VIOLET, "PaymentAgent", "Payment Agent", null));
        liste.add(ligneAgent(Icones.Type.INFO, new Color(0xD6336C), "LLMManagerAgent", "AI Assistant + RAG", null));
        carte.add(liste, BorderLayout.CENTER);
        carte.setPreferredSize(new Dimension(10, 300));
        carte.setMinimumSize(new Dimension(10, 260));
        return carte;
    }

    private JComponent ligneAgent(Icones.Type icone, Color couleur, String nom, String type, JLabel compte) {
        JPanel l = new JPanel(new BorderLayout(14, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(Theme.BORDURE);
                g.fillRect(0, 0, getWidth(), 1);
            }
        };
        l.setOpaque(false);
        JComponent rond = new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = Theme.lisse(g);
                int s = Math.min(getWidth(), getHeight());
                int y = (getHeight() - s) / 2;
                g2.setColor(couleur);
                g2.fill(new Ellipse2D.Double(0, y, s, s));
                Icones.dessiner(g2, icone, s * 0.2, y + s * 0.2, s * 0.6, Color.WHITE);
                g2.dispose();
            }
        };
        rond.setPreferredSize(new Dimension(34, 34));
        l.add(rond, BorderLayout.WEST);
        JPanel noms = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        noms.setOpaque(false);
        noms.add(texte(nom, Font.BOLD, 16, Theme.TEXTE));
        if (compte != null) { noms.add(Box.createHorizontalStrut(8)); noms.add(compte); }
        JPanel centre = new JPanel(new GridBagLayout());
        centre.setOpaque(false);
        GridBagConstraints gc = new GridBagConstraints();
        gc.anchor = GridBagConstraints.WEST;
        gc.weightx = 1;
        centre.add(noms, gc);
        l.add(centre, BorderLayout.CENTER);
        JPanel droite = new JPanel(new GridBagLayout());
        droite.setOpaque(false);
        droite.add(texte(type, Font.PLAIN, 14, Theme.TEXTE_DOUX));
        l.add(droite, BorderLayout.EAST);
        return l;
    }

    private JComponent lien(String texteLien, Runnable action) {
        JLabel l = texte(texteLien + "  ", Font.PLAIN, 16, Theme.VIOLET);
        l.setIcon(Icones.icone(Icones.Type.FLECHE, 20, Theme.VIOLET));
        l.setHorizontalTextPosition(SwingConstants.LEFT);
        l.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        l.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { action.run(); }
        });
        return l;
    }

    private void voirJournal() {
        JDialog d = new JDialog(this, "Journal des agents (messages JADE)", false);
        JTextArea a = new JTextArea(String.join("\n", journal));
        a.setEditable(false);
        a.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        a.setCaretPosition(a.getDocument().getLength());
        d.add(new JScrollPane(a));
        d.setSize(820, 520);
        d.setLocationRelativeTo(this);
        d.setVisible(true);
    }

    // ---------------------------------------------------------------- autres pages du menu
    private JComponent pageSimple(String titre, String sousTitre, JComponent corps) {
        JPanel p = new JPanel(new BorderLayout(0, 12));
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(6, 26, 18, 18));
        JPanel t = new JPanel(new GridLayout(2, 1));
        t.setOpaque(false);
        t.add(texte(titre, Font.BOLD, 24, Theme.TEXTE));
        t.add(texte(sousTitre, Font.PLAIN, 15, Theme.TEXTE_DOUX));
        p.add(t, BorderLayout.NORTH);
        Theme.Carte carte = new Theme.Carte(new BorderLayout());
        carte.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        corps.setOpaque(false);
        if (corps instanceof JScrollPane) {
            ((JScrollPane) corps).getViewport().setOpaque(false);
            corps.setBorder(BorderFactory.createEmptyBorder());
        }
        carte.add(corps, BorderLayout.CENTER);
        p.add(carte, BorderLayout.CENTER);
        return p;
    }

    private JComponent agentsInfo() {
        String[] col = {"Agent", "Nombre", "Rôle", "Messages envoyés"};
        Object[][] lignes = {
            {"CarAgent", "1 par voiture", "Demande une place, se gare, paie, repart", "REQUEST demande-place, REQUEST stationner, REQUEST prix, REQUEST depart, INFORM paiement"},
            {"ParkingSpotAgent", String.valueOf(Main.NB_PLACES), "Sait si la place est libre ou occupée", "PROPOSE / REFUSE (Contract Net), INFORM etat-place, INFORM garée / libérée"},
            {"ParkingManagerAgent", "1", "Gère les places et les réservations : Contract Net selon les préférences", "CFP, ACCEPT_PROPOSAL / REJECT_PROPOSAL, INFORM place, REFUSE complet, REQUEST depart, QUERY_REF tarif"},
            {"PaymentAgent", "1", "Calcule le prix selon le type de place (0,250 à 0,750 DT / quart d'heure)", "INFORM prix, INFORM tarif"},
            {"LLMManagerAgent", "1", "Comprend les demandes en français, raisonne sur les préférences (LLM ou règles)", "INFORM réponse + raisonnement + demande de réservation"},
            {"PathFinder (A*)", "classe Java", "Calcule le trajet entrée → place → sortie sur la grille 7×15 (piliers, travaux)", "— (appelé par le manager et les places)"},
            {"RAG (KnowledgeBase)", "classe Java", "Retrouve les passages utiles : règlement, tarifs, services, fonctionnement (TF-IDF)", "— (appelé par le LLMManagerAgent)"},
        };
        JTable t = tableStylee(new DefaultTableModel(lignes, col));
        t.getColumnModel().getColumn(3).setPreferredWidth(520);
        return new JScrollPane(t);
    }

    private JComponent reglages() {
        texteReglages.setEditable(false);
        texteReglages.setOpaque(false);
        texteReglages.setFont(Theme.police(Font.PLAIN, 16));
        texteReglages.setForeground(Theme.TEXTE);
        texteReglages.setText(texteReglages());
        return texteReglages;
    }

    private String texteReglages() {
        return "Nombre de places : " + Main.NB_PLACES + "\n\n"
                + tarif + "\n\n"
                + "Attribution : Contract Net — chaque place calcule un coût selon les préférences (type, proche entrée/sortie, moins chère) ; le coût le plus bas gagne.\n\n"
                + "Assistant IA : " + modeAssistant + "\n"
                + "   (LLM optionnel : variables LLM_API_KEY / LLM_MODEL / LLM_BASE_URL ; sinon réponses par règles)\n\n"
                + "Interface 3D : lancer avec .\\run3d.bat, puis ouvrir http://localhost:8080\n\n"
                + "Démonstration automatique : .\\run.bat demo        Messages JADE : .\\run.bat sniffer";
    }

    private JComponent aPropos() {
        JTextArea a = new JTextArea("Smart Parking — JADE Multi-Agent System\n\n"
                + "Un parking géré automatiquement par 5 types d'agents JADE qui communiquent en FIPA-ACL :\n"
                + "  • LLMManagerAgent : comprend les demandes et raisonne sur les préférences (LLM + RAG)\n"
                + "  • CarAgent : une voiture qui cherche une place\n"
                + "  • ParkingSpotAgent : une place libre ou occupée\n"
                + "  • ParkingManagerAgent : gère les places et les réservations (Contract Net)\n"
                + "  • PathFinder (A*) : calcule les trajets ;  RAG : règles, tarifs et services\n"
                + "  • PaymentAgent : calcule le prix\n\n"
                + "Technologies : Java, JADE 4.6, FIPA-ACL, Contract Net, Java Swing, Three.js (3D).");
        a.setEditable(false);
        a.setOpaque(false);
        a.setFont(Theme.police(Font.PLAIN, 16));
        a.setForeground(Theme.TEXTE);
        return a;
    }

    private static JTable tableStylee(DefaultTableModel m) {
        JTable t = new JTable(m) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        t.setRowHeight(34);
        t.setFont(Theme.police(Font.PLAIN, 15));
        t.getTableHeader().setFont(Theme.police(Font.BOLD, 15));
        t.getTableHeader().setBackground(Theme.GRIS_PILULE);
        t.setShowVerticalLines(false);
        t.setGridColor(Theme.BORDURE);
        t.setSelectionBackground(Theme.VIOLET_CLAIR);
        t.setSelectionForeground(Theme.TEXTE);
        return t;
    }

    // =====================================================================================
    //  Petits composants dessinés
    // =====================================================================================

    /** Le menu de gauche (fond bleu nuit, logo, entrées, illustration de ville). */
    private class Menu extends JPanel {
        private final String[] entrees = {"Dashboard", "AI Assistant", "Reservations", "Statistics", "Agents Info", "Settings", "About"};
        private final Icones.Type[] icones = {Icones.Type.MAISON, Icones.Type.CLOCHE, Icones.Type.CALENDRIER, Icones.Type.BARRES,
                Icones.Type.PERSONNES, Icones.Type.ENGRENAGE, Icones.Type.INFO};
        private String choisi = "Dashboard";
        private int survol = -1;

        Menu() {
            setPreferredSize(new Dimension(252, 10));
            MouseAdapter souris = new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    int i = indexSous(e.getY());
                    if (i >= 0) choisir(entrees[i]);
                }
                @Override public void mouseMoved(MouseEvent e) {
                    int i = indexSous(e.getY());
                    if (i != survol) { survol = i; repaint(); }
                    setCursor(i >= 0 ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
                }
                @Override public void mouseExited(MouseEvent e) { survol = -1; repaint(); }
            };
            addMouseListener(souris);
            addMouseMotionListener(souris);
        }

        void choisir(String page) {
            choisi = page;
            pages.show(contenu, page);
            if (page.equals("Reservations")) tableauComplet.rafraichir();
            repaint();
        }

        private int indexSous(int y) {
            for (int i = 0; i < entrees.length; i++) {
                int yi = 232 + i * 62;
                if (y >= yi - 4 && y <= yi + 62) return i;
            }
            return -1;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            int w = getWidth(), h = getHeight();
            Theme.degrade(g2, w, h, Theme.MENU_HAUT, Theme.MENU_BAS);

            // logo : voiture + bulle "P"
            Icones.dessiner(g2, Icones.Type.VOITURE, 64, 34, 70, new Color(0x7B6CF6));
            g2.setColor(new Color(0x5B4BE0));
            g2.fill(new Ellipse2D.Double(124, 42, 46, 46));
            Icones.dessiner(g2, Icones.Type.P, 128, 46, 38, Color.WHITE);
            g2.setColor(Color.WHITE);
            g2.setFont(Theme.police(Font.BOLD, 28));
            centrer(g2, "Smart Parking", w / 2, 152);
            g2.setColor(new Color(0xC9CCF0));
            g2.setFont(Theme.police(Font.PLAIN, 15));
            centrer(g2, "JADE Multi-Agent System", w / 2, 180);

            // entrées
            for (int i = 0; i < entrees.length; i++) {
                int y = 232 + i * 62;
                boolean sel = entrees[i].equals(choisi);
                if (sel) {
                    g2.setColor(Theme.VIOLET);
                    g2.fill(new RoundRectangle2D.Double(16, y - 4, w - 32, 64, 16, 16));
                } else if (i == survol) {
                    g2.setColor(new Color(255, 255, 255, 22));
                    g2.fill(new RoundRectangle2D.Double(16, y - 4, w - 32, 64, 16, 16));
                }
                Icones.dessiner(g2, icones[i], 38, y + 15, 26, Color.WHITE);
                g2.setColor(Color.WHITE);
                g2.setFont(Theme.police(sel ? Font.BOLD : Font.PLAIN, 16));
                g2.drawString(entrees[i], 92, y + 34);
            }

            // illustration : ville + repère "P" + slogan
            int base = h - 110;
            if (base > 232 + entrees.length * 62 + 40) {
                g2.setColor(new Color(0x3A3F96));
                int[][] immeubles = {{0, 70, 26}, {24, 110, 22}, {44, 85, 30}, {72, 135, 20}, {90, 95, 26},
                    {150, 120, 22}, {170, 80, 28}, {196, 140, 20}, {214, 100, 38}};
                for (int[] b : immeubles) g2.fillRect(b[0], base - b[1], b[2], b[1] + 120);
                g2.setColor(new Color(0x8A90E8));
                for (int[] b : immeubles) {
                    for (int yy = base - b[1] + 10; yy < base - 6; yy += 14) {
                        for (int xx = b[0] + 5; xx < b[0] + b[2] - 6; xx += 8) g2.fillRect(xx, yy, 3, 5);
                    }
                }
                // repère "P" lumineux
                int cx = w / 2, cy = base - 88;
                g2.setColor(new Color(0x6E5CF0, true));
                g2.setColor(new Color(110, 92, 240, 60));
                g2.fill(new Ellipse2D.Double(cx - 46, base - 12, 92, 22));
                GeneralPath pin = new GeneralPath();
                pin.moveTo(cx, base);
                pin.curveTo(cx - 10, base - 22, cx - 34, base - 44, cx - 34, cy);
                pin.curveTo(cx - 34, cy - 46, cx + 34, cy - 46, cx + 34, cy);
                pin.curveTo(cx + 34, base - 44, cx + 10, base - 22, cx, base);
                g2.setPaint(new GradientPaint(cx, cy - 34, new Color(0x8B7BFF), cx, base, new Color(0x4B3BD0)));
                g2.fill(pin);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(3f));
                g2.draw(new Ellipse2D.Double(cx - 24, cy - 24, 48, 48));
                Icones.dessiner(g2, Icones.Type.P, cx - 19, cy - 19, 38, Color.WHITE);
                // sol + slogan
                g2.setPaint(new GradientPaint(0, base, new Color(0x262A6A), 0, h, new Color(0x1C1E4D)));
                g2.fillRect(0, base, w, h - base);
                g2.setColor(Color.WHITE);
                g2.setFont(Theme.police(Font.ITALIC, 18));
                centrer(g2, "Smart Parking", w / 2, base + 44);
                centrer(g2, "for a smarter city", w / 2 - 10, base + 72);
                coeur(g2, w / 2 + 72, base + 58, 16);
            }
            g2.dispose();
        }
    }

    private static void centrer(Graphics2D g2, String s, int cx, int y) {
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(s, cx - fm.stringWidth(s) / 2, y);
    }

    private static void coeur(Graphics2D g2, double x, double y, double s) {
        GeneralPath p = new GeneralPath();
        p.moveTo(x + s / 2, y + s * 0.9);
        p.curveTo(x - s * 0.2, y + s * 0.35, x + s * 0.05, y - s * 0.15, x + s / 2, y + s * 0.22);
        p.curveTo(x + s * 0.95, y - s * 0.15, x + s * 1.2, y + s * 0.35, x + s / 2, y + s * 0.9);
        g2.setColor(new Color(0x4C8DFF));
        g2.fill(p);
    }

    /** Une "pilule" : texte dans un fond arrondi coloré, avec un point. */
    private static class Pilule extends JComponent {
        private final String texte;
        private final Color fort, clair;
        private final float taille;

        Pilule(String texte, Color fort, Color clair, float taille) {
            this.texte = texte;
            this.fort = fort;
            this.clair = clair;
            this.taille = taille;
            setFont(Theme.police(Font.PLAIN, taille));
            FontMetrics fm = getFontMetrics(getFont());
            setPreferredSize(new Dimension(fm.stringWidth(texte) + 50, (int) (taille * 2.4)));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            int h = getHeight();
            g2.setColor(clair);
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), h, h, h));
            g2.setColor(fort);
            double d = taille * 0.85;
            g2.fill(new Ellipse2D.Double(14, h / 2.0 - d / 2, d, d));
            g2.setColor(Color.WHITE);
            g2.fill(new Ellipse2D.Double(14 + d * 0.33, h / 2.0 - d * 0.17, d * 0.34, d * 0.34));
            g2.setColor(Theme.TEXTE);
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(texte, 22 + (int) d, h / 2 + fm.getAscent() / 2 - 2);
            g2.dispose();
        }
    }

    private static class Point2 extends JComponent {
        private final Color c;
        Point2(Color c) { this.c = c; setPreferredSize(new Dimension(18, 18)); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            g2.setColor(c);
            g2.fill(new Ellipse2D.Double(1, 1, 16, 16));
            g2.dispose();
        }
    }

    private static class Separateur extends JComponent {
        Separateur() { setPreferredSize(new Dimension(2, 30)); }
        @Override protected void paintComponent(Graphics g) {
            g.setColor(new Color(0x9AA0BD));
            g.fillRect(0, 2, 2, getHeight() - 4);
        }
    }

    /** L'étoile scintillante à côté du titre. */
    private static class Etincelle extends JComponent {
        Etincelle() { setPreferredSize(new Dimension(40, 40)); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            etoile(g2, 20, 20, 17, new Color(0xF7C23B));
            etoile(g2, 33, 7, 6, new Color(0xF7C23B));
            g2.dispose();
        }
        private static void etoile(Graphics2D g2, double cx, double cy, double r, Color c) {
            GeneralPath p = new GeneralPath();
            p.moveTo(cx, cy - r);
            p.quadTo(cx + r * 0.15, cy - r * 0.15, cx + r, cy);
            p.quadTo(cx + r * 0.15, cy + r * 0.15, cx, cy + r);
            p.quadTo(cx - r * 0.15, cy + r * 0.15, cx - r, cy);
            p.quadTo(cx - r * 0.15, cy - r * 0.15, cx, cy - r);
            g2.setColor(c);
            g2.fill(p);
        }
    }

    /** Boutons de fenêtre : 0 = réduire, 1 = agrandir, 2 = fermer. */
    private class BoutonFenetre extends JComponent {
        private final int type;
        private boolean survol;
        BoutonFenetre(int type) {
            this.type = type;
            setPreferredSize(new Dimension(34, 30));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { survol = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { survol = false; repaint(); }
                @Override public void mouseClicked(MouseEvent e) {
                    if (type == 0) setState(ICONIFIED);
                    else if (type == 1) basculerAgrandir();
                    else System.exit(0);
                }
            });
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            if (survol) {
                g2.setColor(type == 2 ? Theme.ROUGE_CLAIR : new Color(0xDFE2F1));
                g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 8, 8));
            }
            g2.setColor(Theme.TEXTE);
            g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int cx = getWidth() / 2, cy = getHeight() / 2;
            if (type == 0) g2.drawLine(cx - 8, cy, cx + 8, cy);
            else if (type == 1) g2.drawRect(cx - 8, cy - 8, 16, 16);
            else { g2.drawLine(cx - 8, cy - 8, cx + 8, cy + 8); g2.drawLine(cx + 8, cy - 8, cx - 8, cy + 8); }
            g2.dispose();
        }
    }

    /** Les boutons "Add a Car" (plein) et "Leave Parking" (contour). */
    private static class BoutonAction extends JComponent {
        private final String texte;
        private final Icones.Type icone;
        private final boolean plein;
        private boolean survol;
        Runnable action = () -> { };

        BoutonAction(String texte, Icones.Type icone, boolean plein) {
            this.texte = texte;
            this.icone = icone;
            this.plein = plein;
            setPreferredSize(new Dimension(180, 56));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { survol = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { survol = false; repaint(); }
                @Override public void mouseClicked(MouseEvent e) { action.run(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            int w = getWidth(), h = getHeight();
            Color fond = plein ? (survol ? new Color(0x6B5CF0) : Theme.VIOLET) : (survol ? Theme.VIOLET_CLAIR : Color.WHITE);
            Color encre = plein ? Color.WHITE : Theme.TEXTE;
            if (plein) Theme.ombre(g2, 1, 1, w - 2, h - 4, 14);
            g2.setColor(fond);
            g2.fill(new RoundRectangle2D.Double(1, 1, w - 2, h - 4, 14, 14));
            if (!plein) {
                g2.setColor(new Color(0xB9B1F5));
                g2.setStroke(new BasicStroke(1.6f));
                g2.draw(new RoundRectangle2D.Double(1, 1, w - 3, h - 5, 14, 14));
            }
            g2.setFont(Theme.police(Font.BOLD, 17));
            FontMetrics fm = g2.getFontMetrics();
            int tw = fm.stringWidth(texte);
            int bloc = 34 + 18 + tw;
            int x0 = (w - bloc) / 2;
            Icones.dessiner(g2, icone, x0, h / 2.0 - 19, 34, plein ? Color.WHITE : Theme.VIOLET);
            g2.setColor(encre);
            g2.drawString(texte, x0 + 52, h / 2 + fm.getAscent() / 2 - 4);
            if (x0 + 52 + tw < w - 50) Icones.dessiner(g2, Icones.Type.CHEVRON, w - 46, h / 2.0 - 13, 24, encre);
            g2.dispose();
        }
    }

    /** L'illustration en haut à droite : ville, arbres, voiture blanche et panneau "P". */
    private static class Illustration extends JComponent {
        Illustration() { setPreferredSize(new Dimension(300, 120)); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            int w = getWidth(), h = getHeight();
            // halo de ciel
            g2.setPaint(new GradientPaint(0, 0, new Color(0xEEF0FA), 0, h, new Color(0xD7E3FB)));
            g2.fill(new RoundRectangle2D.Double(10, 6, w - 10, h - 6, 30, 30));
            // immeubles
            int[][] im = {{40, 52, 22}, {66, 76, 18}, {88, 60, 26}, {118, 92, 20}, {142, 66, 24}, {170, 84, 18}, {192, 58, 28}, {226, 70, 20}};
            for (int[] b : im) {
                g2.setColor(new Color(0xA9C1EE));
                g2.fillRect(b[0], h - 22 - b[1], b[2], b[1]);
                g2.setColor(new Color(0xD5E2FA));
                for (int yy = h - 16 - b[1]; yy < h - 30; yy += 9) {
                    for (int xx = b[0] + 4; xx < b[0] + b[2] - 4; xx += 6) g2.fillRect(xx, yy, 2, 4);
                }
            }
            // arbres
            for (int[] t : new int[][]{{28, 70, 20}, {58, 82, 14}, {250, 76, 16}, {226, 88, 12}}) {
                g2.setColor(new Color(0x6B4F2A));
                g2.fillRect(t[0] - 2, t[1], 4, h - 22 - t[1]);
                g2.setColor(new Color(0x3E9B43));
                g2.fill(new Ellipse2D.Double(t[0] - t[2] / 2.0, t[1] - t[2], t[2], t[2] * 1.4));
            }
            // sol
            g2.setColor(new Color(0x9DB0C7));
            g2.fill(new RoundRectangle2D.Double(10, h - 24, w - 10, 24, 10, 10));
            // voiture blanche (vue de côté)
            double cx = 90, cy = h - 26;
            g2.setColor(new Color(0, 0, 0, 40));
            g2.fill(new Ellipse2D.Double(cx - 6, cy - 4, 170, 12));
            GeneralPath caisse = new GeneralPath();
            caisse.moveTo(cx, cy - 8);
            caisse.curveTo(cx, cy - 26, cx + 8, cy - 30, cx + 30, cy - 32);
            caisse.lineTo(cx + 52, cy - 50);
            caisse.curveTo(cx + 70, cy - 60, cx + 112, cy - 60, cx + 128, cy - 44);
            caisse.lineTo(cx + 150, cy - 32);
            caisse.curveTo(cx + 162, cy - 28, cx + 164, cy - 16, cx + 160, cy - 6);
            caisse.lineTo(cx + 4, cy - 4);
            caisse.closePath();
            g2.setPaint(new GradientPaint((float) cx, (float) (cy - 60), Color.WHITE, (float) cx, (float) cy, new Color(0xD9DEE8)));
            g2.fill(caisse);
            g2.setColor(new Color(0xB8C0CF));
            g2.setStroke(new BasicStroke(1.2f));
            g2.draw(caisse);
            GeneralPath vitre = new GeneralPath();
            vitre.moveTo(cx + 58, cy - 47); vitre.curveTo(cx + 72, cy - 55, cx + 106, cy - 55, cx + 120, cy - 43);
            vitre.lineTo(cx + 132, cy - 34); vitre.lineTo(cx + 44, cy - 34); vitre.closePath();
            g2.setColor(new Color(0x2B3445));
            g2.fill(vitre);
            for (double rx : new double[]{cx + 34, cx + 126}) {
                g2.setColor(new Color(0x23262D));
                g2.fill(new Ellipse2D.Double(rx - 15, cy - 22, 30, 30));
                g2.setColor(new Color(0xC7CCD6));
                g2.fill(new Ellipse2D.Double(rx - 8, cy - 15, 16, 16));
            }
            // panneau "P"
            int px = w - 36;
            g2.setColor(new Color(0x6F7B8C));
            g2.fillRect(px - 2, 40, 4, h - 62);
            g2.setColor(new Color(0x1F5FD6));
            g2.fill(new RoundRectangle2D.Double(px - 20, 4, 40, 44, 8, 8));
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(2f));
            g2.draw(new RoundRectangle2D.Double(px - 16, 8, 32, 36, 6, 6));
            Icones.dessiner(g2, Icones.Type.P, px - 15, 11, 30, Color.WHITE);
            g2.dispose();
        }
    }

    /** Le tableau des réservations (version courte sur le tableau de bord, ou complète). */
    private class TableauReservations extends JComponent {
        private final boolean complet;
        TableauReservations(boolean complet) {
            this.complet = complet;
        }

        void rafraichir() {
            if (complet) {
                setPreferredSize(new Dimension(600, 60 + 46 * reservations.size()));
                revalidate();
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            int w = getWidth();
            String[] cols = {"Car", "Place", "Entry Time", "Price", "Status"};
            double[] largeurs = {0.21, 0.19, 0.2, 0.19, 0.21};
            int lh = complet ? 46 : 42;
            g2.setColor(new Color(0xEFF0F6));
            g2.fill(new RoundRectangle2D.Double(0, 0, w, lh, 10, 10));
            g2.setFont(Theme.police(Font.BOLD, 16));
            g2.setColor(Theme.TEXTE);
            double x = 14;
            for (int i = 0; i < cols.length; i++) {
                g2.drawString(cols[i], (float) x, lh / 2f + 6);
                x += largeurs[i] * (w - 14);
            }
            List<Reservation> lignes;
            synchronized (ParkingFrame.this) {
                lignes = new ArrayList<>(reservations);
            }
            java.util.Collections.reverse(lignes);                          // les plus récentes en haut
            int max = complet ? lignes.size() : Math.max(0, (getHeight() - lh) / lh);
            if (!complet) {
                // sur le tableau de bord : d'abord les voitures présentes, puis les plus récentes
                lignes.sort((a, b) -> Boolean.compare("Left".equals(a.statut), "Left".equals(b.statut)));
            }
            g2.setFont(Theme.police(Font.PLAIN, 16));
            for (int r = 0; r < Math.min(max, lignes.size()); r++) {
                Reservation res = lignes.get(r);
                int y = lh + r * lh;
                g2.setColor(Theme.BORDURE);
                g2.fillRect(0, y + lh - 1, w, 1);
                int min = minutesDe(res);
                double prix = res.prix >= 0 ? res.prix : prixEstime(res, min);
                String[] v = {res.voiture.toUpperCase(Locale.ROOT), res.place, res.entree.format(HM),
                        (res.prix >= 0 ? "" : "≈ ") + String.format(Locale.FRANCE, "%.3f DT", prix), res.statut};
                x = 14;
                for (int i = 0; i < cols.length; i++) {
                    if (i == 4) {
                        Color fond = "Parked".equals(v[4]) ? new Color(0xC9F0D5) : "Reserved".equals(v[4]) ? new Color(0xFFE6C7) : Theme.GRIS_PILULE;
                        Color encre = "Parked".equals(v[4]) ? new Color(0x0F6B2C) : "Reserved".equals(v[4]) ? new Color(0x9A4A00) : Theme.TEXTE_DOUX;
                        g2.setFont(Theme.police(Font.BOLD, 15));
                        FontMetrics fm = g2.getFontMetrics();
                        int pw = fm.stringWidth(v[4]) + 26;
                        g2.setColor(fond);
                        g2.fill(new RoundRectangle2D.Double(x, y + 8, pw, lh - 16, lh - 16, lh - 16));
                        g2.setColor(encre);
                        g2.drawString(v[4], (float) x + 13, y + lh / 2f + 6);
                        g2.setFont(Theme.police(Font.PLAIN, 16));
                    } else {
                        g2.setColor(Theme.TEXTE);
                        if (i == 0) g2.setFont(Theme.police(Font.BOLD, 16));
                        g2.drawString(v[i], (float) x, y + lh / 2f + 6);
                        g2.setFont(Theme.police(Font.PLAIN, 16));
                    }
                    x += largeurs[i] * (w - 14);
                }
            }
            if (lignes.isEmpty()) {
                g2.setColor(Theme.TEXTE_DOUX);
                g2.drawString("No reservation yet — click « Add a Car ».", 14, lh + 30);
            }
            g2.dispose();
        }
    }

    /** La liste "Recent Activity" : une ligne de temps verticale. */
    private class ListeActivites extends JComponent {
        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            int lh = 33;
            int max = Math.max(1, getHeight() / lh);
            List<String[]> dernieres = new ArrayList<>();
            for (int i = activites.size() - 1; i >= 0 && dernieres.size() < max; i--) dernieres.add(activites.get(i));
            if (dernieres.isEmpty()) {
                g2.setColor(Theme.TEXTE_DOUX);
                g2.setFont(Theme.police(Font.PLAIN, 15));
                g2.drawString("Waiting for agent activity…", 30, 26);
            }
            g2.setColor(new Color(0x5B4BE0));
            if (dernieres.size() > 1) g2.fillRect(9, 16, 2, (dernieres.size() - 1) * lh);
            for (int i = 0; i < dernieres.size(); i++) {
                String[] a = dernieres.get(i);
                int y = 16 + i * lh;
                Color point = "payment".equals(a[2]) ? Theme.VIOLET : "full".equals(a[2]) ? Theme.ROUGE
                        : "manager".equals(a[2]) ? Theme.ORANGE : new Color(0x3A3DB8);
                g2.setColor(point);
                g2.fill(new Ellipse2D.Double(4, y - 6, 12, 12));
                g2.setFont(Theme.police(Font.PLAIN, 15));
                g2.setColor(Theme.TEXTE_DOUX);
                g2.drawString(a[0], 30, y + 5);
                g2.setColor(Theme.TEXTE);
                String t = a[1];
                FontMetrics fm = g2.getFontMetrics();
                while (fm.stringWidth(t) > getWidth() - 100 && t.length() > 4) t = t.substring(0, t.length() - 2);
                if (!t.equals(a[1])) t = t + "…";
                g2.drawString(t, 92, y + 5);
            }
            g2.dispose();
        }
    }

    /** La page "Statistics" : chiffres clés + courbe d'occupation. */
    private class Statistiques extends JComponent {
        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            int w = getWidth();
            int servis = 0, minutesTot = 0;
            synchronized (ParkingFrame.this) {
                for (Reservation r : reservations) if (r.prix >= 0) { servis++; minutesTot += r.minutes; }
            }
            String[][] chiffres = {
                {"Total encaissé", String.format(Locale.FRANCE, "%.3f DT", total)},
                {"Voitures servies", String.valueOf(servis)},
                {"Durée moyenne", servis == 0 ? "—" : (minutesTot / servis) + " min"},
                {"Prix moyen", servis == 0 ? "—" : String.format(Locale.FRANCE, "%.3f DT", total / servis)},
                {"Occupation", (100 * voitureDeLaPlace.size() / Main.NB_PLACES) + " %"},
                {"Voitures refusées", String.valueOf(refusees)},
            };
            int cw = (w - 5 * 14) / 6;
            for (int i = 0; i < chiffres.length; i++) {
                int x = i * (cw + 14);
                g2.setColor(Theme.VIOLET_CLAIR);
                g2.fill(new RoundRectangle2D.Double(x, 0, cw, 96, 18, 18));
                g2.setColor(Theme.TEXTE);
                g2.setFont(Theme.police(Font.BOLD, 24));
                g2.drawString(chiffres[i][1], x + 16, 46);
                g2.setColor(Theme.TEXTE_DOUX);
                g2.setFont(Theme.police(Font.PLAIN, 15));
                g2.drawString(chiffres[i][0], x + 16, 76);
            }
            // courbe : nombre de places occupées pendant les 5 dernières minutes
            int top = 130, bas = getHeight() - 40, gauche = 50, droite = w - 10;
            g2.setColor(Theme.TEXTE);
            g2.setFont(Theme.police(Font.BOLD, 17));
            g2.drawString("Places occupées (5 dernières minutes, 1 point par seconde)", gauche, top - 10);
            g2.setFont(Theme.police(Font.PLAIN, 13));
            for (int v = 0; v <= Main.NB_PLACES; v += 2) {
                int y = bas - (bas - top - 10) * v / Main.NB_PLACES;
                g2.setColor(Theme.BORDURE);
                g2.drawLine(gauche, y, droite, y);
                g2.setColor(Theme.TEXTE_DOUX);
                g2.drawString(String.valueOf(v), gauche - 24, y + 5);
            }
            List<Integer> hist = new ArrayList<>(historique);
            if (hist.size() > 1) {
                GeneralPath courbe = new GeneralPath();
                GeneralPath aire = new GeneralPath();
                for (int i = 0; i < hist.size(); i++) {
                    double x = gauche + (droite - gauche) * i / 299.0;
                    double y = bas - (bas - top - 10) * hist.get(i) / (double) Main.NB_PLACES;
                    if (i == 0) { courbe.moveTo(x, y); aire.moveTo(x, bas); aire.lineTo(x, y); }
                    else { courbe.lineTo(x, y); aire.lineTo(x, y); }
                }
                aire.lineTo(gauche + (droite - gauche) * (hist.size() - 1) / 299.0, bas);
                aire.closePath();
                g2.setColor(new Color(91, 75, 224, 40));
                g2.fill(aire);
                g2.setColor(Theme.VIOLET);
                g2.setStroke(new BasicStroke(2.4f));
                g2.draw(courbe);
            }
            g2.dispose();
        }
    }
}
