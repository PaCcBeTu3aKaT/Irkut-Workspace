package org.irkut.idea.science;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.ui.components.JBList;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextField;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.irkut.idea.sdk.IrkutSdkLibraryService;
import org.irkut.idea.sdk.IrkutSdkRootLocator;
import org.irkut.idea.ui.IrkutBundle;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.List;
import java.util.concurrent.Future;

public final class IrkutScientificWorkspacePanel extends JPanel {
    private final Project project;
    private final JButton formula = new JButton(), scalar = new JButton(), sparse = new JButton(), matrix = new JButton(), symbolic = new JButton(), units = new JButton(), refresh = new JButton(), open = new JButton();
    private final JBTextField query = new JBTextField();
    private final JComboBox<IrkutScientificCatalogModel.Scope> scope = new JComboBox<>(IrkutScientificCatalogModel.Scope.values());
    private final JCheckBox readyOnly = new JCheckBox();
    private final DefaultListModel<IrkutScientificCatalogModel.Entry> model = new DefaultListModel<>();
    private final JBList<IrkutScientificCatalogModel.Entry> methods = new JBList<>(model);
    private final JTextArea details = new JTextArea();
    private final JLabel status = new JLabel();
    private final Timer delay = new Timer(180, e -> filter());
    private List<IrkutScientificCatalogModel.Entry> entries = List.of();
    private IrkutSdkCatalog.Catalog loaded;
    private Future<?> task;
    private int generation;
    private boolean disposed, loading, warning;

