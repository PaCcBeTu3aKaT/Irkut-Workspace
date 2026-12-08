package org.irkut.idea.workspace;

import com.intellij.ide.BrowserUtil;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptor;
import com.intellij.openapi.ui.Messages;
import org.irkut.idea.project.IrkutGradleBridge;
import org.irkut.idea.run.IrkutLaunchPlan;
import java.nio.file.Path;
import java.io.IOException;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.options.ShowSettingsUtil;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.LibraryOrderEntry;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.OrderRootType;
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
import org.irkut.idea.science.IrkutScientificWorkspacePanel;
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
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

final class IrkutWorkspacePanel extends JPanel implements Disposable {
    private final Project project;
    private final IrkutScientificWorkspacePanel science;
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
    private final JButton createResourceFolder = new JButton();
    private final JButton importResource = new JButton();
    private boolean resourceBusy;
    private final JButton refreshDependencies = new JButton();
    private final JButton openDependency = new JButton();
    private final JButton addDependency = new JButton();
    private final JButton removeDependency = new JButton();
    private final JButton syncDependencies = new JButton();
    private final JButton settings = new JButton();
    private final JButton compilerHelp = new JButton();
    private final JButton workspaceHelp = new JButton();
    private final JTextArea helpText = new JTextArea();
    private final JTree resources = new JTree(new DefaultMutableTreeNode());
    private final JBTextField resourceSearch = new JBTextField();
    private final JComboBox<IrkutResourceIndex.Kind> resourceFilter = new JComboBox<>(IrkutResourceIndex.Kind.values());
    private final JLabel previewImage = new JLabel("", SwingConstants.CENTER);
    private final JTextArea previewText = new JTextArea();
    private final IrkutResourcePreviewCache previews;
    private final Timer resourceSearchDelay = new Timer(180, event -> refreshResourceTree());
    private java.util.concurrent.Future<?> resourceScan;
    private int resourceGeneration;
    private final DefaultListModel<Dependency> dependencyModel = new DefaultListModel<>();
    private final JBList<Dependency> dependencies = new JBList<>(dependencyModel);
    private final JLabel resourceStatus = new JLabel();
    private final JLabel dependencyStatus = new JLabel();
    private IrkutSdkCatalog.Catalog catalog;
    private boolean disposed;

