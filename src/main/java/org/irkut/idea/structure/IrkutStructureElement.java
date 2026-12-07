package org.irkut.idea.structure;

import com.intellij.ide.structureView.StructureViewTreeElement;
import com.intellij.ide.projectView.PresentationData;
import com.intellij.ide.util.treeView.smartTree.SortableTreeElement;
import com.intellij.ide.util.treeView.smartTree.TreeElement;
import com.intellij.navigation.ItemPresentation;
import com.intellij.pom.Navigatable;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.ui.IrkutIcons;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public final class IrkutStructureElement implements StructureViewTreeElement, SortableTreeElement {
    private final PsiElement element;

    public IrkutStructureElement(@NotNull PsiElement element) {
        this.element = element;
    }

    @Override
    public @NotNull Object getValue() {
        return element;
    }

    @Override
    public void navigate(boolean requestFocus) {
        if (element instanceof Navigatable navigatable && navigatable.canNavigate()) {
            navigatable.navigate(requestFocus);
        }
    }

    @Override
    public boolean canNavigate() {
        return element instanceof Navigatable navigatable && navigatable.canNavigate();
    }

    @Override
    public boolean canNavigateToSource() {
        return element instanceof Navigatable navigatable && navigatable.canNavigateToSource();
    }

    @Override
    public @NotNull String getAlphaSortKey() {
        return element instanceof IrkutDeclarationPsi declaration && declaration.getName() != null
                ? declaration.getName() : element instanceof PsiFile file ? file.getName() : "";
    }

    @Override
    public @NotNull ItemPresentation getPresentation() {
        String name = getAlphaSortKey();
        String kind = element instanceof IrkutDeclarationPsi declaration
                ? kindName(declaration.getNode().getElementType()) : null;
        return new PresentationData(name, kind, IrkutIcons.FILE, null);
    }

    @Override
    public TreeElement @NotNull [] getChildren() {
        PsiElement container = element;
        if (element instanceof IrkutDeclarationPsi declaration) {
            if (!isContainer(declaration)) return new TreeElement[0];
            for (PsiElement child : declaration.getChildren()) {
                if (child.getNode().getElementType() == IrkutElementTypes.BLOCK) {
                    container = child;
                    break;
                }
            }
            if (container == element) return new TreeElement[0];
        }
        List<TreeElement> elements = new ArrayList<>();
        for (PsiElement child : container.getChildren()) {
            if (child instanceof IrkutDeclarationPsi declaration && visibleInStructure(declaration)) {
                elements.add(new IrkutStructureElement(declaration));
            }
        }
        return elements.toArray(new TreeElement[0]);
    }

    public static boolean isContainer(@NotNull IrkutDeclarationPsi declaration) {
        IElementType type = declaration.getNode().getElementType();
        return type == IrkutElementTypes.CLASS || type == IrkutElementTypes.INTERFACE;
    }

    private static boolean visibleInStructure(@NotNull IrkutDeclarationPsi declaration) {
        IElementType type = declaration.getNode().getElementType();
        return type == IrkutElementTypes.CLASS || type == IrkutElementTypes.INTERFACE
                || type == IrkutElementTypes.FUNCTION || type == IrkutElementTypes.PROPERTY
                || type == IrkutElementTypes.VARIABLE;
    }

    private static String kindName(IElementType kind) {
        if (kind == IrkutElementTypes.CLASS) return "класс";
        if (kind == IrkutElementTypes.INTERFACE) return "интерфейс";
        if (kind == IrkutElementTypes.FUNCTION) return "функция";
        if (kind == IrkutElementTypes.PROPERTY) return "свойство";
        return "переменная";
    }
}
