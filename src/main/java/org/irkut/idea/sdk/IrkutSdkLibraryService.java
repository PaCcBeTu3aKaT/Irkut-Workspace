package org.irkut.idea.sdk;

import com.intellij.openapi.components.Service;
import com.intellij.openapi.project.Project;
import org.irkut.idea.diagnostics.IrkutCompilerLocator;

import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

@Service(Service.Level.PROJECT)
public final class IrkutSdkLibraryService {
    private final Project project;
    private volatile State state;
    private record State(Path compiler, long time, IrkutSdkCatalog.Catalog catalog) {}

    public IrkutSdkLibraryService(Project project) { this.project = project; }

    public static IrkutSdkCatalog.Catalog catalog(Project project) {
        return project.getService(IrkutSdkLibraryService.class).catalog();
    }

    public synchronized IrkutSdkCatalog.Catalog catalog() {
        var compiler = IrkutCompilerLocator.find(project.getBasePath(), IrkutProjectSettings.getInstance(project).sdkPath());
        long now = System.nanoTime();
        State current = state;
        if (current != null && Objects.equals(current.compiler(), compiler)
                && now - current.time() < TimeUnit.SECONDS.toNanos(10)) return current.catalog();
        var result = compiler == null ? IrkutSdkCatalog.empty() : IrkutSdkCatalog.read(IrkutSdkCatalog.discover(compiler));
        state = new State(compiler, now, result);
        return result;
    }

    public synchronized void invalidate() { state = null; }
}
