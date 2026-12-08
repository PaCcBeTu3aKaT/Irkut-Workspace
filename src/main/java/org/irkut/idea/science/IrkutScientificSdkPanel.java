package org.irkut.idea.science;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.irkut.idea.sdk.IrkutSdkLibraryService;
import org.irkut.idea.ui.IrkutBundle;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.concurrent.Future;

final class IrkutScientificSdkPanel extends JPanel {
    private final Project project;
    private final JComboBox<IrkutScientificSdk.Function> function = new JComboBox<>();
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
        var functions = IrkutScientificSdk.functions(IrkutSdkLibraryService.catalog(project));
        functions.forEach(function::addItem);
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
        if (functions.isEmpty()) status.setText(msg("science.sdk.empty"));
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
        var selected = (IrkutScientificSdk.Function) function.getSelectedItem();
        second.setEnabled(selected != null && selected.arity() == 2);
        run.setEnabled(selected != null);
        if (task != null) task.cancel(true);
        generation++;
        lastResult = null;
        export.setEnabled(false);
        status.setText(" ");
    }

    private void invoke() {
        var selected = (IrkutScientificSdk.Function) function.getSelectedItem();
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
