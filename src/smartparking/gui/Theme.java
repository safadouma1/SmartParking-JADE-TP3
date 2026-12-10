package smartparking.gui;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.util.Arrays;

/**
 * Les couleurs, les polices et les "cartes" arrondies de l'interface.
 * Tout le style est ici : pour changer une couleur, il suffit de la modifier une seule fois.
 */
public final class Theme {

    private Theme() { }

    // ---- couleurs ----
    public static final Color FOND = new Color(0xEEF0FA);
    public static final Color BLANC = Color.WHITE;
    public static final Color TEXTE = new Color(0x1B1D3A);
    public static final Color TEXTE_DOUX = new Color(0x5D6283);
    public static final Color BORDURE = new Color(0xE3E5F2);
    public static final Color MENU_HAUT = new Color(0x22245A);
    public static final Color MENU_BAS = new Color(0x2F3280);
    public static final Color VIOLET = new Color(0x5B4BE0);
    public static final Color VIOLET_CLAIR = new Color(0xECE8FD);
    public static final Color VERT = new Color(0x22A447);
    public static final Color VERT_PLACE = new Color(0x2DB34A);
    public static final Color VERT_CLAIR = new Color(0xDDF5E6);
    public static final Color ROUGE = new Color(0xE5383B);
    public static final Color ROUGE_CLAIR = new Color(0xFDE4E5);
    public static final Color BLEU = new Color(0x3B6FF5);
    public static final Color BLEU_CLAIR = new Color(0xE3ECFD);
    public static final Color ORANGE = new Color(0xF26B2A);
    public static final Color GRIS_PILULE = new Color(0xE9EAF2);

    // ---- polices ----
    public static final String FAMILLE = choisirFamille();

    public static Font police(int style, float taille) {
        return new Font(FAMILLE, style, Math.round(taille));
    }

    private static String choisirFamille() {
        String[] dispo = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        for (String f : new String[]{"Segoe UI", "Inter", "Roboto", "Helvetica Neue", "Arial"}) {
            if (Arrays.asList(dispo).contains(f)) return f;
        }
        return Font.SANS_SERIF;
    }

    /** Active l'anticrénelage (bords lisses) pour tous les dessins. */
    public static Graphics2D lisse(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g2;
    }

    /** Dessine une ombre douce sous un rectangle arrondi. */
    public static void ombre(Graphics2D g2, int x, int y, int w, int h, int r) {
        for (int i = 6; i >= 1; i--) {
            g2.setColor(new Color(40, 45, 110, 5));
            g2.fillRoundRect(x - i + 1, y - i + 3, w + 2 * i - 2, h + 2 * i - 2, r + i, r + i);
        }
    }

    /**
     * Une "carte" : panneau blanc aux coins arrondis, avec une ombre douce.
     * On peut lui donner une autre couleur de fond et une couleur de bordure.
     */
    public static class Carte extends JPanel {
        private final Color fond;
        private final Color bord;
        private final int rayon;

        public Carte(LayoutManager layout) {
            this(layout, BLANC, BORDURE, 22);
        }

        public Carte(LayoutManager layout, Color fond, Color bord, int rayon) {
            super(layout);
            this.fond = fond;
            this.bord = bord;
            this.rayon = rayon;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = lisse(g);
            int w = getWidth() - 12, h = getHeight() - 12;
            ombre(g2, 6, 4, w, h, rayon);
            g2.setColor(fond);
            g2.fillRoundRect(6, 4, w, h, rayon, rayon);
            if (bord != null) {
                g2.setColor(bord);
                g2.setStroke(new BasicStroke(1.2f));
                g2.drawRoundRect(6, 4, w, h, rayon, rayon);
            }
            g2.dispose();
        }
    }

    /** Fond dégradé vertical (utilisé par le menu de gauche). */
    public static void degrade(Graphics2D g2, int w, int h, Color haut, Color bas) {
        g2.setPaint(new GradientPaint(0, 0, haut, 0, h, bas));
        g2.fillRect(0, 0, w, h);
    }
}
