package emulator.tvc;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import javax.swing.Icon;

/** Tape deck button icons, drawn with Java2D so no image files are needed. */
public final class TapeIcon implements Icon {
    public enum Kind { REC, STOP_REC, PLAY, STOP, REWIND, FORWARD, LOAD, EJECT }

    private static final int SIZE = 16;
    private static final Color RECORD_RED = new Color(0xC0, 0x20, 0x20);

    private final Kind kind;

    public TapeIcon(Kind kind) {
        this.kind = kind;
    }

    @Override
    public int getIconWidth() {
        return SIZE;
    }

    @Override
    public int getIconHeight() {
        return SIZE;
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.translate(x, y);
            boolean enabled = c == null || c.isEnabled();
            Color base = enabled ? c.getForeground() : Color.GRAY;
            g2.setColor(kind == Kind.REC || kind == Kind.STOP_REC ? (enabled ? RECORD_RED : Color.GRAY) : base);
            switch (kind) {
                case REC:
                    g2.fill(new Ellipse2D.Double(2, 2, 12, 12));
                    break;
                case STOP_REC:
                    g2.fillRect(2, 2, 12, 12);
                    break;
                case PLAY:
                    g2.fillPolygon(new Polygon(new int[] {4, 13, 4}, new int[] {2, 8, 14}, 3));
                    break;
                case STOP:
                    g2.fillRect(3, 3, 10, 10);
                    break;
                case REWIND:
                    fillLeftTriangles(g2);
                    break;
                case FORWARD:
                    fillRightTriangles(g2);
                    break;
                case LOAD:
                    g2.fillPolygon(new Polygon(new int[] {4, 12, 8}, new int[] {5, 5, 11}, 3));
                    g2.fillRect(2, 12, 12, 2);
                    break;
                case EJECT:
                    g2.fillPolygon(new Polygon(new int[] {8, 13, 3}, new int[] {3, 9, 9}, 3));
                    g2.fillRect(2, 11, 12, 2);
                    break;
                default:
                    break;
            }
        } finally {
            g2.dispose();
        }
    }

    private static void fillLeftTriangles(Graphics2D g2) {
        g2.fillPolygon(new Polygon(new int[] {8, 1, 8}, new int[] {2, 8, 14}, 3));
        g2.fillPolygon(new Polygon(new int[] {15, 8, 15}, new int[] {2, 8, 14}, 3));
    }

    private static void fillRightTriangles(Graphics2D g2) {
        g2.fillPolygon(new Polygon(new int[] {1, 8, 1}, new int[] {2, 8, 14}, 3));
        g2.fillPolygon(new Polygon(new int[] {8, 15, 8}, new int[] {2, 8, 14}, 3));
    }
}
