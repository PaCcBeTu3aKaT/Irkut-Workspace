package org.irkut.idea.psi;

import com.intellij.psi.tree.IElementType;
import org.irkut.idea.lang.IrkutLanguage;
import org.jetbrains.annotations.NotNull;

public final class IrkutElementTypes {
    public static final IElementType MODULE = new Node("MODULE_DECLARATION");
    public static final IElementType IMPORT = new Node("IMPORT_DECLARATION");
    public static final IElementType ANNOTATION = new Node("ANNOTATION");
    public static final IElementType CLASS = new Node("CLASS_DECLARATION");
    public static final IElementType INTERFACE = new Node("INTERFACE_DECLARATION");
    public static final IElementType FUNCTION = new Node("FUNCTION_DECLARATION");
    public static final IElementType CONSTRUCTOR = new Node("CONSTRUCTOR_DECLARATION");
    public static final IElementType PROPERTY = new Node("PROPERTY_DECLARATION");
    public static final IElementType VARIABLE = new Node("VARIABLE_DECLARATION");
    public static final IElementType BLOCK = new Node("BLOCK");
    public static final IElementType PARAMETERS = new Node("PARAMETER_LIST");
    public static final IElementType PARAMETER = new Node("PARAMETER_DECLARATION");
    public static final IElementType GROUP = new Node("GROUP");
    public static final IElementType STATEMENT = new Node("STATEMENT");

    private IrkutElementTypes() {
    }

    private static final class Node extends IElementType {
        private Node(@NotNull String name) {
            super(name, IrkutLanguage.INSTANCE);
        }
    }
}
