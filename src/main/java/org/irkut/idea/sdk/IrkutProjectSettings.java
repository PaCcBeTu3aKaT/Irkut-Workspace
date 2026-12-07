package org.irkut.idea.sdk;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.components.StoragePathMacros;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@Service(Service.Level.PROJECT)
@State(name = "IrkutSettings", storages = @Storage(StoragePathMacros.WORKSPACE_FILE))
public final class IrkutProjectSettings implements PersistentStateComponent<IrkutProjectSettings.Data> {
    public static final class Data {
        public String sdkPath = "";
        public String javaExecutable = "";
        public String gradleExecutable = "";
        public boolean managedDiagnostics;
        public boolean colorPreview = true;
        public boolean smartLayout = true;
        public boolean smartHomoglyphs = true;
        public String diagnosticsClasspath = "";
    }

    private volatile Data data = new Data();
    private final Project project;

    public IrkutProjectSettings(Project project) { this.project = project; }

    public static IrkutProjectSettings getInstance(@NotNull Project project) {
        return project.getService(IrkutProjectSettings.class);
    }

    @Override
    public @NotNull Data getState() {
        return data;
    }

    @Override
    public void loadState(@NotNull Data newState) {
        data = newState;
    }

    public String sdkPath() {
        return data.sdkPath == null ? "" : data.sdkPath;
    }

    public String javaExecutable() {
        return data.javaExecutable == null ? "" : data.javaExecutable;
    }

    public String gradleExecutable() {
        return data.gradleExecutable == null ? "" : data.gradleExecutable;
    }

    public boolean colorPreview() { return data.colorPreview; }
    public void setColorPreview(boolean value) { data.colorPreview = value; }

    public boolean smartLayout() { return data.smartLayout; }
    public boolean smartHomoglyphs() { return data.smartHomoglyphs; }
    public void setSmartInput(boolean layout, boolean homoglyphs) { data.smartLayout = layout; data.smartHomoglyphs = homoglyphs; }

    public boolean managedDiagnostics() { return data.managedDiagnostics; }
    public String diagnosticsClasspath() { return data.diagnosticsClasspath == null ? "" : data.diagnosticsClasspath; }

    public void update(String sdkPath, String javaExecutable, String gradleExecutable) {
        update(sdkPath, javaExecutable, gradleExecutable, managedDiagnostics(), diagnosticsClasspath());
    }

    public void update(String sdkPath, String javaExecutable, String gradleExecutable,
                       boolean managedDiagnostics, String diagnosticsClasspath) {
        Data next = new Data();
        next.sdkPath = sdkPath == null ? "" : sdkPath.strip();
        next.javaExecutable = javaExecutable == null ? "" : javaExecutable.strip();
        next.gradleExecutable = gradleExecutable == null ? "" : gradleExecutable.strip();
        next.managedDiagnostics = managedDiagnostics;
        next.colorPreview = data.colorPreview;
        next.smartLayout = data.smartLayout;
        next.smartHomoglyphs = data.smartHomoglyphs;
        next.diagnosticsClasspath = diagnosticsClasspath == null ? "" : diagnosticsClasspath.strip();
        boolean sdkChanged = !java.util.Objects.equals(data.sdkPath, next.sdkPath);
        data = next;
        if (sdkChanged && !project.isDisposed()) project.getService(IrkutSdkLibraryService.class).invalidate();
    }
}
