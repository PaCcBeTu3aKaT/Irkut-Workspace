package org.irkut.idea.project;

import com.intellij.openapi.project.Project;
import java.nio.file.Path;

public interface IrkutGradleBridge {
    void link(Project project, Path root);
    void sync(Project project, Path root);
}
