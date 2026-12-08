package org.irkut.idea.science;

import com.intellij.ui.JBColor;
import com.intellij.util.ui.JBUI;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import javax.swing.SwingUtilities;
import java.util.List;
import java.util.Locale;

final class IrkutScientificPlot extends JPanel {
    private List<IrkutScientificData.Series> series = List.of();
    private String xLabel = "", yLabel = "";
    private List<String> seriesLabels = List.of();
    private boolean scatter;
    private static final Color[] COLORS = {
        new JBColor(new Color(38, 104, 170), new Color(126, 181, 244)),
        new JBColor(new Color(178, 57, 48), new Color(244, 137, 126)),
        new JBColor(new Color(34, 128, 77), new Color(111, 209, 147)),
        new JBColor(new Color(130, 71, 165), new Color(200, 154, 237)),
        new JBColor(new Color(162, 97, 21), new Color(241, 184, 96)),
        new JBColor(new Color(22, 126, 135), new Color(104, 217, 220)),
        new JBColor(new Color(166, 56, 117), new Color(244, 142, 194)),
        new JBColor(new Color(91, 99, 108), new Color(190, 197, 205))
    };

    static Color seriesColor(int index) { return COLORS[index % COLORS.length]; }

    private IrkutScientificViewport.Axis viewX = IrkutScientificViewport.Axis.full();
    private IrkutScientificViewport.Axis viewY = IrkutScientificViewport.Axis.full();
    private double minX = Double.POSITIVE_INFINITY, maxX, minY, maxY;
    private Point drag;

