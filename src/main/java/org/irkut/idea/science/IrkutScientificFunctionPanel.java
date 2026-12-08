package org.irkut.idea.science;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.util.ui.JBUI;
import org.irkut.idea.ui.IrkutBundle;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Future;

final class IrkutScientificFunctionPanel extends JPanel {
    private final JTextField formula = new JTextField("sin(x)", 18);
    private final JTextField from = new JTextField("-10", 6), to = new JTextField("10", 6);
    private final JSpinner count = new JSpinner(new SpinnerNumberModel(1001, 2, IrkutScientificFunction.MAX_SAMPLES, 1));
    private final IrkutScientificPlot plot = new IrkutScientificPlot();
    private final JLabel status = new JLabel(" ");
    private final JButton export = new JButton(msg("science.export.title"));
    private final JButton code = new JButton(msg("science.function.code"));
    private Future<?> task;
    private int generation;
    private boolean closed;

    private IrkutScientificFunctionPanel() {
        super(new BorderLayout(4, 4));
        var controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 2));
        var build = new JButton(msg("science.function.build"));
        for (var component : List.of(new JLabel("y ="), formula, new JLabel("X min:"), from,
                new JLabel("X max:"), to, new JLabel(msg("science.function.samples")), count, build, export, code)) controls.add(component);
        add(controls, BorderLayout.NORTH);
        plot.setPreferredSize(JBUI.size(760, 420));
        add(plot, BorderLayout.CENTER);
        var footer = new JPanel(new BorderLayout());
        footer.add(new JLabel(msg("science.function.hint")), BorderLayout.NORTH);
        footer.add(status, BorderLayout.SOUTH);
        add(footer, BorderLayout.SOUTH);
        export.setEnabled(false);
        export.addActionListener(e -> IrkutScientificExport.choosePlot(this, plot));
        code.addActionListener(e -> exportCode());
        var listener = new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { invalidatePlot(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { invalidatePlot(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { invalidatePlot(); }
        };
        formula.getDocument().addDocumentListener(listener);
        from.getDocument().addDocumentListener(listener);
        to.getDocument().addDocumentListener(listener);
        if (count.getEditor() instanceof JSpinner.DefaultEditor editor)
            editor.getTextField().getDocument().addDocumentListener(listener);
        count.addChangeListener(e -> invalidatePlot());
        build.addActionListener(e -> build());
        formula.addActionListener(e -> build());
        from.addActionListener(e -> build());
        to.addActionListener(e -> build());
    }

    static void open(Component parent) {
        var panel = new IrkutScientificFunctionPanel();
        try {
            panel.build();
            JOptionPane.showMessageDialog(parent, panel, msg("science.function.title"), JOptionPane.PLAIN_MESSAGE);
        } finally {
            panel.closed = true;
            panel.generation++;
            if (panel.task != null) panel.task.cancel(true);
        }
    }

    private void invalidatePlot() {
        generation++;
        if (task != null) task.cancel(true);
        export.setEnabled(false);
        plot.update(List.of(), "X", "Y", false);
        status.setText(msg("science.function.rebuild"));
    }

    private void exportCode() {
        try {
            String expression = formula.getText().strip();
            String function = IrkutScientificFunction.irkutFunction(expression);
            var variants = new JTabbedPane();
            variants.addTab(msg("science.function.code.function"), codePreview(function));
            try {
                count.commitEdit();
                double min = IrkutScientificData.number(from.getText(), true);
                double max = IrkutScientificData.number(to.getText(), true);
                String program = IrkutScientificFunction.irkutProgram(expression, min, max, (Integer)count.getValue());
                variants.addTab(msg("science.function.code.csv"), codePreview(program));
            } catch (java.text.ParseException | IllegalArgumentException ex) {
                variants.addTab(msg("science.function.code.csv"), new JLabel(msg("science.function.invalid")));
            }
            variants.setPreferredSize(JBUI.size(660,320));
            JOptionPane.showMessageDialog(this, variants, msg("science.function.code"), JOptionPane.PLAIN_MESSAGE);
        } catch (IllegalArgumentException ex) {
            status.setText(msg("science.function.invalid") + " (" + ex.getMessage() + ")");
        }
    }

    private JPanel codePreview(String value) {
        var panel = new JPanel(new BorderLayout(4,4));
        var text = new JTextArea(value);
        text.setEditable(false);
        text.setCaretPosition(0);
        panel.add(new JScrollPane(text), BorderLayout.CENTER);
        var copy = new JButton(msg("science.function.code.copy"));
        copy.addActionListener(e -> com.intellij.openapi.ide.CopyPasteManager.getInstance()
                .setContents(new java.awt.datatransfer.StringSelection(value)));
        panel.add(copy, BorderLayout.SOUTH);
        return panel;
    }

    private void build() {
        invalidatePlot();
        String expression = formula.getText().strip();
        double min = IrkutScientificData.number(from.getText(), true);
        double max = IrkutScientificData.number(to.getText(), true);
        try { count.commitEdit(); }
        catch (java.text.ParseException e) { status.setText(msg("science.function.invalid")); return; }
        int n = (Integer) count.getValue();
        int current = ++generation;
        if (!Double.isFinite(min) || !Double.isFinite(max) || min >= max) {
            status.setText(msg("science.function.invalid"));
            return;
        }
        status.setText(msg("workspace.working"));
        task = ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                var result = IrkutScientificFunction.sample(IrkutScientificFunction.compile(expression), min, max, n);
                SwingUtilities.invokeLater(() -> {
                    if (closed || current != generation) return;
                    var stats = new IrkutScientificData.Statistics(result.valid(), result.missing(),
                            Double.NaN, Double.NaN, Double.NaN, Double.NaN);
                    plot.update(List.of(new IrkutScientificData.Series(0, result.points(), stats)), "X", "Y", false, List.of("y = " + expression));
                    export.setEnabled(true);
                    status.setText(msg("science.function.samples") + ": " + result.valid() + " / " + n
                            + " · " + msg("science.missing") + ": " + result.missing());
                });
            } catch (CancellationException ignored) {
            } catch (IllegalArgumentException error) {
                SwingUtilities.invokeLater(() -> {
                    if (!closed && current == generation) status.setText(msg("science.function.invalid") + " (" + error.getMessage() + ")");
                });
            }
        });
    }

    private static String msg(String key) { return IrkutBundle.message(key); }
}
