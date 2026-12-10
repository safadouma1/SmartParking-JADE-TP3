package smartparking.gui;

import javax.swing.Icon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.RoundRectangle2D;

/**
 * Les petites icônes de l'interface, dessinées avec Java2D (aucune image à charger).
 * Chaque méthode dessine une icône dans un carré (x, y, taille) avec une couleur.
 */
public final class Icones {

    private Icones() { }

    public enum Type { VOITURE, P, PIECES, MAISON, CALENDRIER, BARRES, PERSONNES, ENGRENAGE, INFO,
        HORLOGE, ECLAIR, CLOCHE, LISTE, VOITURE_PLUS, VOITURE_SORTIE, CHEVRON, FLECHE }

    /** Une icône Swing (pour un JLabel ou un JButton). */
    public static Icon icone(Type type, int taille, Color couleur) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = Theme.lisse(g);
                dessiner(g2, type, x, y, taille, couleur);
                g2.dispose();
            }
            @Override public int getIconWidth() { return taille; }
            @Override public int getIconHeight() { return taille; }
        };
    }

    public static void dessiner(Graphics2D g, Type type, double x, double y, double s, Color c) {
        g = (Graphics2D) g.create();
        g.translate(x, y);
        g.scale(s / 24.0, s / 24.0);          // on dessine toujours dans un carré de 24 x 24
        g.setColor(c);
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (type) {
            case VOITURE: voiture(g, c, true); break;
            case P: lettreP(g, c); break;
            case PIECES: pieces(g, c); break;
            case MAISON: {
                GeneralPath p = new GeneralPath();
                p.moveTo(3, 11); p.lineTo(12, 3); p.lineTo(21, 11); p.lineTo(19, 11); p.lineTo(19, 21);
                p.lineTo(14.5, 21); p.lineTo(14.5, 15); p.lineTo(9.5, 15); p.lineTo(9.5, 21); p.lineTo(5, 21); p.lineTo(5, 11);
                p.closePath();
                g.fill(p);
                break;
            }
            case CALENDRIER:
                g.draw(new RoundRectangle2D.Double(3.5, 5, 17, 15.5, 4, 4));
                ln(g, 3, 10, 21, 10);
                ln(g, 8, 3, 8, 7); ln(g, 16, 3, 16, 7);
                for (int i = 0; i < 3; i++) { g.fillRect(7 + i * 4, 13, 2, 2); g.fillRect(7 + i * 4, 17, 2, 2); }
                break;
            case BARRES:
                g.fill(new RoundRectangle2D.Double(3, 12, 4.5, 9, 2, 2));
                g.fill(new RoundRectangle2D.Double(9.75, 7, 4.5, 14, 2, 2));
                g.fill(new RoundRectangle2D.Double(16.5, 3, 4.5, 18, 2, 2));
                break;
            case PERSONNES:
                g.fill(new Ellipse2D.Double(5, 3.5, 7, 7));
                g.fill(new Arc2D.Double(1.5, 12, 14, 14, 0, 180, Arc2D.CHORD));
                g.fill(new Ellipse2D.Double(14, 5, 5.5, 5.5));
                g.fill(new Arc2D.Double(12.5, 12.5, 10, 11, 0, 180, Arc2D.CHORD));
                break;
            case ENGRENAGE: engrenage(g, c); break;
            case INFO:
                g.draw(new Ellipse2D.Double(3, 3, 18, 18));
                ln(g, 12, 11, 12, 17);
                g.fill(new Ellipse2D.Double(10.8, 6.5, 2.4, 2.4));
                break;
            case HORLOGE:
                g.draw(new Ellipse2D.Double(3, 3, 18, 18));
                ln(g, 12, 7, 12, 12); ln(g, 12, 12, 15.5, 14);
                break;
            case ECLAIR: {
                GeneralPath p = new GeneralPath();
                p.moveTo(14, 1.5); p.lineTo(4.5, 13.5); p.lineTo(11, 13.5); p.lineTo(9.5, 22.5);
                p.lineTo(19.5, 9.5); p.lineTo(13, 9.5); p.closePath();
                g.fill(p);
                break;
            }
            case CLOCHE: {
                GeneralPath p = new GeneralPath();
                p.moveTo(12, 3); p.curveTo(7, 3, 5.5, 7, 5.5, 11); p.lineTo(5.5, 15); p.lineTo(3.5, 18);
                p.lineTo(20.5, 18); p.lineTo(18.5, 15); p.lineTo(18.5, 11); p.curveTo(18.5, 7, 17, 3, 12, 3); p.closePath();
                g.fill(p);
                g.fill(new Ellipse2D.Double(9.5, 18.5, 5, 4));
                break;
            }
            case LISTE:
                g.draw(new RoundRectangle2D.Double(4.5, 4, 15, 18, 3, 3));
                g.fill(new RoundRectangle2D.Double(8, 2, 8, 4, 2, 2));
                ln(g, 8.5, 11, 15.5, 11); ln(g, 8.5, 14.5, 15.5, 14.5); ln(g, 8.5, 18, 13, 18);
                break;
            case VOITURE_PLUS: {
                Graphics2D d = (Graphics2D) g.create();
                d.translate(0, 4); d.scale(0.8, 0.8);
                voiture(d, c, true);
                d.dispose();
                g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                ln(g, 20, 1.5, 20, 8.5); ln(g, 16.5, 5, 23.5, 5);
                break;
            }
            case VOITURE_SORTIE:
                g.draw(new RoundRectangle2D.Double(3, 3, 9, 18, 2, 2));
                g.translate(8, 8); g.scale(0.62, 0.62);
                voiture(g, c, true);
                break;
            case CHEVRON:
                g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                ln(g, 9, 5, 16, 12); ln(g, 16, 12, 9, 19);
                break;
            case FLECHE:
                ln(g, 4, 12, 20, 12); ln(g, 14, 6, 20, 12); ln(g, 20, 12, 14, 18);
                break;
            default:
                break;
        }
        g.dispose();
    }

    private static void ln(Graphics2D g, double x1, double y1, double x2, double y2) {
        g.draw(new java.awt.geom.Line2D.Double(x1, y1, x2, y2));
    }

    /** Une voiture vue de face (comme sur les places et les cartes). */
    static void voiture(Graphics2D g, Color c, boolean plein) {
        GeneralPath toit = new GeneralPath();
        toit.moveTo(6, 10); toit.lineTo(7.8, 5.5); toit.curveTo(8.2, 4.6, 8.8, 4.2, 9.8, 4.2);
        toit.lineTo(14.2, 4.2); toit.curveTo(15.2, 4.2, 15.8, 4.6, 16.2, 5.5); toit.lineTo(18, 10);
        if (plein) {
            g.fill(new RoundRectangle2D.Double(2.5, 9.5, 19, 8.5, 4, 4));
            g.fill(toit);
            g.fill(new RoundRectangle2D.Double(4, 17, 3.8, 3.6, 1.5, 1.5));
            g.fill(new RoundRectangle2D.Double(16.2, 17, 3.8, 3.6, 1.5, 1.5));
            Color fond = c.getRed() + c.getGreen() + c.getBlue() > 600 ? new Color(0, 0, 0, 90) : new Color(255, 255, 255, 235);
            g.setColor(fond);
            g.fill(new Ellipse2D.Double(5, 12, 3.2, 3.2));
            g.fill(new Ellipse2D.Double(15.8, 12, 3.2, 3.2));
            g.fill(new RoundRectangle2D.Double(9.5, 13, 5, 1.6, 1, 1));
            g.fill(new RoundRectangle2D.Double(8.4, 6, 7.2, 3.4, 1, 1));
            g.setColor(c);
        } else {
            g.draw(new RoundRectangle2D.Double(2.5, 9.5, 19, 8.5, 4, 4));
            g.draw(toit);
            ln(g, 5, 18, 5, 20.5); ln(g, 19, 18, 19, 20.5);
            g.fill(new Ellipse2D.Double(5.2, 12.3, 3, 3));
            g.fill(new Ellipse2D.Double(15.8, 12.3, 3, 3));
        }
    }

    private static void lettreP(Graphics2D g, Color c) {
        g.setFont(new Font(Theme.FAMILLE, Font.BOLD, 20));
        FontMetrics fm = g.getFontMetrics();
        g.drawString("P", 12 - fm.stringWidth("P") / 2f, 12 + fm.getAscent() / 2f - 2.5f);
    }

    private static void pieces(Graphics2D g, Color c) {
        for (int i = 0; i < 3; i++) {
            double y = 14 - i * 4.5;
            g.fill(new RoundRectangle2D.Double(3, y, 14, 6, 6, 6));
            g.setColor(new Color(255, 255, 255, 130));
            g.draw(new java.awt.geom.Line2D.Double(5, y + 3, 15, y + 3));
            g.setColor(c);
        }
        g.fill(new Ellipse2D.Double(12, 12, 10, 10));
        g.setColor(new Color(255, 255, 255, 170));
        g.draw(new Ellipse2D.Double(14.5, 14.5, 5, 5));
        g.setColor(c);
    }

    private static void engrenage(Graphics2D g, Color c) {
        for (int i = 0; i < 8; i++) {
            Graphics2D d = (Graphics2D) g.create();
            d.rotate(Math.toRadians(i * 45), 12, 12);
            d.fill(new RoundRectangle2D.Double(10, 1.5, 4, 5, 1.5, 1.5));
            d.dispose();
        }
        g.fill(new Ellipse2D.Double(4.5, 4.5, 15, 15));
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(9, 9, 6, 6));
        g.setColor(c);
    }
}
