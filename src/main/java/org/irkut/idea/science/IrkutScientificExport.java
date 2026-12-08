package org.irkut.idea.science;

import com.intellij.openapi.application.ApplicationManager;
import org.irkut.idea.ui.IrkutBundle;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Component;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;

final class IrkutScientificExport {
    record Snapshot(List<IrkutScientificData.Series> series, List<String> labels, String xLabel) {
        Snapshot {
            series = List.copyOf(series);
            labels = List.copyOf(labels);
            if (series.size() != labels.size()) throw new IllegalArgumentException("Series label count mismatch");
        }
    }

    record Scalar(String function, double first, Double second, double result) {}
    @FunctionalInterface interface FileOutput { void write(Path path) throws IOException; }

    private IrkutScientificExport() {}

    static void choosePlot(Component parent, IrkutScientificPlot plot) {
        var snapshot = plot.snapshot();
        if (snapshot.series().isEmpty()) return;
        String[] options = {"PNG", "CSV"};
        int selected = JOptionPane.showOptionDialog(parent, msg("science.export.format"), msg("science.export.title"),
                JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
        if (selected == 0) {
            var target = choose(parent, "graph", "png");
            if (target == null) return;
            try {
                var image = plot.imageSnapshot();
                submit(parent, target, path -> {
                    if (!ImageIO.write(image, "png", path.toFile())) throw new IOException("PNG writer unavailable");
                });
            } catch (IllegalArgumentException ex) { error(parent, ex); }
        } else if (selected == 1) {
            var target = choose(parent, "graph", "csv");
            if (target != null) submit(parent, target, path -> {
                try (var writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) { writePoints(writer, snapshot); }
            });
        }
    }

    static void chooseScalar(Component parent, Scalar scalar) {
        var target = choose(parent, "result", "csv");
        if (target != null) submit(parent, target, path -> {
            try (var writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) { writeScalar(writer, scalar); }
        });
    }

    private record Target(Path path, boolean replace) {}

    private static Target choose(Component parent, String name, String extension) {
        var chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter(extension.toUpperCase(Locale.ROOT), extension));
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setSelectedFile(new java.io.File(name + "." + extension));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) return null;
        Path path = chooser.getSelectedFile().toPath().toAbsolutePath().normalize();
        if (!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith("." + extension))
            path = path.resolveSibling(path.getFileName() + "." + extension);
        boolean exists = Files.exists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS);
        if (exists && JOptionPane.showConfirmDialog(parent, msg("science.export.replace") + "\n" + path,
                msg("science.export.title"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return null;
        return new Target(path, exists);
    }

    private static void submit(Component parent, Target target, FileOutput output) {
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                writeFile(target.path(), target.replace(), output);
                SwingUtilities.invokeLater(() -> {
                    if (parent.isShowing()) JOptionPane.showMessageDialog(parent, msg("science.export.done") + "\n" + target.path(),
                            msg("science.export.title"), JOptionPane.INFORMATION_MESSAGE);
                });
            } catch (IOException | RuntimeException ex) {
                SwingUtilities.invokeLater(() -> { if (parent.isShowing()) error(parent, ex); });
            }
        });
    }

    static void writeFile(Path path, boolean replace, FileOutput output) throws IOException {
        Path temp = Files.createTempFile(path.toAbsolutePath().getParent(), ".irkut-export-", ".tmp");
        try {
            output.write(temp);
            if (replace) Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            else Files.move(temp, path);
        } finally { Files.deleteIfExists(temp); }
    }

    static void writePoints(Writer out, Snapshot snapshot) throws IOException {
        out.write("series,x_axis,x,y,gap\r\n");
        for (int i = 0; i < snapshot.series().size(); i++) {
            String prefix = csv(snapshot.labels().get(i)) + "," + csv(snapshot.xLabel()) + ",";
            for (var point : snapshot.series().get(i).points()) {
                boolean valid = Double.isFinite(point.x()) && Double.isFinite(point.y());
                out.write(prefix);
                if (valid) out.write(Double.toString(point.x()) + "," + Double.toString(point.y()) + ",false\r\n");
                else out.write(",,true\r\n");
            }
        }
    }

    static void writeScalar(Writer out, Scalar scalar) throws IOException {
        out.write("function,x,y,result\r\n");
        out.write(csv(scalar.function()) + "," + Double.toString(scalar.first()) + ","
                + (scalar.second() == null ? "" : Double.toString(scalar.second())) + ","
                + Double.toString(scalar.result()) + "\r\n");
    }

    static String csv(String value) {
        String stripped = value.stripLeading();
        if ((!stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0)) >= 0)
                || value.startsWith("\t") || value.startsWith("\r") || value.startsWith("\n")) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static void error(Component parent, Exception ex) {
        JOptionPane.showMessageDialog(parent, msg("workspace.error") + ": " + ex.getMessage(), msg("science.export.title"),
                JOptionPane.ERROR_MESSAGE);
    }

    private static String msg(String key) { return IrkutBundle.message(key); }
}
