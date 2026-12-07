package org.irkut.idea.science;

import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorPolicy;
import com.intellij.openapi.fileEditor.FileEditorProvider;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

public final class IrkutScientificEditorProvider implements FileEditorProvider, DumbAware {
    @Override public boolean accept(@NotNull Project project, @NotNull VirtualFile file) {
        String extension = file.getExtension();
        return file.isInLocalFileSystem() && !file.isDirectory() && extension != null
                && (extension.toLowerCase(Locale.ROOT).equals("csv") || extension.toLowerCase(Locale.ROOT).equals("tsv"));
    }
    @Override public @NotNull FileEditor createEditor(@NotNull Project project, @NotNull VirtualFile file) {
        return new IrkutScientificEditor(project, file);
    }
    @Override public @NotNull String getEditorTypeId() { return "irkut-scientific-data"; }
    @Override public @NotNull FileEditorPolicy getPolicy() { return FileEditorPolicy.PLACE_AFTER_DEFAULT_EDITOR; }
}
