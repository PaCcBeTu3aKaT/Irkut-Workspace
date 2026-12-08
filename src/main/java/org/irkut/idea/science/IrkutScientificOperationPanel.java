package org.irkut.idea.science;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.util.ui.JBUI;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.irkut.idea.sdk.IrkutSdkLibraryService;
import org.irkut.idea.ui.IrkutBundle;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

final class IrkutScientificOperationPanel extends JPanel {
    private final Project project;
    private final IrkutScientificTypedSdk.Function function;
    private final IrkutSdkCatalog.Catalog catalog;
    private final java.lang.invoke.MethodType signature;
    private final List<String> parameterNames;
    private final List<JTextArea> fields = new ArrayList<>();
    private final IrkutScientificResultView result;
    private final List<JButton> gridButtons = new ArrayList<>();
    private final JLabel status = new JLabel(" ");
    private final JButton run = new JButton(msg("science.sdk.run"));
    private final JButton cancel = new JButton(msg("science.operation.cancel"));
    private Future<?> task;
    private int generation;
    private boolean closed;

    private IrkutScientificOperationPanel(Project project, IrkutScientificTypedSdk.Function function,
                                          IrkutSdkCatalog.Catalog catalog, List<String> labels, List<String> initial) {
        super(new BorderLayout(6, 6));
        this.project = project; this.function = function; this.catalog = catalog;
        signature = IrkutScientificWire.inputSignature(function.owner(), function.descriptor(), function.instance());
        result = new IrkutScientificResultView(IrkutScientificWire.returnName(function.descriptor()));
        var names = new ArrayList<String>();
        if (function.instance()) names.add(function.owner());
        names.addAll(IrkutScientificWire.parameterNames(function.descriptor()));
        parameterNames = List.copyOf(names);
        var arguments = new JPanel();
        arguments.setLayout(new BoxLayout(arguments, BoxLayout.Y_AXIS));
        for (int i = 0; i < signature.parameterCount(); i++) {
            Class<?> type = signature.parameterType(i);
            var field = new JTextArea(type.isArray() ? 3 : 1, 44);
            if (i < initial.size()) field.setText(initial.get(i));
            fields.add(field);
            var row = new JPanel(new BorderLayout(3, 3));
            String name = parameterNames.get(i);
            String label = i < labels.size() ? labels.get(i) : function.instance() && i == 0 ? msg("science.adapter.receiver") : "arg" + (i + (function.instance() ? 0 : 1));
            var header = new JPanel(new BorderLayout(3, 0));
            header.add(new JLabel(label + " · " + name), BorderLayout.CENTER);
            if (type.isArray() && !name.equals("иркут.математика.Тензор")) {
                var table = new JButton(msg("science.grid.title"));
                gridButtons.add(table);
                table.addActionListener(e -> {
                    String next = IrkutScientificGridDialog.edit(this, name, type, field.getText());
                    if (next != null) field.setText(next);
                });
                header.add(table, BorderLayout.EAST);
            }
            if (name.equals("иркут.математика.Тензор")) {
                var tensor = new JButton(msg("science.tensor.edit"));
                gridButtons.add(tensor);
                tensor.addActionListener(e -> {
                    String next = IrkutScientificTensorDialog.edit(this, field.getText());
                    if (next != null) field.setText(next);
                });
                header.add(tensor, BorderLayout.EAST);
            }
            row.add(header, BorderLayout.NORTH);
            if (name.equals("иркут.математика.Тензор")) field.setToolTipText(msg("science.adapter.tensor"));
            if (name.equals("иркут.математика.Комплексное")) field.setToolTipText(msg("science.adapter.complex"));
            row.add(new JBScrollPane(field), BorderLayout.CENTER);
            arguments.add(row);
            field.getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { stale(); }
                @Override public void removeUpdate(DocumentEvent e) { stale(); }
                @Override public void changedUpdate(DocumentEvent e) { stale(); }
            });
        }
        var input = new JBScrollPane(arguments);
        input.setPreferredSize(JBUI.size(620, Math.min(290, Math.max(70, 65 * fields.size()))));
        var top = new JPanel(new BorderLayout(4, 4));
        var title = new JTextArea(function.owner() + "." + function.name() + " " + function.descriptor());
        title.setEditable(false); title.setLineWrap(true); title.setWrapStyleWord(true);
        title.setFont(new JLabel().getFont());
        top.add(title, BorderLayout.NORTH);
        var hint = new JTextArea(msg("science.operation.hint") + "\n" + msg("science.adapter.tensor") + "\n" + msg("science.adapter.complex"));
        hint.setEditable(false); hint.setLineWrap(true); hint.setWrapStyleWord(true); hint.setRows(5);
        hint.setFont(new JLabel().getFont());
        top.add(hint, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        var split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, input, result);
        split.setResizeWeight(.5);
        add(split, BorderLayout.CENTER);
        var buttons = new JPanel(new FlowLayout(FlowLayout.LEADING));
        buttons.add(run); buttons.add(cancel);
        var footer = new JPanel(new BorderLayout());
        footer.add(buttons, BorderLayout.NORTH); footer.add(status, BorderLayout.SOUTH);
        add(footer, BorderLayout.SOUTH);
        run.addActionListener(e -> invoke());
        cancel.addActionListener(e -> cancel());
        cancel.setEnabled(false);
    }

    static void open(Project project, Component parent, IrkutScientificTypedSdk.Function function,
                     IrkutSdkCatalog.Catalog catalog) {
        open(project, parent, function, catalog, List.of(), List.of());
    }

    static void open(Project project, Component parent, IrkutScientificTypedSdk.Function function,
                     IrkutSdkCatalog.Catalog catalog, List<String> labels, List<String> initial) {
        var panel = new IrkutScientificOperationPanel(project, function, catalog, labels, initial);
        try {
            JOptionPane.showMessageDialog(parent, panel, msg("science.catalog.open"), JOptionPane.PLAIN_MESSAGE);
        } finally {
            panel.closed = true;
            panel.generation++;
            if (panel.task != null) panel.task.cancel(true);
        }
    }

    private void stale() {
        result.reset("");
        status.setText(" ");
    }

    private void busy(boolean busy) {
        run.setEnabled(!busy); cancel.setEnabled(busy);
        fields.forEach(f -> f.setEditable(!busy));
        gridButtons.forEach(b -> b.setEnabled(!busy));
    }

    private void cancel() {
        generation++;
        if (task != null) task.cancel(true);
        task = null;
        result.reset("");
        status.setText(msg("science.operation.cancelled"));
        busy(false);
    }

    private void invoke() {
        if (closed || project.isDisposed()) return;
        if (catalog != IrkutSdkLibraryService.catalog(project)) {
            status.setText(msg("science.operation.sdk.changed")); return;
        }
        Object[] args = new Object[fields.size()];
        for (int i = 0; i < args.length; i++) {
            try { args[i] = IrkutScientificValues.parse(parameterNames.get(i), signature.parameterType(i), fields.get(i).getText()); }
            catch (IllegalArgumentException ex) {
                status.setText(msg("science.sdk.invalid") + " · arg" + (i + 1) + ": " + ex.getMessage());
                fields.get(i).requestFocusInWindow();
                return;
            }
        }
        if (JOptionPane.showConfirmDialog(this, msg("science.sdk.trust") + "\n" + function.artifact(),
                msg("science.sdk.title"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        int current = ++generation;
        String java = IrkutProjectSettings.getInstance(project).javaExecutable();
        busy(true); result.reset(""); status.setText(msg("workspace.working"));
        task = ApplicationManager.getApplication().executeOnPooledThread(() -> {
            String value = "", error = null;
            Object raw = null;
            long start = System.nanoTime();
            try {
                raw = IrkutScientificTypedSdk.invoke(function, catalog, java, args);
                value = IrkutScientificValues.format(raw);
            } catch (InterruptedException ex) { Thread.currentThread().interrupt(); return; }
            catch (java.io.IOException | RuntimeException ex) { error = ex.getMessage() == null ? ex.toString() : ex.getMessage(); }
            String text = value, failure = error;
            Object computed = raw;
            long elapsed = (System.nanoTime() - start) / 1_000_000;
            SwingUtilities.invokeLater(() -> {
                if (closed || project.isDisposed() || generation != current) return;
                task = null; busy(false);
                if (catalog != IrkutSdkLibraryService.catalog(project)) {
                    status.setText(msg("science.operation.sdk.changed")); return;
                }
                if (failure != null) {
                    result.reset(failure); status.setText(msg("workspace.error"));
                } else {
                    result.showValue(computed, text);
                    status.setText(msg("science.operation.result") + " · " + elapsed + " ms");
                }
            });
        });
    }

    private static String msg(String key) { return IrkutBundle.message(key); }
}
