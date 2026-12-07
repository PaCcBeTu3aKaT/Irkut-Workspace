package org.irkut.idea.sdk;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.AdditionalLibraryRootsListener;
import com.intellij.openapi.vfs.JarFileSystem;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.util.concurrency.AppExecutorUtil;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

@Service(Service.Level.PROJECT)
public final class IrkutSdkLibraryService implements Disposable {
    private final Project project;
    private final IrkutSdkIndex index = new IrkutSdkIndex();
    private volatile IrkutSdkCatalog.Catalog catalog = IrkutSdkCatalog.empty();
    private volatile List<VirtualFile> roots = List.of();
    private volatile boolean disposed;
    private ScheduledFuture<?> refreshTask;

    public IrkutSdkLibraryService(Project project) { this.project = project; }

    public static IrkutSdkCatalog.Catalog catalog(Project project) {
        return project.getService(IrkutSdkLibraryService.class).catalog;
    }

    public List<VirtualFile> roots() { return roots; }

    public synchronized void start() {
        if (disposed || refreshTask != null || ApplicationManager.getApplication().isUnitTestMode()) return;
        refreshTask = AppExecutorUtil.getAppScheduledExecutorService().scheduleWithFixedDelay(
                this::refreshSafely, 0, 5, TimeUnit.SECONDS);
    }

    public void invalidate() {
        start();
        if (!disposed && !ApplicationManager.getApplication().isUnitTestMode())
            AppExecutorUtil.getAppExecutorService().execute(this::refreshSafely);
    }

    private void refreshSafely() {
        if (disposed || project.isDisposed()) return;
        try {
            refresh();
        } catch (RuntimeException error) {
            com.intellij.openapi.diagnostic.Logger.getInstance(IrkutSdkLibraryService.class).debug("Cannot refresh Irkut SDK", error);
        }
    }

    private synchronized void refresh() {
        if (disposed || project.isDisposed()) return;
        Path root = IrkutSdkRootLocator.find(project.getBasePath(), IrkutProjectSettings.getInstance(project).sdkPath());
        var next = index.refresh(root);
        if (catalog == next) return;
        var binaryRoots = new ArrayList<VirtualFile>();
        for (Path artifact : next.artifacts()) {
            if (artifact.getFileName().toString().equals("irkut-compiler.jar")) continue;
            VirtualFile local = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(artifact);
            if (local == null) continue;
            VirtualFile jar = JarFileSystem.getInstance().getJarRootForLocalFile(local);
            if (jar != null) binaryRoots.add(jar);
        }
        if (disposed || project.isDisposed()) return;
        catalog = next;
        List<VirtualFile> desired = List.copyOf(binaryRoots);
        ApplicationManager.getApplication().invokeLater(() -> {
            if (disposed || project.isDisposed() || catalog != next) return;
            List<VirtualFile> previous = roots;
            roots = desired;
            if (!previous.equals(desired)) {
                ApplicationManager.getApplication().runWriteAction(() ->
                        AdditionalLibraryRootsListener.fireAdditionalLibraryChanged(project, "Irkut SDK", previous, desired, "Irkut SDK"));
            }
            com.intellij.codeInsight.daemon.DaemonCodeAnalyzer.getInstance(project).restart();
        });
    }

    @Override public synchronized void dispose() {
        disposed = true;
        if (refreshTask != null) refreshTask.cancel(true);
    }
}
