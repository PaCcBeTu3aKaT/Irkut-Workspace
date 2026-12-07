package org.irkut.idea.project;

import com.intellij.openapi.externalSystem.importing.ImportSpecBuilder;
import com.intellij.openapi.externalSystem.service.execution.ProgressExecutionMode;
import com.intellij.openapi.externalSystem.util.ExternalSystemUtil;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectRootManager;
import org.jetbrains.plugins.gradle.settings.DistributionType;
import org.jetbrains.plugins.gradle.settings.GradleProjectSettings;
import org.jetbrains.plugins.gradle.settings.GradleSettings;
import org.jetbrains.plugins.gradle.util.GradleConstants;

import java.nio.file.Path;

public final class IrkutGradleBridgeImpl implements IrkutGradleBridge {
    @Override public void sync(Project project, Path root) {
        if (project.isDisposed()) return;
        String path = root.toAbsolutePath().normalize().toString().replace('\\', '/');
        if (GradleSettings.getInstance(project).getLinkedProjectSettings(path) == null) {
            link(project, root);
            return;
        }
        ExternalSystemUtil.refreshProject(path, new ImportSpecBuilder(project, GradleConstants.SYSTEM_ID)
                .use(ProgressExecutionMode.IN_BACKGROUND_ASYNC));
    }

    @Override public void link(Project project, Path root) {
        if (project.isDisposed()) return;
        String path = root.toAbsolutePath().normalize().toString().replace('\\', '/');
        if (GradleSettings.getInstance(project).getLinkedProjectSettings(path) != null) return;
        var settings = new GradleProjectSettings(path);
        settings.setDistributionType(DistributionType.DEFAULT_WRAPPED);
        settings.setResolveModulePerSourceSet(false);
        var sdk = ProjectRootManager.getInstance(project).getProjectSdk();
        if (sdk != null) settings.setGradleJvm(sdk.getName());
        ExternalSystemUtil.linkExternalProject(settings, new ImportSpecBuilder(project, GradleConstants.SYSTEM_ID)
                .use(ProgressExecutionMode.IN_BACKGROUND_ASYNC));
    }
}
