package org.irkut.idea.science;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorState;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.UserDataHolderBase;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.util.ui.JBUI;
import org.irkut.idea.ui.IrkutBundle;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.CancellationException;
import java.util.Locale;
import java.util.concurrent.Future;

final class IrkutScientificEditor extends UserDataHolderBase implements FileEditor {
    private final Project project;
    private final VirtualFile file;
    private final JPanel panel = new JPanel(new BorderLayout(4, 4));
    private final JTable table = new JTable();
    private final IrkutScientificPlot plot = new IrkutScientificPlot();
    private final JLabel status = new JLabel();
    private final JList<String> stats = new JList<>();
    private final JButton additional = new JButton();
    private final JButton functions = new JButton();
    private final JButton sdkFunctions = new JButton();
    private final JButton export = new JButton();
    private List<Integer> extraColumns = List.of();
    private Future<?> plotTask;
    private int plotGeneration;
    private final JLabel separatorLabel = new JLabel();
    private final JLabel xLabel = new JLabel("X:");
    private final JLabel yLabel = new JLabel("Y:");
    private final JCheckBox header = new JCheckBox();
    private final JCheckBox decimalComma = new JCheckBox();
    private final JCheckBox scatter = new JCheckBox();
    private final JComboBox<String> separator = new JComboBox<>(new String[]{",", ";", "TAB"});
    private final JComboBox<String> x = new JComboBox<>(), y = new JComboBox<>();
    private final JButton refresh = new JButton();
    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private Future<?> task;
    private IrkutScientificData.Data data = new IrkutScientificData.Data(List.of(), 0, false);
    private boolean disposed, updating, loading;
    private int generation;

