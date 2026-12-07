package org.irkut.idea.templates;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.ide.actions.CreateFileFromTemplateAction;
import com.intellij.ide.actions.CreateFileFromTemplateDialog;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiDirectory;
import org.irkut.idea.ui.IrkutIcons;
import org.jetbrains.annotations.NotNull;

public final class IrkutNewFileAction extends CreateFileFromTemplateAction {
    public IrkutNewFileAction() {
        super(IrkutBundle.message("file.new"), IrkutBundle.message("file.new.description"), IrkutIcons.FILE);
    }

    @Override
    protected void buildDialog(@NotNull Project project, @NotNull PsiDirectory directory,
                               @NotNull CreateFileFromTemplateDialog.Builder builder) {
        builder.setTitle(IrkutBundle.message("file.new.title"))
                .addKind(IrkutBundle.message("file.new"), IrkutIcons.FILE, "Irkut File")
                .addKind(IrkutBundle.message("file.class"), IrkutIcons.FILE, "Irkut Class")
                .addKind(IrkutBundle.message("file.interface"), IrkutIcons.FILE, "Irkut Interface")
                .addKind(IrkutBundle.message("file.test"), IrkutIcons.FILE, "Irkut Test");
    }

    @Override
    protected @NotNull String getActionName(@NotNull PsiDirectory directory,
                                            @NotNull String newName, @NotNull String templateName) {
        return IrkutBundle.message("file.create") + newName;
    }
}
