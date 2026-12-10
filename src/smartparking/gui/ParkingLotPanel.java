package smartparking.gui;

import smartparking.Main;
import smartparking.model.PlanParking;
import smartparking.model.TypePlace;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Le parking vu de dessus : 10 places (P1 à P5 en haut, P6 à P10 en bas),
 * l'allée au milieu, l'entrée avec sa guérite et sa barrière à gauche, des arbres autour.
 * VERT = libre, ROUGE = occupée (ou réservée). Un clic sur une place rouge propose de faire partir la voiture.
 */
public class ParkingLotPanel extends JPanel {

    private final Map<String, String> voitures = new LinkedHashMap<>();   // place -> voiture (null = libre)
    private final Map<String, Rectangle> zones = new LinkedHashMap<>();   // place -> rectangle à l'écran
    private Consumer<String> surClicVoiture = v -> { };
    private List<int[]> chemin = new ArrayList<>();                      // dernier trajet A* (cases de la grille)
    private String cheminPlace = "";

    // repères pour convertir une case de la grille (PlanParking) en pixels, mis à jour à chaque dessin
    private double gPx0, gPw, gHaut, gBas, gRangH, gLy, gAx, gAw;

    public ParkingLotPanel() {
        setOpaque(false);
        for (int i = 1; i <= Main.NB_PLACES; i++) voitures.put("place-" + i, null);
        setToolTipText("");
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                String v = voitureSous(e.getX(), e.getY());
                if (v != null) surClicVoiture.accept(v);
            }
        });
        addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                setCursor(voitureSous(e.getX(), e.getY()) != null
                        ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
            }
        });
    }

    public void setSurClicVoiture(Consumer<String> action) {
        surClicVoiture = action;
    }

    /** Affiche le trajet calculé par le PathFinder A* (de l'entrée jusqu'à la place). */
    public void setChemin(String place, List<int[]> c) {
        cheminPlace = place;
        chemin = c == null ? new ArrayList<>() : new ArrayList<>(c);
        repaint();
    }

    private double xCase(int col) {
        if (col <= 0) return gAx + gAw * 0.03;
        if (col >= PlanParking.COLONNES - 1) return gAx + gAw - gAw * 0.012;
        return gPx0 + gPw / 2 + (col - 3) / 2.0 * gPw;
    }

    private double yCase(int ligne) {
        if (ligne <= 1) return gHaut + gRangH / 2;
        if (ligne >= 5) return gBas + gRangH / 2;
        if (ligne == 2) return (gHaut + gRangH + gLy) / 2;
        if (ligne == 4) return (gBas + gLy) / 2;
        return gLy;
    }

    public void setPlace(String place, String voiture) {
        voitures.put(place, voiture);
        repaint();
    }

    private String voitureSous(int x, int y) {
        for (Map.Entry<String, Rectangle> e : zones.entrySet()) {
            if (e.getValue().contains(x, y)) return voitures.get(e.getKey());
        }
        return null;
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        for (Map.Entry<String, Rectangle> z : zones.entrySet()) {
            if (z.getValue().contains(e.getPoint())) {
                String v = voitures.get(z.getKey());
                String p = z.getKey().replace("place-", "P");
                return v == null ? p + " : libre" : p + " : " + v + " (cliquez pour la faire partir)";
            }
        }
        return null;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.lisse(g);
        int w = getWidth(), h = getHeight();
        Shape cadre = new RoundRectangle2D.Double(0, 0, w, h, 26, 26);
        g2.setClip(cadre);

        // ---- herbe ----
        g2.setPaint(new GradientPaint(0, 0, new Color(0x7CC765), 0, h, new Color(0x5FAE4E)));
        g2.fillRect(0, 0, w, h);

        // ---- asphalte ----
        double mx = w * 0.025, my = h * 0.035;
        double ax = mx, ay = my, aw = w - 2 * mx, ah = h - 2 * my;
        g2.setColor(new Color(0xC9CDD3));                                     // bordure de trottoir
        g2.fill(new RoundRectangle2D.Double(ax - 4, ay - 4, aw + 8, ah + 8, 16, 16));
        g2.setColor(new Color(0x50545C));
        g2.fill(new RoundRectangle2D.Double(ax, ay, aw, ah, 12, 12));

        // zone d'entrée : coins en herbe en haut et en bas à gauche
        double gauche = aw * 0.165;                    // largeur de la zone d'entrée
        double rangH = ah * 0.355;                     // hauteur d'une rangée de places
        double margeR = ah * 0.035;
        Color herbe = new Color(0x6BBB57);
        g2.setColor(new Color(0xC9CDD3));
        g2.fill(new RoundRectangle2D.Double(ax - 4, ay - 4, gauche * 0.78 + 4, rangH * 0.78 + 4, 14, 14));
        g2.fill(new RoundRectangle2D.Double(ax - 4, ay + ah - rangH * 0.78, gauche * 0.78 + 4, rangH * 0.78 + 4, 14, 14));
        g2.setColor(herbe);
        g2.fill(new RoundRectangle2D.Double(ax - 4, ay - 4, gauche * 0.78, rangH * 0.78, 14, 14));
        g2.fill(new RoundRectangle2D.Double(ax - 4, ay + ah - rangH * 0.78 + 4, gauche * 0.78, rangH * 0.78, 14, 14));

        // ---- les places ----
        double px0 = ax + gauche, pw = (aw - gauche - aw * 0.015) / 5.0;
        double hautY = ay + margeR, basY = ay + ah - margeR - rangH;
        zones.clear();
        for (int i = 1; i <= Main.NB_PLACES; i++) {
            int col = (i - 1) % 5;
            boolean haut = i <= 5;
            double x = px0 + col * pw, y = haut ? hautY : basY;
            String nom = "place-" + i;
            boolean libre = voitures.get(nom) == null;
            // lignes blanches
            g2.setColor(new Color(0xF4F5F7));
            g2.fill(new Rectangle2D.Double(x, y, pw, rangH));
            // dalle colorée
            Color c = libre ? Theme.VERT_PLACE : Theme.ROUGE;
            double in = Math.max(3, pw * 0.035);
            g2.setPaint(new GradientPaint((float) x, (float) y, c.brighter(), (float) x, (float) (y + rangH), c));
            g2.fill(new Rectangle2D.Double(x + in, y + in, pw - 2 * in, rangH - 2 * in));
            g2.setColor(new Color(255, 255, 255, 60));
            g2.setStroke(new BasicStroke(1.2f));
            g2.draw(new Rectangle2D.Double(x + in + 3, y + in + 3, pw - 2 * in - 6, rangH - 2 * in - 6));
            // voiture (contour blanc) + numéro
            double ic = Math.min(pw, rangH) * 0.42;
            Icones.dessiner(g2, Icones.Type.VOITURE, x + pw / 2 - ic / 2, y + rangH * 0.16, ic, Color.WHITE);
            dessinerVoitureContour(g2, x + pw / 2 - ic / 2, y + rangH * 0.16, ic, c);
            g2.setColor(Color.WHITE);
            g2.setFont(Theme.police(java.awt.Font.BOLD, (float) Math.max(14, rangH * 0.19)));
            FontMetrics fm = g2.getFontMetrics();
            String lbl = "P" + i;
            g2.drawString(lbl, (float) (x + pw / 2 - fm.stringWidth(lbl) / 2.0), (float) (y + rangH * 0.84));
            zones.put(nom, new Rectangle((int) x, (int) y, (int) pw, (int) rangH));
            // badge du type de place (PMR, électrique, couverte)
            TypePlace t = PlanParking.type(i);
            if (t != TypePlace.STANDARD) {
                String b = t == TypePlace.PMR ? "PMR" : t == TypePlace.ELECTRIQUE ? "EV" : "COUV.";
                Color fb = t == TypePlace.PMR ? new Color(0x1E5BD8) : t == TypePlace.ELECTRIQUE ? new Color(0xF5B400) : new Color(0x6B4FD8);
                g2.setFont(Theme.police(java.awt.Font.BOLD, (float) Math.max(11, rangH * 0.1)));
                FontMetrics fb2 = g2.getFontMetrics();
                double bw0 = fb2.stringWidth(b) + 12, bh0 = fb2.getHeight() + 2;
                double bx0 = x + pw - in - bw0 - 4, by0 = y + in + 4;
                g2.setColor(fb);
                g2.fill(new RoundRectangle2D.Double(bx0, by0, bw0, bh0, bh0, bh0));
                g2.setColor(t == TypePlace.ELECTRIQUE ? new Color(0x3A2A00) : Color.WHITE);
                g2.drawString(b, (float) (bx0 + 6), (float) (by0 + fb2.getAscent() + 1));
            }
        }
        gPx0 = px0; gPw = pw; gHaut = hautY; gBas = basY; gRangH = rangH; gLy = ay + ah / 2; gAx = ax; gAw = aw;

        // ---- l'allée : pointillés + flèche ----
        double ly = ay + ah / 2;
        g2.setColor(new Color(0xF4F5F7));
        g2.setStroke(new BasicStroke((float) Math.max(2.5, h * 0.008), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        double tiret = aw * 0.045, pas = aw * 0.075;
        double flecheX = px0 + (aw - gauche) * 0.42;
        for (double x = ax + aw * 0.13; x < ax + aw - tiret * 0.5; x += pas) {
            if (x + tiret > flecheX - aw * 0.03 && x < flecheX + aw * 0.09) continue;   // place pour la flèche
            g2.draw(new java.awt.geom.Line2D.Double(x, ly, x + tiret, ly));
        }
        double fl = aw * 0.08, fh = h * 0.045;
        GeneralPath fleche = new GeneralPath();
        fleche.moveTo(flecheX, ly - fh * 0.32); fleche.lineTo(flecheX + fl * 0.62, ly - fh * 0.32);
        fleche.lineTo(flecheX + fl * 0.62, ly - fh); fleche.lineTo(flecheX + fl, ly);
        fleche.lineTo(flecheX + fl * 0.62, ly + fh); fleche.lineTo(flecheX + fl * 0.62, ly + fh * 0.32);
        fleche.lineTo(flecheX, ly + fh * 0.32); fleche.closePath();
        g2.fill(fleche);

        // ---- guérite + barrière (entrée) ----
        double bw = aw * 0.05, bh = ah * 0.13;
        double bx = ax + aw * 0.015, by = ly - bh * 1.55;
        g2.setColor(new Color(0, 0, 0, 50));
        g2.fill(new RoundRectangle2D.Double(bx + 4, by + 5, bw, bh, 6, 6));
        g2.setColor(new Color(0xE7EAEE));
        g2.fill(new RoundRectangle2D.Double(bx, by, bw, bh, 6, 6));
        g2.setColor(new Color(0x9FB4C8));
        g2.fill(new RoundRectangle2D.Double(bx + bw * 0.18, by + bh * 0.22, bw * 0.64, bh * 0.32, 4, 4));
        g2.setColor(new Color(0x8C939C));
        g2.fill(new RoundRectangle2D.Double(bx - 2, by - bh * 0.12, bw + 4, bh * 0.16, 4, 4));
        // barrière rayée rouge et blanc, en diagonale
        double x1 = bx + bw, y1 = by + bh * 0.85, x2 = bx + aw * 0.145, y2 = by - bh * 0.05;
        float ep = (float) Math.max(4, h * 0.014);
        g2.setStroke(new BasicStroke(ep, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int segments = 6;
        for (int k = 0; k < segments; k++) {
            g2.setColor(k % 2 == 0 ? new Color(0xE5383B) : Color.WHITE);
            double t1 = k / (double) segments, t2 = (k + 1) / (double) segments;
            g2.draw(new java.awt.geom.Line2D.Double(x1 + (x2 - x1) * t1, y1 + (y2 - y1) * t1, x1 + (x2 - x1) * t2, y1 + (y2 - y1) * t2));
        }
        g2.setColor(new Color(0x3A3F47));
        g2.fill(new Ellipse2D.Double(x1 - ep, y1 - ep, ep * 2, ep * 2));

        // ---- obstacles du plan (évités par le PathFinder A*) ----
        double o = Math.min(pw, rangH) * 0.16;
        for (int[] pi : PlanParking.PILIERS) {
            double cx = xCase(pi[1]), cy = yCase(pi[0]);
            g2.setColor(new Color(0x8A8F98));
            g2.fill(new RoundRectangle2D.Double(cx - o / 2, cy - o / 2, o, o, 4, 4));
            g2.setColor(new Color(0x2F333A));
            g2.setStroke(new BasicStroke(1.5f));
            g2.draw(new RoundRectangle2D.Double(cx - o / 2, cy - o / 2, o, o, 4, 4));
        }
        {   // cône de travaux
            double cx = xCase(PlanParking.TRAVAUX[1]), cy = yCase(PlanParking.TRAVAUX[0]);
            double s0 = o * 1.5;
            GeneralPath cone = new GeneralPath();
            cone.moveTo(cx, cy - s0 * 0.75); cone.lineTo(cx + s0 * 0.45, cy + s0 * 0.45); cone.lineTo(cx - s0 * 0.45, cy + s0 * 0.45); cone.closePath();
            g2.setColor(new Color(0xFF7A1A));
            g2.fill(cone);
            g2.setColor(Color.WHITE);
            g2.fill(new Rectangle2D.Double(cx - s0 * 0.2, cy - s0 * 0.05, s0 * 0.4, s0 * 0.14));
            g2.setColor(new Color(0x3A3F47));
            g2.fill(new RoundRectangle2D.Double(cx - s0 * 0.6, cy + s0 * 0.42, s0 * 1.2, s0 * 0.16, 4, 4));
        }

        // ---- le dernier trajet A* (entrée -> place) ----
        if (chemin.size() > 1) {
            GeneralPath tr = new GeneralPath();
            for (int k = 0; k < chemin.size(); k++) {
                double cx = xCase(chemin.get(k)[1]), cy = yCase(chemin.get(k)[0]);
                if (k == 0) tr.moveTo(cx, cy); else tr.lineTo(cx, cy);
            }
            float ep2 = (float) Math.max(4, h * 0.012);
            g2.setColor(new Color(91, 75, 224, 90));
            g2.setStroke(new BasicStroke(ep2 * 2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(tr);
            g2.setColor(new Color(0xB9AEFF));
            g2.setStroke(new BasicStroke(ep2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{ep2 * 2.2f, ep2 * 1.6f}, 0f));
            g2.draw(tr);
            int[] fin = chemin.get(chemin.size() - 1);
            double fx = xCase(fin[1]), fy = yCase(fin[0]);
            g2.setColor(Theme.VIOLET);
            g2.fill(new Ellipse2D.Double(fx - ep2 * 1.6, fy - ep2 * 1.6, ep2 * 3.2, ep2 * 3.2));
            g2.setColor(Color.WHITE);
            g2.fill(new Ellipse2D.Double(fx - ep2 * 0.7, fy - ep2 * 0.7, ep2 * 1.4, ep2 * 1.4));
            // étiquette
            String et = "A* → " + cheminPlace.replace("place-", "P") + " (" + (chemin.size() - 1) + " cases)";
            g2.setFont(Theme.police(java.awt.Font.BOLD, (float) Math.max(12, h * 0.03)));
            FontMetrics fe = g2.getFontMetrics();
            double ew = fe.stringWidth(et) + 18, eh = fe.getHeight() + 6;
            double ex = ax + aw - ew - 10, ey = ay + ah / 2 + h * 0.06;
            g2.setColor(new Color(27, 29, 58, 210));
            g2.fill(new RoundRectangle2D.Double(ex, ey, ew, eh, eh, eh));
            g2.setColor(Color.WHITE);
            g2.drawString(et, (float) (ex + 9), (float) (ey + fe.getAscent() + 3));
        }

        // ---- arbres ----
        double r = Math.min(w, h) * 0.055;
        double[][] arbres = {
            {ax + gauche * 0.22, ay + rangH * 0.18}, {ax + gauche * 0.55, ay + rangH * 0.35}, {ax + gauche * 0.18, ay + rangH * 0.55},
            {ax + gauche * 0.25, ay + ah - rangH * 0.2}, {ax + gauche * 0.58, ay + ah - rangH * 0.42}, {ax + gauche * 0.15, ay + ah - rangH * 0.55},
            {w - r * 0.3, h * 0.12}, {w - r * 0.2, h * 0.38}, {w - r * 0.35, h * 0.64}, {w - r * 0.2, h * 0.9},
            {w * 0.42, h + r * 0.35}, {w * 0.75, h + r * 0.4}, {w * 0.6, -r * 0.4},
        };
        for (double[] a : arbres) arbre(g2, a[0], a[1], r);

        g2.setClip(null);
        g2.dispose();
    }

    /** Petite retouche : dessine les vitres de la voiture de la couleur de la place, pour un rendu "contour". */
    private void dessinerVoitureContour(Graphics2D g2, double x, double y, double s, Color fond) {
        // l'icône pleine est blanche ; on "creuse" légèrement l'intérieur avec la couleur de la place
        Graphics2D d = (Graphics2D) g2.create();
        d.translate(x, y);
        d.scale(s / 24.0, s / 24.0);
        d.setColor(fond);
        d.fill(new RoundRectangle2D.Double(4.6, 11.2, 14.8, 5.4, 2.6, 2.6));
        d.setColor(Color.WHITE);
        d.fill(new Ellipse2D.Double(5.4, 12.2, 3, 3));
        d.fill(new Ellipse2D.Double(15.6, 12.2, 3, 3));
        d.dispose();
    }

    private static void arbre(Graphics2D g2, double cx, double cy, double r) {
        g2.setColor(new Color(0, 0, 0, 45));
        g2.fill(new Ellipse2D.Double(cx - r + r * 0.25, cy - r + r * 0.3, 2 * r, 2 * r));
        g2.setColor(new Color(0x2F7D32));
        g2.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        g2.setColor(new Color(0x3F9A3F));
        g2.fill(new Ellipse2D.Double(cx - r * 0.75, cy - r * 0.85, r * 1.3, r * 1.3));
        g2.setColor(new Color(0x5DB85A));
        g2.fill(new Ellipse2D.Double(cx - r * 0.5, cy - r * 0.7, r * 0.6, r * 0.6));
    }
}