    public IrkutScientificWorkspacePanel(Project project) {
        super(new BorderLayout(4, 4));
        this.project = project;
        delay.setRepeats(false);
        var quick = new JPanel(new GridLayout(0, 1, 4, 4));
        for (var button : List.of(formula, scalar, sparse, matrix, symbolic, units)) quick.add(button);
        formula.addActionListener(e -> IrkutScientificFunctionPanel.open(this));
        scalar.addActionListener(e -> IrkutScientificSdkPanel.open(project, this));
        sparse.addActionListener(e -> IrkutScientificSparsePanel.open(this));
        matrix.addActionListener(e -> IrkutScientificMatrixPanel.open(project, this));
        symbolic.addActionListener(e -> IrkutScientificSymbolicPanel.open(project, this));
        units.addActionListener(e -> IrkutScientificUnitsPanel.open(project,this));
        var filters = new JPanel(new GridLayout(0, 1, 4, 4));
        var search = new JPanel(new BorderLayout(4, 0));
        search.add(query, BorderLayout.CENTER);
        search.add(refresh, BorderLayout.EAST);
        filters.add(search); filters.add(scope); filters.add(readyOnly);
        var top = new JPanel(new BorderLayout(4, 6));
        top.add(quick, BorderLayout.NORTH); top.add(filters, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        readyOnly.setSelected(false);
        scope.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value instanceof IrkutScientificCatalogModel.Scope item)
                    setText(msg("science.catalog.scope." + item.name().toLowerCase(java.util.Locale.ROOT)));
                return this;
            }
        });
        methods.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        methods.setFixedCellHeight(Math.max(com.intellij.util.ui.JBUI.scale(25), methods.getFontMetrics(methods.getFont()).getHeight()+com.intellij.util.ui.JBUI.scale(8)));
        methods.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value instanceof IrkutScientificCatalogModel.Entry item) {
                    setText(item.label());
                    setBorder(com.intellij.util.ui.JBUI.Borders.empty(3,6));
                    setToolTipText(item.function().owner() + " · " + support(item));
                }
                return this;
            }
        });
        details.setEditable(false); details.setLineWrap(true); details.setWrapStyleWord(true);
        details.setFont(new JLabel().getFont());
        details.setBorder(com.intellij.util.ui.JBUI.Borders.empty(8));
        var split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JBScrollPane(methods), new JBScrollPane(details));
        split.setResizeWeight(.65);
        split.setDividerLocation(230);
        add(split, BorderLayout.CENTER);
        var bottom = new JPanel(new BorderLayout(4, 4));
        bottom.add(status, BorderLayout.NORTH); bottom.add(open, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);
        methods.addListSelectionListener(e -> showSelection());
        query.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { delay.restart(); }
            @Override public void removeUpdate(DocumentEvent e) { delay.restart(); }
            @Override public void changedUpdate(DocumentEvent e) { delay.restart(); }
        });
        scope.addActionListener(e -> filter());
        readyOnly.addActionListener(e -> filter());
        refresh.addActionListener(e -> {
            project.getService(IrkutSdkLibraryService.class).invalidate();
            reload(IrkutSdkLibraryService.catalog(project));
        });
        open.addActionListener(e -> {
            var item = methods.getSelectedValue();
            if (item != null && item.support() == IrkutScientificCatalogModel.Support.READY &&
                    loaded == IrkutSdkLibraryService.catalog(project))
                IrkutScientificOperationPanel.open(project, this, item.function(), loaded);
        });
        relabel();
    }

    public void activate() {
        var catalog = IrkutSdkLibraryService.catalog(project);
        if (loaded != catalog) reload(catalog);
    }

    public void catalogChanged(IrkutSdkCatalog.Catalog catalog) {
        if (disposed) return;
        if (isShowing()) reload(catalog);
        else { loaded = null; generation++; if (task != null) task.cancel(true); }
    }

    private void reload(IrkutSdkCatalog.Catalog catalog) {
        if (disposed || project.isDisposed()) return;
        if (task != null) task.cancel(true);
        int current = ++generation;
        loading = true;
        loaded = null;
        entries = List.of();
        filter();
        String base = project.getBasePath(), configured = IrkutProjectSettings.getInstance(project).sdkPath();
        task = ApplicationManager.getApplication().executeOnPooledThread(() -> {
            List<IrkutScientificAliases.Alias> aliases = List.of();
            boolean malformed = false;
            try { aliases = IrkutScientificAliases.read(IrkutSdkRootLocator.find(base, configured)); }
            catch (java.io.IOException | RuntimeException ex) { malformed = true; }
            var next = IrkutScientificCatalogModel.build(catalog, aliases);
            boolean metadataWarning = malformed;
            SwingUtilities.invokeLater(() -> {
                if (disposed || project.isDisposed() || generation != current) return;
                loaded = catalog; entries = next; warning = metadataWarning; loading = false;
                filter();
            });
        });
    }

    private void filter() {
        if (disposed) return;
        var previous = methods.getSelectedValue();
        var selectedScope = (IrkutScientificCatalogModel.Scope) scope.getSelectedItem();
        var filtered = IrkutScientificCatalogModel.search(entries, selectedScope, readyOnly.isSelected(), query.getText());
        model.clear();
        model.addAll(filtered);
        if (previous != null && filtered.contains(previous)) methods.setSelectedValue(previous, true);
        status.setText(loading ? msg("workspace.working") : entries.isEmpty() ? msg("science.catalog.empty")
                : filtered.size() + " / " + entries.size() + (warning ? " · " + msg("science.sdk.alias.invalid") : ""));
        showSelection();
    }

    private void showSelection() {
        var item = methods.getSelectedValue();
        open.setEnabled(!loading && loaded != null && item != null && item.support() == IrkutScientificCatalogModel.Support.READY);
        if (item == null) details.setText(msg("science.catalog.select"));
        else details.setText(item.function().owner() + "\n" + String.join(", ", item.names()) + "\n"
                + item.function().descriptor() + "\n" + item.function().artifact().getFileName() + "\n\n" + support(item));
        details.setCaretPosition(0);
    }

    private static String support(IrkutScientificCatalogModel.Entry item) {
        return msg("science.catalog.support." + item.support().name().toLowerCase(java.util.Locale.ROOT));
    }

    public void relabel() {
        formula.setText(msg("science.function.title"));
        scalar.setText(msg("science.sdk.title"));
        sparse.setText(msg("science.sparse.title"));
        matrix.setText(msg("science.matrix.title"));
        symbolic.setText(msg("science.symbolic.title"));
        units.setText(msg("science.units.title"));
        refresh.setText(msg("workspace.refresh"));
        open.setText(msg("science.catalog.open"));
        query.getEmptyText().setText(msg("science.catalog.search"));
        readyOnly.setText(msg("science.catalog.ready.only"));
        scope.repaint();
        details.setFont(new JLabel().getFont());
        methods.setFont(new JLabel().getFont());
        methods.setFixedCellHeight(Math.max(com.intellij.util.ui.JBUI.scale(25), methods.getFontMetrics(methods.getFont()).getHeight()+com.intellij.util.ui.JBUI.scale(8)));
        filter();
    }

    public void dispose() {
        disposed = true; generation++;
        delay.stop();
        if (task != null) task.cancel(true);
    }

    private static String msg(String key) { return IrkutBundle.message(key); }
}