    IrkutScientificPlot() {
        var mouse = new MouseAdapter() {
            @Override public void mouseWheelMoved(MouseWheelEvent e) {
                Rectangle area = plotArea();
                if (!area.contains(e.getPoint()) || !hasData()) return;
                double factor = Math.pow(1.25, e.getPreciseWheelRotation());
                if (minX != maxX) viewX = viewX.zoom(factor, (e.getX() - area.x) / (double) area.width);
                if (minY != maxY) viewY = viewY.zoom(factor, (area.y + area.height - e.getY()) / (double) area.height);
                e.consume();
                repaint();
            }

            @Override public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e) && plotArea().contains(e.getPoint()) && hasData()) {
                    drag = e.getPoint();
                    setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                }
            }

            @Override public void mouseDragged(MouseEvent e) {
                if (drag == null) return;
                Rectangle area = plotArea();
                if (area.width <= 0 || area.height <= 0) return;
                if (minX != maxX) viewX = viewX.pan((drag.x - e.getX()) / (double) area.width);
                if (minY != maxY) viewY = viewY.pan((e.getY() - drag.y) / (double) area.height);
                drag = e.getPoint();
                repaint();
            }

            @Override public void mouseReleased(MouseEvent e) {
                drag = null;
                setCursor(Cursor.getDefaultCursor());
            }

            @Override public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e) && e.getClickCount() == 2 && plotArea().contains(e.getPoint())) {
                    resetView();
                    repaint();
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
    }

    private Rectangle plotArea() {
        int left = JBUI.scale(92), top = JBUI.scale(22);
        return new Rectangle(left, top, getWidth() - left - JBUI.scale(22), getHeight() - top - JBUI.scale(55));
    }

    private boolean hasData() { return Double.isFinite(minX); }

    private void resetView() {
        viewX = IrkutScientificViewport.Axis.full();
        viewY = IrkutScientificViewport.Axis.full();
    }

    void update(List<IrkutScientificData.Series> series, String xLabel, String yLabel, boolean scatter) {
        update(series, xLabel, yLabel, scatter, series.stream().map(s -> yLabel).toList());
    }

    void update(List<IrkutScientificData.Series> series, String xLabel, String yLabel, boolean scatter, List<String> labels) {
        if (series.size() != labels.size()) throw new IllegalArgumentException("Series label count mismatch");
        this.seriesLabels = List.copyOf(labels);
        boolean changed = !this.series.equals(series) || !this.xLabel.equals(xLabel) || !this.yLabel.equals(yLabel);
        this.series = List.copyOf(series);
        minX = minY = Double.POSITIVE_INFINITY;
        maxX = maxY = Double.NEGATIVE_INFINITY;
        for (var item : series) for (var point : item.points()) {
            if (!valid(point)) continue;
            minX = Math.min(minX, point.x()); maxX = Math.max(maxX, point.x());
            minY = Math.min(minY, point.y()); maxY = Math.max(maxY, point.y());
        }
        if (changed) resetView();
        this.xLabel = xLabel;
        this.yLabel = yLabel;
        this.scatter = scatter;
        repaint();
    }

    IrkutScientificExport.Snapshot snapshot() {
        return new IrkutScientificExport.Snapshot(series, seriesLabels, xLabel);
    }

    java.awt.image.BufferedImage imageSnapshot() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0 || !hasData()) throw new IllegalArgumentException("No graph to export");
        int rowHeight = JBUI.scale(20);
        int legend = rowHeight * seriesLabels.size() + JBUI.scale(8);
        double scale = Math.min(1.0, Math.min(4096.0 / w, 4096.0 / ((long) h + legend)));
        int imageWidth = Math.max(1, (int)Math.ceil(w * scale));
        int imageHeight = Math.max(1, (int)Math.ceil(((long) h + legend) * scale));
        var image = new java.awt.image.BufferedImage(imageWidth, imageHeight, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            g.scale(scale, scale);
            g.setColor(getBackground());
            g.fillRect(0, 0, w, h + legend);
            var graph = (Graphics2D) g.create();
            try {
                graph.clipRect(0, 0, w, h);
                paintComponent(graph);
            } finally { graph.dispose(); }
            g.setFont(getFont());
            for (int i = 0; i < seriesLabels.size(); i++) {
                int y = h + (i + 1) * rowHeight;
                g.setColor(seriesColor(i));
                g.fillRect(JBUI.scale(8), y - JBUI.scale(9), JBUI.scale(12), JBUI.scale(8));
                g.setColor(getForeground());
                g.drawString(seriesLabels.get(i), JBUI.scale(26), y);
            }
        } finally { g.dispose(); }
        return image;
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Rectangle area = plotArea();
            int left = area.x, top = area.y, right = area.x + area.width, bottom = area.y + area.height;
            if (area.width <= 0 || area.height <= 0) return;
            g.setColor(getForeground());
            if (!hasData()) {
                g.drawString(org.irkut.idea.ui.IrkutBundle.message("science.no.points"), left, top + JBUI.scale(16));
                return;
            }
            for (int i = 0; i <= 5; i++) {
                double f = i / 5.0;
                int x = left + (int)Math.round(f * (right - left)), y = bottom - (int)Math.round(f * (bottom - top));
                g.setColor(new JBColor(new Color(224, 225, 228), new Color(66, 68, 72)));
                g.drawLine(x, top, x, bottom); g.drawLine(left, y, right, y);
                g.setColor(getForeground());
                String xt = label(interpolate(minX, maxX, viewX.valueAt(f))), yt = label(interpolate(minY, maxY, viewY.valueAt(f)));
                if (minX != maxX || i == 2) g.drawString(xt, x - g.getFontMetrics().stringWidth(xt) / 2, bottom + JBUI.scale(17));
                if (minY != maxY || i == 2) g.drawString(yt, left - g.getFontMetrics().stringWidth(yt) - JBUI.scale(6), y + JBUI.scale(4));
            }
            g.drawRect(left, top, right - left, bottom - top);
            g.drawString(xLabel, left, getHeight() - JBUI.scale(12));
            g.drawString(yLabel, left, JBUI.scale(15));
            g.clipRect(left, top, right - left + 1, bottom - top + 1);
            g.setStroke(new BasicStroke(JBUI.scale(1.5f)));
            for (int index = 0; index < series.size(); index++) {
                g.setColor(seriesColor(index));
                boolean previous = false;
                int px = 0, py = 0;
                for (var point : series.get(index).points()) {
                    if (!valid(point)) { previous = false; continue; }
                    int x = left + (int)Math.round(viewX.project(fraction(point.x(), minX, maxX)) * (right - left));
                    int y = bottom - (int)Math.round(viewY.project(fraction(point.y(), minY, maxY)) * (bottom - top));
                    if (!scatter && previous) g.drawLine(px, py, x, y);
                    if (scatter || !previous) g.fillOval(x - JBUI.scale(2), y - JBUI.scale(2), JBUI.scale(4), JBUI.scale(4));
                    px = x; py = y; previous = true;
                }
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
