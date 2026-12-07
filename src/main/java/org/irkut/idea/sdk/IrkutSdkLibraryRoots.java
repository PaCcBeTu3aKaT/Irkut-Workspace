package org.irkut.idea.sdk;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.AdditionalLibraryRootsProvider;
import com.intellij.openapi.roots.SyntheticLibrary;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public final class IrkutSdkLibraryRoots extends AdditionalLibraryRootsProvider {
    @Override public @NotNull Collection<SyntheticLibrary> getAdditionalProjectLibraries(@NotNull Project project) {
        var roots = project.getService(IrkutSdkLibraryService.class).roots();
        return roots.isEmpty() ? List.of() : List.of(SyntheticLibrary.newImmutableLibrary("irkut-sdk", List.of(), roots, Set.of(), null));
    }
}