    IrkutScientificEditor(Project project, VirtualFile file) {
        this.project = project;
        this.file = file;
        panel.setBorder(JBUI.Borders.empty(6));
        header.setSelected(true);
        separator.setSelectedIndex("tsv".equalsIgnoreCase(file.getExtension()) ? 2 : 0);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        var controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 2));
        for (var component : List.of(separatorLabel, separator, header, decimalComma, refresh)) controls.add(component);
        var axes = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 2));
        for (var component : List.of(xLabel, x, yLabel, y, additional, scatter)) axes.add(component);
        var top = new JPanel(new BorderLayout());
        var tools = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 2));
        for (var component : List.of(functions, sdkFunctions, export)) tools.add(component);
        top.add(controls, BorderLayout.NORTH);
        top.add(axes, BorderLayout.CENTER);
        top.add(tools, BorderLayout.SOUTH);
        panel.add(top, BorderLayout.NORTH);
        var split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JBScrollPane(table), plot);
        split.setResizeWeight(0.35);
        split.setDividerLocation(JBUI.scale(180));
        panel.add(split, BorderLayout.CENTER);
        var footer = new JPanel(new BorderLayout());
        stats.setVisibleRowCount(3);
        stats.setCellRenderer(new DefaultListCellRenderer() {
            @Override public java.awt.Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                var cell = super.getListCellRendererComponent(list, value, index, selected, focus);
                if (!selected && index >= 0) cell.setForeground(IrkutScientificPlot.seriesColor(index));
                return cell;
            }
        });
        footer.add(new JBScrollPane(stats), BorderLayout.NORTH);
        footer.add(status, BorderLayout.SOUTH);
        panel.add(footer, BorderLayout.SOUTH);
        refresh.addActionListener(event -> reload());
        separator.addActionListener(event -> reload());
        header.addActionListener(event -> installData());
        decimalComma.addActionListener(event -> updatePlot());
        scatter.addActionListener(event -> updatePlot());
        x.addActionListener(event -> updatePlot());
        y.addActionListener(event -> updatePlot());
        additional.addActionListener(event -> selectAdditional());
        functions.addActionListener(event -> IrkutScientificFunctionPanel.open(panel));
        sdkFunctions.addActionListener(event -> IrkutScientificSdkPanel.open(project, panel));
        export.setEnabled(false);
        export.addActionListener(event -> IrkutScientificExport.choosePlot(panel, plot));
        ApplicationManager.getApplication().getMessageBus().connect(this).subscribe(IrkutBundle.LANGUAGE_CHANGED, () ->
                SwingUtilities.invokeLater(() -> { if (!disposed) { relabel(); installData(); } }));
        relabel();
        status.setText(msg("science.refresh.hint"));
    }

    private void relabel() {
        separatorLabel.setText(msg("science.separator"));
        header.setText(msg("science.header"));
        decimalComma.setText(msg("science.decimal.comma"));
        scatter.setText(msg("science.scatter"));
        refresh.setText(msg("workspace.refresh"));
        additional.setText(msg("science.extra.series"));
        functions.setText(msg("science.function.title"));
        sdkFunctions.setText(msg("science.sdk.title"));
        export.setText(msg("science.export.title"));
    }

    private void reload() {
        if (disposed || project.isDisposed() || !file.isValid()) return;
        int current = ++generation;
        loading = true;
        plotGeneration++;
        if (plotTask != null) plotTask.cancel(true);
        export.setEnabled(false);
        stats.setListData(new String[]{msg("workspace.working")});
        if (task != null) task.cancel(true);
        if (file.getLength() > IrkutScientificData.MAX_CHARS * 4L) {
            fail(msg("science.too.large"));
            return;
        }
        var document = FileDocumentManager.getInstance().getDocument(file);
        if (document == null) { fail(msg("science.no.document")); return; }
        if (document.getTextLength() > IrkutScientificData.MAX_CHARS) { fail(msg("science.too.large")); return; }
        CharSequence snapshot = document.getImmutableCharSequence();
        char delimiter = switch (separator.getSelectedIndex()) { case 1 -> ';'; case 2 -> '\t'; default -> ','; };
        status.setText(msg("workspace.working"));
        task = ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                var parsed = IrkutScientificData.parse(snapshot, delimiter);
                SwingUtilities.invokeLater(() -> {
                    if (disposed || project.isDisposed() || current != generation) return;
                    loading = false;
                    data = parsed;
                    installData();
                });
            } catch (java.util.concurrent.CancellationException ignored) {
            } catch (IllegalArgumentException error) {
                SwingUtilities.invokeLater(() -> {
                    if (!disposed && !project.isDisposed() && current == generation) fail(error.getMessage());
                });
            }
        });
    }

    private void fail(String error) {
        loading = false;
        data = new IrkutScientificData.Data(List.of(), 0, false);
        installData();
        status.setText(msg("workspace.error") + ": " + error);
    }

    private int rowStart() { return header.isSelected() && !data.rows().isEmpty() ? 1 : 0; }

    private String columnName(int column) {
        if (rowStart() == 1) {
            String name = data.value(0, column).strip();
            if (!name.isEmpty()) return name;
        }
        return msg("science.column") + " " + (column + 1);
    }

    private void installData() {
        if (disposed) return;
        updating = true;
        try {
            int oldX = x.getSelectedIndex(), oldY = y.getSelectedIndex();
            table.setModel(new AbstractTableModel() {
                @Override public int getRowCount() { return Math.max(0, data.rows().size() - rowStart()); }
                @Override public int getColumnCount() { return data.columns(); }
                @Override public Object getValueAt(int row, int column) { return data.value(row + rowStart(), column); }
                @Override public String getColumnName(int column) { return columnName(column); }
            });
            x.removeAllItems(); y.removeAllItems();
            x.addItem(msg("science.row.number"));
            for (int i = 0; i < data.columns(); i++) { x.addItem(columnName(i)); y.addItem(columnName(i)); }
            if (data.columns() > 0) {
                x.setSelectedIndex(oldX >= 0 && oldX <= data.columns() ? oldX : 0);
                y.setSelectedIndex(oldY >= 0 && oldY < data.columns() ? oldY : Math.min(1, data.columns() - 1));
            }
        } finally { updating = false; }
        extraColumns = extraColumns.stream().filter(c -> c < data.columns()).toList();
        if (loading) { status.setText(msg("workspace.working")); return; }
        status.setText(msg("science.rows") + ": " + Math.max(0, data.rows().size() - rowStart())
                + " · " + msg("science.columns") + ": " + data.columns()
                + (data.truncated() ? " · " + msg("science.truncated") : ""));
        updatePlot();
    }

    private void selectAdditional() {
        int primary = y.getSelectedIndex();
        if (primary < 0) return;
        var available = new ArrayList<Integer>();
        var labels = new ArrayList<String>();
        for (int i = 0; i < data.columns(); i++) {
            if (i == primary) continue;
            available.add(i);
            labels.add(seriesLabel(i));
        }
        var selection = new JList<>(labels.toArray(String[]::new));
        selection.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        selection.setVisibleRowCount(10);
        selection.setSelectedIndices(java.util.stream.IntStream.range(0, available.size())
                .filter(i -> extraColumns.contains(available.get(i))).toArray());
        var content = new JPanel(new BorderLayout(4, 4));
        content.add(new JLabel(msg("science.extra.hint")), BorderLayout.NORTH);
        content.add(new JBScrollPane(selection), BorderLayout.CENTER);
        if (JOptionPane.showConfirmDialog(panel, content, msg("science.extra.series"),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        var chosen = selection.getSelectedValuesList();
        if (chosen.size() >= IrkutScientificData.MAX_SERIES) {
            JOptionPane.showMessageDialog(panel, msg("science.extra.limit"), msg("science.extra.series"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        extraColumns = java.util.Arrays.stream(selection.getSelectedIndices()).mapToObj(available::get).toList();
        updatePlot();
    }

    private String seriesLabel(int column) {
        return "[" + (column + 1) + "] " + columnName(column);
    }

    private void updatePlot() {
        if (updating || disposed || loading) return;
        int current = ++plotGeneration;
        export.setEnabled(false);
        if (plotTask != null) plotTask.cancel(true);
        int yc = y.getSelectedIndex();
        additional.setEnabled(yc >= 0 && data.columns() > 1);
        if (yc < 0) {
            plot.update(List.of(), "", "", scatter.isSelected());
            stats.setListData(new String[0]);
            return;
        }
        var selected = new ArrayList<Integer>();
        selected.add(yc);
        for (int column : extraColumns) if (column != yc && column < data.columns()) selected.add(column);
        var columns = List.copyOf(selected);
        var labels = columns.stream().map(this::seriesLabel).toList();
        var snapshot = data;
        boolean useHeader = header.isSelected(), comma = decimalComma.isSelected(), dots = scatter.isSelected();
        int xc = x.getSelectedIndex() - 1;
        String xl = String.valueOf(x.getSelectedItem()), yl = columns.size() == 1 ? labels.get(0) : "Y";
        stats.setListData(new String[]{msg("workspace.working")});
        plotTask = ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                var result = IrkutScientificData.series(snapshot, useHeader, xc, columns, comma);
                SwingUtilities.invokeLater(() -> {
                    if (disposed || project.isDisposed() || current != plotGeneration) return;
                    plot.update(result, xl, yl, dots, labels);
                    export.setEnabled(!result.isEmpty());
                    var rows = new String[result.size()];
                    for (int i = 0; i < result.size(); i++) {
                        var values = result.get(i).statistics();
                        rows[i] = labels.get(i) + " · n=" + values.count() + " · " + msg("science.missing") + ": " + values.missing()
                                + " · min=" + format(values.minimum()) + " · max=" + format(values.maximum())
                                + " · " + msg("science.mean") + "=" + format(values.mean()) + " · s=" + format(values.sampleDeviation());
                    }
                    stats.setListData(rows);
                });
            } catch (CancellationException ignored) {
            }
        });
    }

    private static String format(double value) {
        return Double.isNaN(value) ? "—" : String.format(Locale.ROOT, "%.6g", value);
    }
    private static String msg(String key) { return IrkutBundle.message(key); }
    @Override public @NotNull JComponent getComponent() { return panel; }
    @Override public @NotNull JComponent getPreferredFocusedComponent() { return table; }
    @Override public @NotNull String getName() { return msg("science.editor"); }
    @Override public @NotNull VirtualFile getFile() { return file; }
    @Override public void setState(@NotNull FileEditorState state) {}
    @Override public boolean isModified() { return false; }
    @Override public boolean isValid() { return !disposed && file.isValid(); }
    @Override public void selectNotify() { reload(); }
    @Override public void addPropertyChangeListener(@NotNull PropertyChangeListener listener) { changes.addPropertyChangeListener(listener); }
    @Override public void removePropertyChangeListener(@NotNull PropertyChangeListener listener) { changes.removePropertyChangeListener(listener); }
    @Override public void dispose() {
        disposed = true;
        generation++;
        plotGeneration++;
        if (task != null) task.cancel(true);
        if (plotTask != null) plotTask.cancel(true);
    }
}
