package org.irkut.idea.science;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.irkut.idea.sdk.IrkutSdkLibraryService;
import org.irkut.idea.sdk.IrkutSdkRootLocator;
import java.util.List;
import org.irkut.idea.ui.IrkutBundle;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.concurrent.Future;

final class IrkutScientificSdkPanel extends JPanel {
    private final Project project;
    private final JComboBox<IrkutScientificAliases.Entry> function = new JComboBox<>();
    private final JTextField first = new JTextField("1"), second = new JTextField("2");
    private final JLabel status = new JLabel(" ");
    private final JButton run = new JButton(msg("science.sdk.run"));
    private final JButton export = new JButton(msg("science.export.title"));
    private IrkutScientificExport.Scalar lastResult;
    private Future<?> task;
    private boolean closed;
    private int generation;

    private IrkutScientificSdkPanel(Project project) {
        super(new BorderLayout(6, 6));
        this.project = project;
        function.setPrototypeDisplayValue(new IrkutScientificAliases.Entry(
                new IrkutScientificTypedSdk.Function("иркут.математика.Математика", "корень", "(D)D", java.nio.file.Path.of("sdk.jar")),
                List.of("корень", "sqrt")));
        var fields = new JPanel(new GridLayout(0, 2, 4, 4));
        fields.add(new JLabel("SDK:")); fields.add(function);
        fields.add(new JLabel("x:")); fields.add(first);
        fields.add(new JLabel("y:")); fields.add(second);
        fields.add(run); fields.add(status);
        fields.add(export);
        export.setEnabled(false);
        export.addActionListener(e -> { if (lastResult != null) IrkutScientificExport.chooseScalar(this, lastResult); });
        add(fields, BorderLayout.CENTER);
        function.addActionListener(e -> selectionChanged());
        run.addActionListener(e -> invoke());
        selectionChanged();
        loadFunctions();
    }

    private void loadFunctions() {
        var catalog = IrkutSdkLibraryService.catalog(project);
        String configured = IrkutProjectSettings.getInstance(project).sdkPath();
        String base = project.getBasePath();
        function.setEnabled(false);
        status.setText(msg("workspace.working"));
        task = ApplicationManager.getApplication().executeOnPooledThread(() -> {
            List<IrkutScientificAliases.Alias> aliases = List.of();
            boolean malformed = false;
            try {
                aliases = IrkutScientificAliases.read(IrkutSdkRootLocator.find(base, configured));
            } catch (java.io.IOException | RuntimeException ex) { malformed = true; }
            var entries = IrkutScientificAliases.group(IrkutScientificTypedSdk.functions(catalog), aliases)
                    .stream().filter(e -> !e.function().instance() && (e.function().descriptor().equals("(D)D")
                            || e.function().descriptor().equals("(DD)D"))).toList();
            boolean warning = malformed;
            SwingUtilities.invokeLater(() -> {
                if (closed || project.isDisposed()) return;
                task = null;
                function.setEnabled(true);
                for (var entry : entries) function.addItem(entry);
                selectionChanged();
                if (entries.isEmpty()) status.setText(msg("science.sdk.empty"));
                else if (warning) status.setText(msg("science.sdk.alias.invalid"));
            });
        });
    }

    private IrkutScientificSdk.Function selectedFunction() {
        var entry = (IrkutScientificAliases.Entry) function.getSelectedItem();
        if (entry == null) return null;
        var method = entry.function();
        return new IrkutScientificSdk.Function(method.owner(), method.name(),
                IrkutScientificWire.signature(method.descriptor()).parameterCount(), method.artifact());
    }

    static void open(Project project, Component parent) {
        var panel = new IrkutScientificSdkPanel(project);
        try {
            JOptionPane.showMessageDialog(parent, panel, msg("science.sdk.title"), JOptionPane.PLAIN_MESSAGE);
        } finally {
            panel.closed = true;
            panel.generation++;
            if (panel.task != null) panel.task.cancel(true);
        }
    }

    private void selectionChanged() {
        var selected = selectedFunction();
        second.setEnabled(selected != null && selected.arity() == 2);
        run.setEnabled(selected != null);
        if (task != null) task.cancel(true);
        generation++;
        lastResult = null;
        export.setEnabled(false);
        status.setText(" ");
    }

    private void invoke() {
        var selected = selectedFunction();
        if (selected == null || project.isDisposed()) return;
        double x = IrkutScientificData.number(first.getText(), true);
        double y = IrkutScientificData.number(second.getText(), true);
        if (!Double.isFinite(x) || (selected.arity() == 2 && !Double.isFinite(y))) {
            status.setText(msg("science.sdk.invalid"));
            return;
        }
        if (JOptionPane.showConfirmDialog(this, msg("science.sdk.trust") + "\n" + selected.artifact(),
                msg("science.sdk.title"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        int current = ++generation;
        lastResult = null;
        export.setEnabled(false);
        if (task != null) task.cancel(true);
        var catalog = IrkutSdkLibraryService.catalog(project);
        String java = IrkutProjectSettings.getInstance(project).javaExecutable();
        double[] args = selected.arity() == 1 ? new double[]{x} : new double[]{x, y};
        status.setText(msg("workspace.working"));
        run.setEnabled(false);
        task = ApplicationManager.getApplication().executeOnPooledThread(() -> {
            String result;
            IrkutScientificExport.Scalar scalar = null;
            try {
                double value = IrkutScientificSdk.invoke(selected, catalog, java, args);
                result = Double.toString(value);
                scalar = new IrkutScientificExport.Scalar(selected.toString(), x, selected.arity() == 2 ? y : null, value);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                return;
            } catch (java.io.IOException | IllegalArgumentException ex) {
                result = msg("workspace.error") + ": " + ex.getMessage();
            }
            String text = result;
            var completed = scalar;
            SwingUtilities.invokeLater(() -> {
                if (closed || project.isDisposed() || generation != current) return;
                status.setText(text);
                lastResult = completed;
                export.setEnabled(completed != null);
                run.setEnabled(true);
            });
        });
    }

    private static String msg(String key) { return IrkutBundle.message(key); }
}