    IrkutWorkspacePanel(Project project) {
        super(new BorderLayout());
        this.project = project;
        science = new IrkutScientificWorkspacePanel(project);
        previews = new IrkutResourcePreviewCache(project.getBasePath() == null ? null : Path.of(project.getBasePath()), path -> {
            resources.repaint();
            var selected = selectedResource();
            if (selected != null) refreshSelectedPreview(path, selected);
        });
        resourceSearchDelay.setRepeats(false);
        catalog = IrkutSdkLibraryService.catalog(project);
        setBorder(JBUI.Borders.empty(4));
        tabs.addTab("", libraryPage());
        tabs.addTab("", resourcePage());
        tabs.addTab("", dependencyPage());
        tabs.addTab("", helpPage());
        tabs.addTab("", science);
        add(tabs, BorderLayout.CENTER);
        tabs.addChangeListener(event -> {
            if (tabs.getSelectedIndex() == 4) science.activate();
            if (tabs.getSelectedIndex() == 1) refreshResourceTree();
            if (tabs.getSelectedIndex() == 2) refreshDependencyList();
        });
        project.getMessageBus().connect(this).subscribe(IrkutSdkLibraryService.CATALOG_CHANGED, next -> {
            if (disposed) return;
            catalog = next;
            science.catalogChanged(next);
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
        details.setFont(new JLabel().getFont());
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
        resources.setRowHeight(JBUI.scale(24));
        var filters = new JPanel(new BorderLayout(4, 4));
        filters.add(resourceSearch, BorderLayout.CENTER);
        filters.add(resourceFilter, BorderLayout.SOUTH);
        page.add(filters, BorderLayout.NORTH);
        resourceFilter.setRenderer(new DefaultListCellRenderer() {
            @Override public java.awt.Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value instanceof IrkutResourceIndex.Kind kind) setText(kindLabel(kind));
                return this;
            }
        });
        resourceSearch.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { resourceSearchDelay.restart(); }
            @Override public void removeUpdate(DocumentEvent e) { resourceSearchDelay.restart(); }
            @Override public void changedUpdate(DocumentEvent e) { resourceSearchDelay.restart(); }
        });
        resourceFilter.addActionListener(event -> resourceSearchDelay.restart());
        resources.setCellRenderer(new javax.swing.tree.DefaultTreeCellRenderer() {
            @Override public java.awt.Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded, boolean leaf, int row, boolean focus) {
                super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, focus);
                var visible = tree.getVisibleRect();
                int height = tree.getRowHeight();
                boolean onScreen = row >= 0 && height > 0 && row >= Math.max(0, visible.y / height - 2)
                        && row <= (visible.y + visible.height) / height + 2;
                if (onScreen && value instanceof ResourceNode node && !node.file.isDirectory()
                        && IrkutResourceIndex.kind(node.file.getName()) == IrkutResourceIndex.Kind.IMAGE) {
                    var item = previews.get(node.file, true);
                    if (item != null && item.thumbnail() != null) setIcon(item.thumbnail());
                }
                return this;
            }
        });
        resources.addTreeWillExpandListener(new TreeWillExpandListener() {
            @Override public void treeWillExpand(TreeExpansionEvent event) {
                Object last = event.getPath().getLastPathComponent();
                if (last instanceof ResourceNode node) loadChildren(node);
            }
            @Override public void treeWillCollapse(TreeExpansionEvent event) {}
        });
        resources.addTreeSelectionListener(event -> {
            updateResourceButtons();
            showResourcePreview();
        });
        resources.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && resources.getPathForLocation(event.getX(), event.getY()) != null) open(selectedResource());
            }
        });
        refreshResources.addActionListener(event -> refreshResourceTree());
        openResource.addActionListener(event -> open(selectedResource()));
        previewText.setEditable(false);
        previewText.setLineWrap(false);
        previewText.setBorder(JBUI.Borders.empty(4));
        var preview = new JPanel(new BorderLayout());
        preview.add(previewImage, BorderLayout.NORTH);
        preview.add(new JBScrollPane(previewText), BorderLayout.CENTER);
        var split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JBScrollPane(resources), preview);
        split.setResizeWeight(0.65);
        split.setDividerLocation(230);
        page.add(split, BorderLayout.CENTER);
        createResourceFolder.addActionListener(event -> createResourceFolder());
        importResource.addActionListener(event -> importResources());
        page.add(buttons(resourceStatus, refreshResources, openResource, createResourceFolder, importResource), BorderLayout.SOUTH);
        return page;
    }

    private JPanel dependencyPage() {
        var page = new JPanel(new BorderLayout(0, 4));
        dependencies.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        dependencies.addListSelectionListener(event -> updateDependencyButtons());
        dependencies.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) openSelectedDependency();
            }
        });
        refreshDependencies.addActionListener(event -> refreshDependencyList());
        openDependency.addActionListener(event -> openSelectedDependency());
        page.add(new JBScrollPane(dependencies), BorderLayout.CENTER);
        addDependency.addActionListener(event -> editDependency(false));
        removeDependency.addActionListener(event -> editDependency(true));
        syncDependencies.addActionListener(event -> syncGradle());
        page.add(buttons(dependencyStatus, refreshDependencies, openDependency, addDependency, removeDependency, syncDependencies), BorderLayout.SOUTH);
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

    private static JPanel buttons(JLabel label, JButton... buttons) {
        var panel = new JPanel(new BorderLayout());
        panel.add(label, BorderLayout.NORTH);
        var rows = new JPanel(new java.awt.GridLayout(0, 2, 4, 4));
        for (var button : buttons) rows.add(button);
        panel.add(rows, BorderLayout.SOUTH);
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
        tabs.setTitleAt(4, msg("science.workspace.title"));
        science.relabel();
        search.getEmptyText().setText(msg("workspace.search"));
        resourceSearch.getEmptyText().setText(msg("workspace.resource.search"));
        resourceFilter.repaint();
        refreshLibraries.setText(msg("workspace.refresh"));
        refreshResources.setText(msg("workspace.refresh"));
        refreshDependencies.setText(msg("workspace.refresh"));
        importType.setText(msg("workspace.import"));
        openResource.setText(msg("workspace.open"));
        openDependency.setText(msg("workspace.open"));
        createResourceFolder.setText(msg("workspace.new.folder"));
        importResource.setText(msg("workspace.import.files"));
        addDependency.setText(msg("workspace.add.dependency"));
        removeDependency.setText(msg("workspace.remove.dependency"));
        syncDependencies.setText(msg("workspace.sync.gradle"));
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
        importType.setEnabled(false);
        ApplicationManager.getApplication().invokeLater(() -> {
            if (disposed || project.isDisposed()) return;
            try {
                importTypeIntoEditor(type);
            } catch (com.intellij.openapi.progress.ProcessCanceledException ex) {
                throw ex;
            } catch (RuntimeException ex) {
                selectionStatus.setText(msg("workspace.import.failed"));
                selectionStatus.setToolTipText(ex.toString());
                com.intellij.openapi.diagnostic.Logger.getInstance(IrkutWorkspacePanel.class).warn("Cannot insert Irkut import", ex);
            } finally {
                importType.setEnabled(selectedType() != null);
            }
        }, com.intellij.openapi.application.ModalityState.defaultModalityState());
    }

    private void importTypeIntoEditor(IrkutSdkCatalog.Type type) {
        var editors = FileEditorManager.getInstance(project);
        var editor = editors.getSelectedTextEditor();
        var manager = PsiDocumentManager.getInstance(project);
        var document = editor == null ? null : editor.getDocument();
        if (document == null) {
            var selected = editors.getSelectedFiles();
            if (selected.length == 1 && selected[0].getFileType() == IrkutFileType.INSTANCE)
                document = FileDocumentManager.getInstance().getDocument(selected[0]);
        }
        if (document == null) {
            selectionStatus.setText(msg("workspace.open.irk"));
            return;
        }
        var target = document;
        manager.commitDocument(target);
        var file = manager.getPsiFile(target);
        if (file == null || file.getFileType() != IrkutFileType.INSTANCE) {
            selectionStatus.setText(msg("workspace.open.irk"));
            return;
        }
        if (!file.isWritable() || !target.isWritable()) {
            selectionStatus.setText(msg("workspace.import.readonly") + " " + file.getName());
            return;
        }
        IrkutLibraryContext.ImportResult[] outcome = {IrkutLibraryContext.ImportResult.INVALID};
        WriteCommandAction.runWriteCommandAction(project, () -> {
            outcome[0] = IrkutLibraryContext.insertImportDetailed(file, target, type.qualifiedName());
        });
        String key = switch (outcome[0]) {
            case INSERTED -> "workspace.imported";
            case ALREADY_IMPORTED -> "workspace.import.already";
            case CONFLICT -> "workspace.import.conflict";
            case READ_ONLY -> "workspace.import.readonly";
            case INVALID -> "workspace.import.invalid";
        };
        selectionStatus.setText(msg(key) + " " + file.getName());
        selectionStatus.setToolTipText(type.qualifiedName() + " · " + file.getName());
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
        if (disposed) return;
        resourceSearchDelay.stop();
        int generation = ++resourceGeneration;
        if (resourceScan != null) resourceScan.cancel(true);
        var kind = (IrkutResourceIndex.Kind) resourceFilter.getSelectedItem();
        String query = resourceSearch.getText();
        if (!query.isBlank() || kind != IrkutResourceIndex.Kind.ALL) {
            searchResources(generation, query, kind == null ? IrkutResourceIndex.Kind.ALL : kind);
            return;
        }
        var root = new DefaultMutableTreeNode();
        VirtualFile projectDir = projectRoot();
        if (projectDir != null) {
            for (String relative : IrkutWorkspaceResources.ROOTS) {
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
        updateResourceButtons();
        showResourcePreview();
    }

    private void searchResources(int generation, String query, IrkutResourceIndex.Kind kind) {
        String base = project.getBasePath();
        resources.setModel(new DefaultTreeModel(new DefaultMutableTreeNode()));
        resourceStatus.setText(msg("workspace.working"));
        resourceScan = ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                var result = IrkutResourceIndex.search(base == null ? null : Path.of(base), query, kind, 1000);
                if (Thread.currentThread().isInterrupted()) return;
                var root = new DefaultMutableTreeNode();
                for (var entry : result.entries()) {
                    if (Thread.currentThread().isInterrupted()) return;
                    var file = LocalFileSystem.getInstance().findFileByPath(entry.path().toString().replace('\\', '/'));
                    if (file == null) file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(entry.path());
                    if (file == null || !file.isValid() || file.isDirectory()) continue;
                    var node = new ResourceNode(file);
                    node.setUserObject(entry.relative());
                    root.add(node);
                }
                SwingUtilities.invokeLater(() -> {
                    if (disposed || project.isDisposed() || generation != resourceGeneration) return;
                    resources.setModel(new DefaultTreeModel(root));
                    resourceStatus.setText(msg("workspace.resource.matches") + ": " + root.getChildCount()
                            + (result.truncated() ? " · " + msg("workspace.resource.limit") : ""));
                    updateResourceButtons();
                    showResourcePreview();
                });
            } catch (IOException | RuntimeException error) {
                SwingUtilities.invokeLater(() -> {
                    if (!disposed && !project.isDisposed() && generation == resourceGeneration)
                        resourceStatus.setText(msg("workspace.error") + ": " + error.getMessage());
                });
            }
        });
    }

    private static String kindLabel(IrkutResourceIndex.Kind kind) {
        return msg("workspace.resource.kind." + kind.name().toLowerCase(java.util.Locale.ROOT));
    }

    private void refreshSelectedPreview(String path, VirtualFile selected) {
        if (selected.getPath().equals(path) || previews.get(selected, false) == null) showResourcePreview();
    }

    private void showResourcePreview() {
        var file = selectedResource();
        previewImage.setIcon(null);
        if (file == null || !file.isValid() || file.isDirectory()) {
            previewText.setText(msg("workspace.resource.select"));
            return;
        }
        var item = previews.get(file, true);
        String info = file.getName() + "\n" + kindLabel(IrkutResourceIndex.kind(file.getName()))
                + " · " + file.getLength() + " B\n";
        if (item == null) {
            previewText.setText(info + "\n" + msg("workspace.working"));
            return;
        }
        if (item.error() != null) {
            previewText.setText(info + "\n" + msg("workspace.error") + ": " + item.error());
            return;
        }
        var result = item.result();
        if (result.width() > 0 && result.height() > 0) info += result.width() + " × " + result.height() + "\n";
        if (item.icon() != null) previewImage.setIcon(item.icon());
        String content = result.text();
        if (result.truncated()) content += "\n\n" + msg("workspace.preview.truncated");
        if (result.limited()) content = msg("workspace.preview.limited");
        if (content.isEmpty() && item.icon() == null) content = msg("workspace.preview.unavailable");
        previewText.setText(info + "\n" + content);
        previewText.setCaretPosition(0);
    }

    private void updateResourceButtons() {
        var selected = selectedResource();
        boolean valid = selected != null && selected.isValid();
        openResource.setEnabled(valid && !selected.isDirectory());
        boolean folder = valid && selected.isDirectory() && selected.isInLocalFileSystem() && !resourceBusy;
        createResourceFolder.setEnabled(folder);
        importResource.setEnabled(folder);
        refreshResources.setEnabled(!resourceBusy);
    }

    private void createResourceFolder() {
        var selected = selectedResource();
        if (selected == null || !selected.isDirectory() || resourceBusy) return;
        String name = Messages.showInputDialog(project, msg("workspace.folder.prompt"), msg("workspace.new.folder"), Messages.getQuestionIcon());
        if (name == null) return;
        resourceOperation(selected, (base, target) -> IrkutWorkspaceResources.createFolder(base, target, name));
    }

    private void importResources() {
        var selected = selectedResource();
        if (selected == null || !selected.isDirectory() || resourceBusy) return;
        var descriptor = new FileChooserDescriptor(true, false, false, false, false, true);
        descriptor.setTitle(msg("workspace.import.files"));
        var files = FileChooser.chooseFiles(descriptor, project, null);
        if (files.length == 0) return;
        if (Arrays.stream(files).anyMatch(file -> !file.isInLocalFileSystem() || file.isDirectory())) return;
        var paths = Arrays.stream(files).map(file -> Path.of(file.getPath())).toList();
        resourceOperation(selected, (base, target) -> IrkutWorkspaceResources.copyFiles(base, target, paths));
    }

    @FunctionalInterface
    private interface ResourceOperation { void run(Path base, Path target) throws IOException; }

    private void resourceOperation(VirtualFile selected, ResourceOperation operation) {
        String basePath = project.getBasePath();
        if (basePath == null) return;
        Path base = Path.of(basePath), target = Path.of(selected.getPath());
        resourceBusy = true;
        updateResourceButtons();
        resourceStatus.setText(msg("workspace.working"));
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            String error = null;
            try {
                operation.run(base, target);
            } catch (IOException | IllegalArgumentException ex) {
                error = ex.getMessage();
            }
            selected.refresh(false, true);
            String failure = error;
            SwingUtilities.invokeLater(() -> {
                if (disposed || project.isDisposed()) return;
                resourceBusy = false;
                refreshResourceTree();
                resourceStatus.setText(failure == null ? msg("workspace.resource.done") : msg("workspace.error") + ": " + failure);
            });
        });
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

    private record Dependency(String title, VirtualFile file, String coordinate) {
        Dependency(String title, VirtualFile file) { this(title, file, null); }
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
        var script = managedBuildFile();
        if (script != null) {
            var document = FileDocumentManager.getInstance().getDocument(script);
            if (document != null) {
                try {
                    for (String coordinate : IrkutWorkspaceDependencies.entries(document.getText()))
                        entries.put("0-managed-" + coordinate, new Dependency(coordinate + " · Workspace", script, coordinate));
                } catch (IllegalArgumentException ex) {
                    entries.put("0-invalid", new Dependency(msg("workspace.invalid.block"), script));
                }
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
        updateDependencyButtons();
    }

    private VirtualFile managedBuildFile() {
        var base = projectRoot();
        if (base == null || !IrkutLaunchPlan.managedProject(Path.of(base.getPath()))) return null;
        VirtualFile script = base.findChild("build.gradle.kts");
        return script != null ? script : base.findChild("build.gradle");
    }

    private void updateDependencyButtons() {
        var selected = dependencies.getSelectedValue();
        openDependency.setEnabled(selected != null && selected.file() != null);
        var script = managedBuildFile();
        addDependency.setEnabled(script != null && script.isWritable());
        removeDependency.setEnabled(script != null && script.isWritable() && selected != null && selected.coordinate() != null);
        syncDependencies.setEnabled(script != null && project.getService(IrkutGradleBridge.class) != null);
    }

    private void editDependency(boolean remove) {
        var script = managedBuildFile();
        if (script == null || !script.isWritable()) return;
        var document = FileDocumentManager.getInstance().getDocument(script);
        if (document == null || !document.isWritable()) return;
        String coordinate;
        if (remove) {
            var selected = dependencies.getSelectedValue();
            if (selected == null || selected.coordinate() == null) return;
            coordinate = selected.coordinate();
            if (Messages.showYesNoDialog(project, msg("workspace.remove.prompt") + " " + coordinate,
                    msg("workspace.remove.dependency"), Messages.getQuestionIcon()) != Messages.YES) return;
        } else {
            coordinate = Messages.showInputDialog(project, msg("workspace.coordinate.prompt"),
                    msg("workspace.add.dependency"), Messages.getQuestionIcon());
            if (coordinate == null) return;
        }
        try {
            String before = document.getText();
            String after = remove ? IrkutWorkspaceDependencies.remove(before, coordinate)
                    : IrkutWorkspaceDependencies.add(before, coordinate);
            if (!before.equals(after)) {
                WriteCommandAction.runWriteCommandAction(project, () -> { document.setText(after); });
                FileDocumentManager.getInstance().saveDocument(document);
            }
            refreshDependencyList();
            dependencyStatus.setText(msg("workspace.dependency.changed"));
        } catch (IllegalArgumentException ex) {
            dependencyStatus.setText(msg("workspace.error") + ": " + ex.getMessage());
        }
    }

    private void syncGradle() {
        var bridge = project.getService(IrkutGradleBridge.class);
        var script = managedBuildFile();
        String base = project.getBasePath();
        if (bridge == null || script == null || base == null) return;
        var document = FileDocumentManager.getInstance().getDocument(script);
        if (document != null) FileDocumentManager.getInstance().saveDocument(document);
        try {
            bridge.sync(project, Path.of(base));
            dependencyStatus.setText(msg("workspace.sync.requested"));
        } catch (RuntimeException error) {
            dependencyStatus.setText(msg("workspace.error") + ": " + error.getMessage());
        }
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
    @Override public void dispose() {
        disposed = true;
        science.dispose();
        resourceSearchDelay.stop();
        if (resourceScan != null) resourceScan.cancel(true);
        previews.dispose();
    }
}
