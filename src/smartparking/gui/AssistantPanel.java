package smartparking.gui;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import java.util.function.Consumer;

/**
 * La page "AI Assistant" : une conversation avec le LLMManagerAgent.
 *
 * L'utilisateur écrit une demande ("Je veux une place électrique près de la sortie pour 2 h").
 * La fenêtre l'envoie au ParkingManagerAgent (GuiEvent), qui la transmet au LLMManagerAgent (REQUEST ACL).
 * La réponse revient par le même chemin et s'affiche ici, avec le RAISONNEMENT de l'assistant
 * (préférences comprises, places candidates, prix estimé, sources du RAG).
 */
public class AssistantPanel extends JPanel {

    private final Liste liste = new Liste();
    private final JScrollPane defilement;
    private final JLabel mode = new JLabel("Mode : …");
    private final JTextField saisie = new JTextField();
    private final Consumer<String> envoyer;

    static final String[] EXEMPLES = {
        "Je veux une place électrique près de la sortie pour 2 heures",
        "Il me faut une place à l'ombre pour 45 min",
        "Je cherche la place la moins chère",
        "Quels sont les tarifs ?",
        "Combien de places sont libres ?",
        "Puis-je laisser ma voiture la nuit ?",
    };

    public AssistantPanel(Consumer<String> envoyer) {
        super(new BorderLayout(0, 12));
        this.envoyer = envoyer;
        setOpaque(false);

        // ---- la conversation ----
        liste.setLayout(new BoxLayout(liste, BoxLayout.Y_AXIS));
        liste.setOpaque(false);
        liste.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        defilement = new JScrollPane(liste);
        defilement.setBorder(BorderFactory.createEmptyBorder());
        defilement.setOpaque(false);
        defilement.getViewport().setOpaque(false);
        defilement.getVerticalScrollBar().setUnitIncrement(18);
        add(defilement, BorderLayout.CENTER);
        bulle("assistant", "Bonjour ! Je suis l'assistant du parking. Dites-moi ce que vous cherchez : "
                + "type de place (standard, PMR, électrique, couverte), proche de l'entrée ou de la sortie, "
                + "la moins chère, et pour combien de temps. Je peux aussi répondre sur les règles, les tarifs et les services.", null);

        // ---- en bas : exemples + zone de saisie ----
        JPanel bas = new JPanel(new BorderLayout(0, 10));
        bas.setOpaque(false);
        JPanel exemples = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        exemples.setOpaque(false);
        for (String ex : EXEMPLES) exemples.add(new Puce(ex, () -> envoyerTexte(ex)));
        bas.add(exemples, BorderLayout.NORTH);

        JPanel ligne = new JPanel(new BorderLayout(10, 0));
        ligne.setOpaque(false);
        saisie.setFont(Theme.police(Font.PLAIN, 16));
        saisie.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0xB9B1F5), 2, true),
                BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        saisie.addActionListener(e -> envoyerTexte(saisie.getText()));
        ligne.add(saisie, BorderLayout.CENTER);
        Bouton b = new Bouton("Envoyer", () -> envoyerTexte(saisie.getText()));
        ligne.add(b, BorderLayout.EAST);
        bas.add(ligne, BorderLayout.CENTER);
        mode.setFont(Theme.police(Font.PLAIN, 13));
        mode.setForeground(Theme.TEXTE_DOUX);
        bas.add(mode, BorderLayout.SOUTH);
        add(bas, BorderLayout.SOUTH);
    }

    private void envoyerTexte(String t) {
        if (t == null || t.trim().isEmpty()) return;
        saisie.setText("");
        envoyer.accept(t.trim());
    }

    public void setMode(String m) {
        mode.setText("Assistant : " + m + "   ·   RAG : règlement, tarifs, services, fonctionnement   ·   PathFinder A*");
    }

    /** Ajoute un message ("user" ou "assistant") avec, pour l'assistant, son raisonnement. */
    public void bulle(String role, String texte, List<String> details) {
        boolean moi = "user".equals(role);
        JPanel rangee = new JPanel(new FlowLayout(moi ? FlowLayout.RIGHT : FlowLayout.LEFT, 0, 6));
        rangee.setOpaque(false);
        Bulle bu = new Bulle(moi, texte, details);
        rangee.add(bu);
        rangee.setAlignmentX(LEFT_ALIGNMENT);
        rangee.setMaximumSize(new Dimension(Integer.MAX_VALUE, rangee.getPreferredSize().height));
        liste.add(rangee);
        liste.revalidate();
        SwingUtilities.invokeLater(() -> {
            liste.revalidate();
            Rectangle r = new Rectangle(0, liste.getHeight() + 2000, 1, 1);
            liste.scrollRectToVisible(r);
            defilement.getVerticalScrollBar().setValue(defilement.getVerticalScrollBar().getMaximum());
        });
    }

    /** Le conteneur des bulles : il suit la largeur de la zone visible. */
    private static class Liste extends JPanel implements Scrollable {
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 18; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return 200; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    /** Une bulle de conversation. */
    private class Bulle extends JPanel {
        private final boolean moi;

        Bulle(boolean moi, String texte, List<String> details) {
            this.moi = moi;
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
            JLabel qui = new JLabel(moi ? "Vous" : "LLMManagerAgent");
            qui.setFont(Theme.police(Font.BOLD, 13));
            qui.setForeground(moi ? new Color(0xE6E2FF) : Theme.VIOLET);
            add(qui);
            add(Box.createVerticalStrut(4));
            int largeur = Math.max(420, (int) ((liste.getWidth() > 0 ? liste.getWidth() : 1100) * 0.62));
            Font f = Theme.police(Font.PLAIN, 16);
            int besoin = getFontMetrics(f).stringWidth(texte) + 10;
            if (details != null) for (String d : details) besoin = Math.max(besoin, getFontMetrics(Theme.police(Font.PLAIN, 13)).stringWidth(d) + 30);
            int l = Math.min(largeur, besoin);
            add(etiquette(texte, f, moi ? Color.WHITE : Theme.TEXTE, l));
            if (details != null && !details.isEmpty()) {
                add(Box.createVerticalStrut(8));
                JLabel t = new JLabel("Raisonnement");
                t.setFont(Theme.police(Font.BOLD, 12));
                t.setForeground(Theme.TEXTE_DOUX);
                add(t);
                StringBuilder sb = new StringBuilder();
                for (String d : details) sb.append(sb.length() > 0 ? "\n" : "").append("•  ").append(d);
                add(etiquette(sb.toString(), Theme.police(Font.PLAIN, 13), Theme.TEXTE_DOUX, l));
            }
        }

        private JLabel etiquette(String texte, Font f, Color c, int largeur) {
            String h = texte.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
            JLabel lb = new JLabel("<html><div style='width:" + largeur + "px'>" + h + "</div></html>");
            lb.setFont(f);
            lb.setForeground(c);
            lb.setAlignmentX(LEFT_ALIGNMENT);
            return lb;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            g2.setColor(moi ? Theme.VIOLET : new Color(0xF3F1FE));
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, 22, 22));
            if (!moi) {
                g2.setColor(new Color(0xD8D1FA));
                g2.setStroke(new BasicStroke(1.2f));
                g2.draw(new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, 22, 22));
            }
            g2.dispose();
        }
    }

    /** Une suggestion cliquable. */
    private static class Puce extends JComponent {
        private final String texte;
        private boolean survol;

        Puce(String texte, Runnable action) {
            this.texte = texte;
            setFont(Theme.police(Font.PLAIN, 14));
            FontMetrics fm = getFontMetrics(getFont());
            setPreferredSize(new Dimension(fm.stringWidth(texte) + 28, 34));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText("Envoyer cette demande à l'assistant");
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { survol = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { survol = false; repaint(); }
                @Override public void mouseClicked(MouseEvent e) { action.run(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.lisse(g);
            g2.setColor(survol ? new Color(0xDCD6FB) : Theme.VIOLET_CLAIR);
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), getHeight(), getHeight()));
            g2.setColor(Theme.VIOLET);
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(texte, 14, getHeight() / 2 + fm.getAscent() / 2 - 2);
            g2.dispose();
        }
    }

    /** Le bouton "Envoyer". */
    private static class Bouton extends JComponent {
        private final String texte;
        private boolean survol;

        Bouton(String texte, Runnable action) {
            this.texte = texte;
            setPreferredSize(new Dimension(130, 48));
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
            g2.setColor(survol ? new Color(0x6B5CF0) : Theme.VIOLET);
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 14, 14));
            g2.setColor(Color.WHITE);
            g2.setFont(Theme.police(Font.BOLD, 16));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(texte, (getWidth() - fm.stringWidth(texte)) / 2, getHeight() / 2 + fm.getAscent() / 2 - 3);
            g2.dispose();
        }
    }

    @SuppressWarnings("unused")
    private static JLabel centre(String s) {
        return new JLabel(s, SwingConstants.CENTER);
    }
}
