package org.irkut.idea.workspace;

import com.intellij.ide.BrowserUtil;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.options.ShowSettingsUtil;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.LibraryOrderEntry;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.OrderRootType;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.ui.components.JBList;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.JBUI;
import org.irkut.idea.lang.IrkutFileType;
import org.irkut.idea.library.IrkutLibraryContext;
import org.irkut.idea.sdk.IrkutSdkCatalog;
import org.irkut.idea.sdk.IrkutSdkLibraryService;
import org.irkut.idea.ui.IrkutBundle;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeWillExpandListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

final class IrkutWorkspacePanel extends JPanel implements Disposable {
    private final Project project;
    private final JTabbedPane tabs = new JTabbedPane();
    private final JBTextField search = new JBTextField();
    private final JTree libraryTree = new JTree(new DefaultMutableTreeNode());
    private final JTextArea details = new JTextArea();
    private final JLabel libraryStatus = new JLabel();
    private final JLabel selectionStatus = new JLabel();
    private final JButton refreshLibraries = new JButton();
    private final JButton importType = new JButton();
    private final JButton refreshResources = new JButton();
    private final JButton openResource = new JButton();
    private final JButton refreshDependencies = new JButton();
    private final JButton openDependency = new JButton();
    private final JButton settings = new JButton();
    private final JButton compilerHelp = new JButton();
    private final JButton workspaceHelp = new JButton();
    private final JTextArea helpText = new JTextArea();
    private final JTree resources = new JTree(new DefaultMutableTreeNode());
    private final DefaultListModel<Dependency> dependencyModel = new DefaultListModel<>();
    private final JBList<Dependency> dependencies = new JBList<>(dependencyModel);
    private final JLabel resourceStatus = new JLabel();
    private final JLabel dependencyStatus = new JLabel();
    private IrkutSdkCatalog.Catalog catalog;
    private boolean disposed;

    IrkutWorkspacePanel(Project project) {
        super(new BorderLayout());
        this.project = project;
        catalog = IrkutSdkLibraryService.catalog(project);
        setBorder(JBUI.Borders.empty(4));
        tabs.addTab("", libraryPage());
        tabs.addTab("", resourcePage());
        tabs.addTab("", dependencyPage());
        tabs.addTab("", helpPage());
        add(tabs, BorderLayout.CENTER);
        tabs.addChangeListener(event -> {
            if (tabs.getSelectedIndex() == 1) refreshResourceTree();
            if (tabs.getSelectedIndex() == 2) refreshDependencyList();
        });
        project.getMessageBus().connect(this).subscribe(IrkutSdkLibraryService.CATALOG_CHANGED, next -> {
            if (disposed) return;
            catalog = next;
            refreshLibraryTree();
            if (tabs.getSelectedIndex() == 2) refreshDependencyList();
        });
        ApplicationManager.getApplication().getMessageBus().connect(this).subscribe(IrkutBundle.LANGUAGE_CHANGED, () -> {
            if (SwingUtilities.isEventDispatchThread()) relabel();
            else SwingUtilities.invokeLater(() -> { if (!disposed) relabel(); });
        });
        relabel();
    }

