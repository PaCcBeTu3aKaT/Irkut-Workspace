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
    private Future<?> task;
    private int generation;
    private boolean closed;

    private IrkutScientificFunctionPanel() {
        super(new BorderLayout(4, 4));
        var controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 2));
        var build = new JButton(msg("science.function.build"));
        for (var component : List.of(new JLabel("y ="), formula, new JLabel("X min:"), from,
                new JLabel("X max:"), to, new JLabel(msg("science.function.samples")), count, build, export)) controls.add(component);
        add(controls, BorderLayout.NORTH);
        plot.setPreferredSize(JBUI.size(760, 420));
        add(plot, BorderLayout.CENTER);
        var footer = new JPanel(new BorderLayout());
        footer.add(new JLabel(msg("science.function.hint")), BorderLayout.NORTH);
        footer.add(status, BorderLayout.SOUTH);
        add(footer, BorderLayout.SOUTH);
        export.setEnabled(false);
        export.addActionListener(e -> IrkutScientificExport.choosePlot(this, plot));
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

    private void build() {
        int current = ++generation;
        export.setEnabled(false);
        if (task != null) task.cancel(true);
        String expression = formula.getText().strip();
        double min = IrkutScientificData.number(from.getText(), true);
        double max = IrkutScientificData.number(to.getText(), true);
        try { count.commitEdit(); }
        catch (java.text.ParseException e) { status.setText(msg("science.function.invalid")); return; }
        int n = (Integer) count.getValue();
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
