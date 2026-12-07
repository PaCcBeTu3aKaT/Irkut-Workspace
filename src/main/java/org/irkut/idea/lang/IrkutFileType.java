package org.irkut.idea.lang;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.openapi.fileTypes.LanguageFileType;
import org.irkut.idea.ui.IrkutIcons;
import org.jetbrains.annotations.NotNull;

import javax.swing.Icon;

public final class IrkutFileType extends LanguageFileType {
    public static final IrkutFileType INSTANCE = new IrkutFileType();

    private IrkutFileType() {
        super(IrkutLanguage.INSTANCE);
    }

    @Override
    public @NotNull String getName() {
        return "Irkut";
    }

    @Override
    public @NotNull String getDescription() {
        return IrkutBundle.message("file.description");
    }

    @Override
    public @NotNull String getDefaultExtension() {
        return "irk";
    }

    @Override
    public Icon getIcon() {
        return IrkutIcons.FILE;
    }
}
