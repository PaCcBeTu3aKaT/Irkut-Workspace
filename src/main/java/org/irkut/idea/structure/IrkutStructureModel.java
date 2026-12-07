package org.irkut.idea.structure;

import com.intellij.ide.structureView.StructureViewModel;
import com.intellij.ide.structureView.StructureViewModelBase;
import com.intellij.ide.util.treeView.smartTree.Sorter;
import com.intellij.openapi.editor.Editor;
import com.intellij.psi.PsiFile;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class IrkutStructureModel extends StructureViewModelBase implements StructureViewModel.ElementInfoProvider {
    public IrkutStructureModel(@NotNull PsiFile file, @Nullable Editor editor) {
        super(file, editor, new IrkutStructureElement(file));
    }

    @Override
    protected Class<?> @NotNull [] getSuitableClasses() {
        return new Class[]{IrkutDeclarationPsi.class};
    }

    @Override
    public Sorter @NotNull [] getSorters() {
        return new Sorter[]{Sorter.ALPHA_SORTER};
    }

    @Override
    public boolean isAlwaysShowsPlus(com.intellij.ide.structureView.StructureViewTreeElement element) {
        return false;
    }

    @Override
    public boolean isAlwaysLeaf(com.intellij.ide.structureView.StructureViewTreeElement element) {
        return !(element.getValue() instanceof IrkutDeclarationPsi declaration
                && IrkutStructureElement.isContainer(declaration));
    }
}