    private JPanel libraryPage() {
        var page = new JPanel(new BorderLayout(0, 4));
        var top = new JPanel(new BorderLayout(4, 0));
        top.add(search, BorderLayout.CENTER);
        top.add(refreshLibraries, BorderLayout.EAST);
        page.add(top, BorderLayout.NORTH);
        configureTree(libraryTree);
        details.setEditable(false);
        details.setLineWrap(false);
        details.setBorder(JBUI.Borders.empty(4));
        var split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JBScrollPane(libraryTree), new JBScrollPane(details));
        split.setResizeWeight(0.65);
        split.setDividerLocation(230);
        page.add(split, BorderLayout.CENTER);
        var bottom = new JPanel(new BorderLayout(0, 4));
        bottom.add(libraryStatus, BorderLayout.NORTH);
        bottom.add(selectionStatus, BorderLayout.CENTER);
        bottom.add(importType, BorderLayout.SOUTH);
        page.add(bottom, BorderLayout.SOUTH);
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refreshLibraryTree(); }
            @Override public void removeUpdate(DocumentEvent e) { refreshLibraryTree(); }
            @Override public void changedUpdate(DocumentEvent e) { refreshLibraryTree(); }
        });
        libraryTree.addTreeSelectionListener(event -> showSelectedType());
        refreshLibraries.addActionListener(event -> {
            libraryStatus.setText(msg("workspace.refreshing"));
            project.getService(IrkutSdkLibraryService.class).invalidate();
            refreshLibraryTree();
        });
        importType.addActionListener(event -> importSelectedType());
        return page;
    }

    private JPanel resourcePage() {
        var page = new JPanel(new BorderLayout(0, 4));
        configureTree(resources);
        resources.addTreeWillExpandListener(new TreeWillExpandListener() {
            @Override public void treeWillExpand(TreeExpansionEvent event) {
                Object last = event.getPath().getLastPathComponent();
                if (last instanceof ResourceNode node) loadChildren(node);
            }
            @Override public void treeWillCollapse(TreeExpansionEvent event) {}
        });
        resources.addTreeSelectionListener(event -> openResource.setEnabled(selectedResource() != null && !selectedResource().isDirectory()));
        resources.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && resources.getPathForLocation(event.getX(), event.getY()) != null) open(selectedResource());
            }
        });
        refreshResources.addActionListener(event -> refreshResourceTree());
        openResource.addActionListener(event -> open(selectedResource()));
        page.add(new JBScrollPane(resources), BorderLayout.CENTER);
        page.add(buttons(resourceStatus, refreshResources, openResource), BorderLayout.SOUTH);
        return page;
    }

    private JPanel dependencyPage() {
        var page = new JPanel(new BorderLayout(0, 4));
        dependencies.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        dependencies.addListSelectionListener(event -> openDependency.setEnabled(dependencies.getSelectedValue() != null
                && dependencies.getSelectedValue().file() != null));
        dependencies.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) openSelectedDependency();
            }
        });
        refreshDependencies.addActionListener(event -> refreshDependencyList());
        openDependency.addActionListener(event -> openSelectedDependency());
        page.add(new JBScrollPane(dependencies), BorderLayout.CENTER);
        page.add(buttons(dependencyStatus, refreshDependencies, openDependency), BorderLayout.SOUTH);
        return page;
    }

    private JPanel helpPage() {
        var page = new JPanel(new BorderLayout(0, 4));
        helpText.setEditable(false);
        helpText.setLineWrap(true);
        helpText.setWrapStyleWord(true);
        helpText.setBorder(JBUI.Borders.empty(8));
        page.add(new JBScrollPane(helpText), BorderLayout.CENTER);
        var links = new JPanel();
        links.setLayout(new BoxLayout(links, BoxLayout.Y_AXIS));
        settings.addActionListener(event -> ShowSettingsUtil.getInstance().showSettingsDialog(project, "Irkut Workspace"));
        compilerHelp.addActionListener(event -> BrowserUtil.browse("https://github.com/PaCcBeTu3aKaT/Irkut"));
        workspaceHelp.addActionListener(event -> BrowserUtil.browse("https://github.com/PaCcBeTu3aKaT/Irkut-Workspace"));
        for (var button : List.of(settings, compilerHelp, workspaceHelp)) {
            button.setAlignmentX(LEFT_ALIGNMENT);
            links.add(button);
        }
        page.add(links, BorderLayout.SOUTH);
        return page;
    }

    private static JPanel buttons(JLabel label, JButton first, JButton second) {
        var panel = new JPanel(new BorderLayout());
        panel.add(label, BorderLayout.NORTH);
        var row = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
        row.add(first);
        row.add(second);
        panel.add(row, BorderLayout.SOUTH);
        return panel;
    }

    private static void configureTree(JTree tree) {
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
    }

    private void relabel() {
        if (disposed) return;
        tabs.setTitleAt(0, msg("workspace.libraries"));
        tabs.setTitleAt(1, msg("workspace.resources"));
        tabs.setTitleAt(2, msg("workspace.dependencies"));
        tabs.setTitleAt(3, msg("workspace.help"));
        search.getEmptyText().setText(msg("workspace.search"));
        refreshLibraries.setText(msg("workspace.refresh"));
        refreshResources.setText(msg("workspace.refresh"));
        refreshDependencies.setText(msg("workspace.refresh"));
        importType.setText(msg("workspace.import"));
        openResource.setText(msg("workspace.open"));
        openDependency.setText(msg("workspace.open"));
        settings.setText(msg("workspace.settings"));
        compilerHelp.setText(msg("workspace.compiler"));
        workspaceHelp.setText(msg("workspace.documentation"));
        helpText.setText(msg("workspace.help.text"));
        helpText.setCaretPosition(0);
        refreshLibraryTree();
        refreshResourceTree();
        refreshDependencyList();
    }

    private record TypeNode(IrkutSdkCatalog.Type type) {
        @Override public String toString() { return type.name(); }
    }

    private void refreshLibraryTree() {
        var previous = selectedType();
        var root = new DefaultMutableTreeNode();
        var groups = IrkutWorkspaceCatalogModel.search(catalog, search.getText());
        DefaultMutableTreeNode selected = null;
        for (var group : groups) {
            var pkg = new DefaultMutableTreeNode(group.name());
            root.add(pkg);
            for (var type : group.types()) {
                var node = new DefaultMutableTreeNode(new TypeNode(type), false);
                pkg.add(node);
                if (previous != null && previous.qualifiedName().equals(type.qualifiedName())) selected = node;
            }
        }
        libraryTree.setModel(new DefaultTreeModel(root));
        if (selected != null) {
            var path = new TreePath(selected.getPath());
            libraryTree.setSelectionPath(path);
            libraryTree.scrollPathToVisible(path);
        } else if (!search.getText().isBlank() && groups.size() <= 20) {
            for (int i = 0; i < root.getChildCount(); i++)
                libraryTree.expandPath(new TreePath(((DefaultMutableTreeNode)root.getChildAt(i)).getPath()));
        }
        int count = groups.stream().mapToInt(group -> group.types().size()).sum();
        libraryStatus.setText(catalog.types().isEmpty() ? msg("workspace.no.sdk.types")
                : msg("workspace.types") + ": " + count + " / " + catalog.types().size()
                    + " · JAR: " + catalog.artifacts().size());
        libraryStatus.setToolTipText(catalog.problems().isEmpty() ? null : String.join("; ", catalog.problems()));
        showSelectedType();
    }

    private IrkutSdkCatalog.Type selectedType() {
        Object selected = libraryTree.getLastSelectedPathComponent();
        if (selected instanceof DefaultMutableTreeNode node && node.getUserObject() instanceof TypeNode type) return type.type();
        return null;
    }

    private void showSelectedType() {
        var type = selectedType();
        importType.setEnabled(type != null);
        selectionStatus.setText("");
        if (type == null) {
            details.setText(msg("workspace.select.type"));
            return;
        }
        details.setText(type.qualifiedName() + "\n" + type.artifact().getFileName() + "\n\n"
                + String.join("\n", IrkutWorkspaceCatalogModel.signatures(type)));
        details.setCaretPosition(0);
    }

    private void importSelectedType() {
        var type = selectedType();
        if (type == null || project.isDisposed()) return;
        var editor = FileEditorManager.getInstance(project).getSelectedTextEditor();
        if (editor == null) {
            selectionStatus.setText(msg("workspace.open.irk"));
            return;
        }
        var document = editor.getDocument();
        var manager = PsiDocumentManager.getInstance(project);
        manager.commitDocument(document);
        var file = manager.getPsiFile(document);
        if (file == null || file.getFileType() != IrkutFileType.INSTANCE || !file.isWritable() || !document.isWritable()) {
            selectionStatus.setText(msg("workspace.open.irk"));
            return;
        }
        boolean[] inserted = {false};
        WriteCommandAction.runWriteCommandAction(project, () ->
                inserted[0] = IrkutLibraryContext.insertImport(file, document, type.qualifiedName()));
        selectionStatus.setText(msg(inserted[0] ? "workspace.imported" : "workspace.import.skipped"));
    }

    private static final class ResourceNode extends DefaultMutableTreeNode {
        private final VirtualFile file;
        private boolean loaded;
        ResourceNode(VirtualFile file) {
            super(file.getName(), file.isDirectory());
            this.file = file;
            if (file.isDirectory()) add(new DefaultMutableTreeNode("…", false));
        }
    }

    private VirtualFile projectRoot() {
        String base = project.getBasePath();
        return base == null ? null : LocalFileSystem.getInstance().findFileByPath(base.replace('\\', '/'));
    }

    private void refreshResourceTree() {
        var root = new DefaultMutableTreeNode();
        VirtualFile projectDir = projectRoot();
        if (projectDir != null) {
            for (String relative : List.of("src/main/resources", "src/test/resources", "assets", "resources")) {
                VirtualFile file = projectDir.findFileByRelativePath(relative);
                if (file != null && file.isDirectory()) {
                    var node = new ResourceNode(file);
                    node.setUserObject(relative);
                    root.add(node);
                }
            }
        }
        resources.setModel(new DefaultTreeModel(root));
        resourceStatus.setText(root.getChildCount() == 0 ? msg("workspace.no.resources") : msg("workspace.resource.roots"));
        openResource.setEnabled(false);
    }

    private void loadChildren(ResourceNode node) {
        if (node.loaded || !node.file.isValid()) return;
        node.loaded = true;
        node.removeAllChildren();
        var children = Arrays.stream(node.file.getChildren())
                .filter(file -> !file.getName().startsWith("."))
                .sorted(Comparator.comparing(VirtualFile::isDirectory).reversed().thenComparing(VirtualFile::getName))
                .toList();
        for (VirtualFile child : children) node.add(new ResourceNode(child));
        ((DefaultTreeModel)resources.getModel()).nodeStructureChanged(node);
    }

    private VirtualFile selectedResource() {
        Object selected = resources.getLastSelectedPathComponent();
        return selected instanceof ResourceNode node ? node.file : null;
    }

    private record Dependency(String title, VirtualFile file) {
        @Override public String toString() { return title; }
    }

    private void refreshDependencyList() {
        var entries = new TreeMap<String, Dependency>();
        VirtualFile base = projectRoot();
        if (base != null) {
            for (String name : List.of("irk.toml", "irk.lock", "build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts")) {
                VirtualFile file = base.findChild(name);
                if (file != null && !file.isDirectory()) entries.put("0" + name, new Dependency(name, file));
            }
        }
        var sdkRoots = project.getService(IrkutSdkLibraryService.class).roots();
        for (var module : ModuleManager.getInstance(project).getModules()) {
            for (var entry : ModuleRootManager.getInstance(module).getOrderEntries()) {
                if (!(entry instanceof LibraryOrderEntry library)) continue;
                for (VirtualFile file : library.getFiles(OrderRootType.CLASSES)) {
                    if (sdkRoots.contains(file)) continue;
                    String key = file.getUrl();
                    entries.putIfAbsent("1" + key, new Dependency(library.getPresentableName() + " · " + file.getName(), null));
                }
            }
        }
        dependencyModel.clear();
        entries.values().forEach(dependencyModel::addElement);
        dependencyStatus.setText(entries.isEmpty() ? msg("workspace.no.dependencies") : msg("workspace.dependency.entries") + ": " + entries.size());
        openDependency.setEnabled(false);
    }

    private void openSelectedDependency() {
        var entry = dependencies.getSelectedValue();
        if (entry != null) open(entry.file());
    }

    private void open(VirtualFile file) {
        if (file != null && file.isValid() && !file.isDirectory())
            FileEditorManager.getInstance(project).openFile(file, true);
    }

    private static String msg(String key) { return IrkutBundle.message(key); }
    @Override public void dispose() { disposed = true; }
}
