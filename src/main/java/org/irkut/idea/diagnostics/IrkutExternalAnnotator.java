package org.irkut.idea.diagnostics;

import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.ExternalAnnotator;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.util.TextRange;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiFile;
import org.irkut.idea.lang.IrkutFileType;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class IrkutExternalAnnotator
        extends ExternalAnnotator<IrkutExternalAnnotator.Snapshot, IrkutExternalAnnotator.Analysis> {
    private static final Logger LOG = Logger.getInstance(IrkutExternalAnnotator.class);
    private static final int MAX_SOURCE_LENGTH = 1_000_000;
    private final IrkutRecentCache<IrkutDiagnosticCacheKey, Analysis> recent =
            new IrkutRecentCache<>(8, java.util.concurrent.TimeUnit.SECONDS.toNanos(5), System::nanoTime);

    @Override
    public @Nullable Snapshot collectInformation(@NotNull PsiFile file) {
        if (!file.isValid() || file.getFileType() != IrkutFileType.INSTANCE) {
            return null;
        }
        VirtualFile virtualFile = file.getVirtualFile();
        if (virtualFile == null || !virtualFile.isInLocalFileSystem()) {
            return null;
        }
        Path compilerJar = IrkutCompilerLocator.find(file.getProject().getBasePath(),
                IrkutProjectSettings.getInstance(file.getProject()).sdkPath());
        if (compilerJar == null) {
            return null;
        }
        String source = file.getText();
        if (source.length() > MAX_SOURCE_LENGTH) {
            return null;
        }
        String configuredJava = IrkutProjectSettings.getInstance(file.getProject()).javaExecutable();
        var sdk = com.intellij.openapi.roots.ProjectRootManager.getInstance(file.getProject()).getProjectSdk();
        String projectSdk = sdk == null ? null : sdk.getHomePath();
        Path sourcePath = Path.of(virtualFile.getPath());
        Path directory = sourcePath.getParent();
        while (directory != null) {
            if (java.nio.file.Files.isRegularFile(directory.resolve("irk.toml"))) break;
            directory = directory.getParent();
        }
        var settings = IrkutProjectSettings.getInstance(file.getProject());
        if (org.irkut.idea.run.IrkutLaunchPlan.managedProject(directory) && !settings.managedDiagnostics()) return null;
        return new Snapshot(source, compilerJar, configuredJava, projectSdk, directory, sourcePath, settings.diagnosticsClasspath());
    }

    @Override
    public @Nullable Analysis doAnnotate(Snapshot snapshot) {
        if (snapshot == null) {
            return null;
        }
        ProgressManager.checkCanceled();
        try {
            var javaExecutable = org.irkut.idea.sdk.IrkutJavaExecutable.require(snapshot.configuredJava(),
                    org.irkut.idea.sdk.IrkutJavaExecutable.requiredVersion(snapshot.compilerJar()), snapshot.projectSdk());
            var key = snapshot.projectRoot() == null
                    ? IrkutDiagnosticCacheKey.create(snapshot.sourcePath(), snapshot.source(), snapshot.compilerJar(), javaExecutable) : null;
            if (key != null) {
                var cached = recent.get(key);
                ProgressManager.checkCanceled();
                if (cached != null) return cached;
            }
            IrkutDiagnosticsJson.Result response = snapshot.projectRoot() == null
                    ? IrkutCompilerRunner.check(snapshot.compilerJar(), snapshot.source(), javaExecutable, ProgressManager::checkCanceled)
                    : IrkutCompilerRunner.checkProject(snapshot.compilerJar(), snapshot.source(), javaExecutable,
                    snapshot.projectRoot(), snapshot.sourcePath(), snapshot.classpath(), ProgressManager::checkCanceled);
            List<Highlight> highlights = new ArrayList<>();
            for (IrkutDiagnosticsJson.Problem problem : response.problems()) {
                IrkutUtf8Ranges.Range range = IrkutUtf8Ranges.fromBytes(
                        snapshot.source(), problem.startByte(), problem.endByte());
                if (range != null) {
                    highlights.add(new Highlight(problem.code(), problem.severity(), problem.message(), range));
                }
            }
            ProgressManager.checkCanceled();
            var analysis = new Analysis(snapshot.source(), List.copyOf(highlights));
            if (key != null && highlights.size() <= 256 && key.equals(IrkutDiagnosticCacheKey.create(
                    snapshot.sourcePath(), snapshot.source(), snapshot.compilerJar(), javaExecutable))) recent.put(key, analysis);
            return analysis;
        } catch (ProcessCanceledException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ProcessCanceledException();
        } catch (IOException | IllegalArgumentException ex) {
            LOG.debug("Irkut diagnostics unavailable", ex);
            return null;
        }
    }

    @Override
    public void apply(@NotNull PsiFile file, @Nullable Analysis analysis, @NotNull AnnotationHolder holder) {
        if (analysis == null || !file.isValid() || !analysis.source().equals(file.getText())) {
            return;
        }
        var document = PsiDocumentManager.getInstance(file.getProject()).getDocument(file);
        if (document == null || !analysis.source().contentEquals(document.getCharsSequence())) {
            return;
        }
        for (Highlight highlight : analysis.highlights()) {
            HighlightSeverity severity = switch (highlight.severity()) {
                case "warning" -> HighlightSeverity.WARNING;
                case "info" -> HighlightSeverity.INFORMATION;
                default -> HighlightSeverity.ERROR;
            };
            TextRange range = new TextRange(highlight.range().start(), highlight.range().end());
            holder.newAnnotation(severity, highlight.code() + ": " + highlight.message())
                    .range(range)
                    .create();
        }
    }

    public record Snapshot(String source, Path compilerJar, String configuredJava, String projectSdk, Path projectRoot, Path sourcePath, String classpath) {
    }

    public record Analysis(String source, List<Highlight> highlights) {
    }

    public record Highlight(String code, String severity, String message, IrkutUtf8Ranges.Range range) {
    }
}
