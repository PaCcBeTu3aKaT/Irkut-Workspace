package org.irkut.idea.science;

import com.intellij.ui.JBColor;
import com.intellij.util.ui.JBUI;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import java.util.Locale;

final class IrkutScientificPlot extends JPanel {
    private List<IrkutScientificData.Point> points = List.of();
    private String xLabel = "", yLabel = "";
    private boolean scatter;
    private static final Color SERIES = new JBColor(new Color(38, 104, 170), new Color(126, 181, 244));

    void update(List<IrkutScientificData.Point> points, String xLabel, String yLabel, boolean scatter) {
        this.points = points;
        this.xLabel = xLabel;
        this.yLabel = yLabel;
        this.scatter = scatter;
        repaint();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int left = JBUI.scale(92), top = JBUI.scale(22), right = getWidth() - JBUI.scale(22), bottom = getHeight() - JBUI.scale(55);
            if (right <= left || bottom <= top) return;
            double minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY, minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
            for (var point : points) {
                if (!valid(point)) continue;
                minX = Math.min(minX, point.x()); maxX = Math.max(maxX, point.x());
                minY = Math.min(minY, point.y()); maxY = Math.max(maxY, point.y());
            }
            g.setColor(getForeground());
            if (!Double.isFinite(minX)) {
                g.drawString(org.irkut.idea.ui.IrkutBundle.message("science.no.points"), left, top + JBUI.scale(16));
                return;
            }
            for (int i = 0; i <= 5; i++) {
                double f = i / 5.0;
                int x = left + (int)Math.round(f * (right - left)), y = bottom - (int)Math.round(f * (bottom - top));
                g.setColor(new JBColor(new Color(224, 225, 228), new Color(66, 68, 72)));
                g.drawLine(x, top, x, bottom); g.drawLine(left, y, right, y);
                g.setColor(getForeground());
                String xt = label(interpolate(minX, maxX, f)), yt = label(interpolate(minY, maxY, f));
                if (minX != maxX || i == 2) g.drawString(xt, x - g.getFontMetrics().stringWidth(xt) / 2, bottom + JBUI.scale(17));
                if (minY != maxY || i == 2) g.drawString(yt, left - g.getFontMetrics().stringWidth(yt) - JBUI.scale(6), y + JBUI.scale(4));
            }
            g.drawRect(left, top, right - left, bottom - top);
            g.drawString(xLabel, left, getHeight() - JBUI.scale(12));
            g.drawString(yLabel, left, JBUI.scale(15));
            g.clipRect(left, top, right - left + 1, bottom - top + 1);
            g.setColor(SERIES);
            g.setStroke(new BasicStroke(JBUI.scale(1.5f)));
            boolean previous = false;
            int px = 0, py = 0;
            for (var point : points) {
                if (!valid(point)) { previous = false; continue; }
                int x = left + (int)Math.round(fraction(point.x(), minX, maxX) * (right - left));
                int y = bottom - (int)Math.round(fraction(point.y(), minY, maxY) * (bottom - top));
                if (!scatter && previous) g.drawLine(px, py, x, y);
                if (scatter || !previous) g.fillOval(x - JBUI.scale(2), y - JBUI.scale(2), JBUI.scale(4), JBUI.scale(4));
                px = x; py = y; previous = true;
            }
        } finally { g.dispose(); }
    }

    private static boolean valid(IrkutScientificData.Point point) {
        return Double.isFinite(point.x()) && Double.isFinite(point.y());
    }

    static double fraction(double value, double min, double max) {
        if (min == max) return 0.5;
        double span = max - min;
        if (Double.isFinite(span)) return Math.max(0, Math.min(1, (value - min) / span));
        double scale = Math.max(Math.abs(min), Math.abs(max));
        return Math.max(0, Math.min(1, (value / scale - min / scale) / (max / scale - min / scale)));
    }

    private static double interpolate(double min, double max, double f) {
        return min * (1 - f) + max * f;
    }

    private static String label(double value) { return String.format(Locale.ROOT, "%.4g", value); }
}
