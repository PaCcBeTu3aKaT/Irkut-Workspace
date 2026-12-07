package org.irkut.idea.run;

import com.intellij.execution.actions.ConfigurationContext;
import com.intellij.execution.actions.LazyRunConfigurationProducer;
import com.intellij.execution.configurations.ConfigurationFactory;
import com.intellij.execution.configurations.ConfigurationTypeUtil;
import com.intellij.openapi.util.Ref;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import org.irkut.idea.lang.IrkutFileType;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Files;
import java.nio.file.Path;

public final class IrkutRunConfigurationProducer extends LazyRunConfigurationProducer<IrkutRunConfiguration> {
    @Override
    public @NotNull ConfigurationFactory getConfigurationFactory() {
        return ConfigurationTypeUtil.findConfigurationType(IrkutRunConfigurationType.class)
                .getConfigurationFactories()[0];
    }

    @Override
    protected boolean setupConfigurationFromContext(@NotNull IrkutRunConfiguration configuration,
                                                     @NotNull ConfigurationContext context,
                                                     @NotNull Ref<PsiElement> sourceElement) {
        PsiFile file = irkutFile(context);
        if (file == null || file.getVirtualFile() == null || !file.getVirtualFile().isInLocalFileSystem()) {
            return false;
        }
        Path source = Path.of(file.getVirtualFile().getPath());
        Path project = findProject(source.getParent(), file.getProject().getBasePath());
        Path input = project != null ? project : source;
        configuration.setInputPath(input.toString());
        configuration.setMode(IrkutLaunchPlan.managedProject(project) ? IrkutLaunchPlan.Mode.GRADLE_RUN : IrkutLaunchPlan.Mode.RUN);
        configuration.setName("Irkut: " + input.getFileName());
        sourceElement.set(file);
        return true;
    }

    @Override
    public boolean isConfigurationFromContext(@NotNull IrkutRunConfiguration configuration,
                                               @NotNull ConfigurationContext context) {
        PsiFile file = irkutFile(context);
        if (file == null || file.getVirtualFile() == null) {
            return false;
        }
        Path source = Path.of(file.getVirtualFile().getPath());
        Path project = findProject(source.getParent(), file.getProject().getBasePath());
        Path target = project != null ? project : source;
        IrkutLaunchPlan.Mode expected = IrkutLaunchPlan.managedProject(project) ? IrkutLaunchPlan.Mode.GRADLE_RUN : IrkutLaunchPlan.Mode.RUN;
        if (configuration.mode() != expected) return false;
        try {
            return IrkutLaunchPlan.source(configuration.inputPath(), file.getProject().getBasePath()).equals(target);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static PsiFile irkutFile(ConfigurationContext context) {
        PsiElement element = context.getPsiLocation();
        if (element == null) {
            return null;
        }
        PsiFile file = element.getContainingFile();
        return file != null && file.getFileType() == IrkutFileType.INSTANCE ? file : null;
    }

    private static Path findProject(Path from, String basePath) {
        if (from == null || basePath == null) {
            return null;
        }
        Path base = Path.of(basePath).toAbsolutePath().normalize();
        Path current = from.toAbsolutePath().normalize();
        while (current != null && current.startsWith(base)) {
            if (Files.isRegularFile(current.resolve("irk.toml"))) {
                return current;
            }
            current = current.getParent();
        }
        return null;
    }
}
