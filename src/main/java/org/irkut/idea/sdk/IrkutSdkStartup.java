package org.irkut.idea.sdk;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.startup.StartupActivity;
import org.jetbrains.annotations.NotNull;

public final class IrkutSdkStartup implements StartupActivity.DumbAware {
    @Override public void runActivity(@NotNull Project project) {
        project.getService(IrkutSdkLibraryService.class).start();
    }
}
