package org.irkut.idea.codeInsight;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.lang.documentation.AbstractDocumentationProvider;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiReference;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.resolve.IrkutProjectSymbols;
import org.irkut.idea.library.IrkutLibrary;
import org.irkut.idea.library.IrkutLibraryContext;
import org.jetbrains.annotations.Nullable;

public final class IrkutDocumentationProvider extends AbstractDocumentationProvider {
    @Override
    public @Nullable PsiElement getCustomDocumentationElement(com.intellij.openapi.editor.Editor editor,
            com.intellij.psi.PsiFile file, @Nullable PsiElement contextElement, int targetOffset) {
        if (contextElement == null) return null;
        if (contextElement.getNode() != null &&
                (contextElement.getNode().getElementType() == IrkutTokenTypes.BUILTIN
                || contextElement.getNode().getElementType() == IrkutTokenTypes.TYPE)) return contextElement;
        PsiReference reference = file.findReferenceAt(targetOffset);
        if (reference != null && reference.resolve() != null) return reference.resolve();
        if (libraryDoc(contextElement) != null) return contextElement;
        for (PsiElement element = contextElement; element != null && element != file; element = element.getParent()) {
            if (element instanceof IrkutDeclarationPsi) return element;
        }
        return null;
    }

    @Override
    public @Nullable String getQuickNavigateInfo(PsiElement element, PsiElement originalElement) {
        if (element instanceof IrkutDeclarationPsi declaration) return declaration.getText().split("\\R", 2)[0].trim();
        if (element instanceof PsiMethod method) return method.getName() + method.getParameterList().getText();
        return null;
    }

    @Override
    public @Nullable String generateDoc(PsiElement element, PsiElement originalElement) {
        if (element.getNode() != null && element.getNode().getElementType() == IrkutTokenTypes.BUILTIN
                && "вывести".equals(element.getText())) {
            return "<div class='definition'><pre>вывести(значения..., конец = \"\\n\")</pre></div>"
                    + "<div class='content'>" + IrkutBundle.message("doc.print") + "</div>";
        }
        if (element.getNode() != null && element.getNode().getElementType() == IrkutTokenTypes.TYPE) {
            return "<div class='definition'><pre>" + esc(element.getText()) + "</pre></div>"
                    + "<div class='content'>" + switch (element.getText()) {
                case "байт" -> IrkutBundle.message("doc.byte");
                case "целое16" -> IrkutBundle.message("doc.short");
                case "символ" -> IrkutBundle.message("doc.char");
                case "целое32" -> IrkutBundle.message("doc.int");
                case "целое64" -> IrkutBundle.message("doc.long");
                case "дробное32" -> IrkutBundle.message("doc.float");
                case "дробное64" -> IrkutBundle.message("doc.double");
                default -> IrkutBundle.message("doc.builtin");
            } + "</div>";
        }
        if (element instanceof PsiMethod method) {
            return "<div class='definition'><pre>" + esc(IrkutSignatures.text(method)) +
                    "</pre></div><div class='content'>" + IrkutBundle.message("doc.java") +
                    esc(method.getContainingClass() == null ? "" : method.getContainingClass().getQualifiedName()) + "</div>";
        }
        if (!(element instanceof IrkutDeclarationPsi declaration)) return libraryDoc(element);
        IElementType type = declaration.getNode().getElementType();
        String kind = type == IrkutElementTypes.FUNCTION ? IrkutBundle.message("doc.function") :
                type == IrkutElementTypes.CLASS ? IrkutBundle.message("doc.class") :
                type == IrkutElementTypes.INTERFACE ? IrkutBundle.message("doc.interface") :
                type == IrkutElementTypes.PARAMETER ? IrkutBundle.message("doc.parameter") :
                type == IrkutElementTypes.PROPERTY ? IrkutBundle.message("doc.property") : IrkutBundle.message("doc.variable");
        String signature;
        if (type == IrkutElementTypes.FUNCTION) {
            String full = declaration.getText();
            int brace = full.indexOf('{');
            signature = brace < 0 ? full : full.substring(0, brace);
        } else {
            signature = declaration.getText().split("\\R", 2)[0];
        }
        String module = declaration.getContainingFile() == null ? "" : IrkutProjectSymbols.module(declaration.getContainingFile());
        return "<div class='definition'><pre>" + esc(signature.strip()) + "</pre></div>"
                + "<div class='content'>" + esc(kind) + (module.isEmpty() ? "" : IrkutBundle.message("doc.module") + esc(module)) + "</div>";
    }

    private static @Nullable String libraryDoc(PsiElement element) {
        if (element.getNode() == null || element.getNode().getElementType() != IrkutTokenTypes.IDENTIFIER) return null;
        var file = element.getContainingFile();
        if (file == null) return null;
        int offset = element.getTextRange().getStartOffset();
        var receiver = IrkutLibraryContext.receiver(file, offset);
        if (receiver != null) {
            var members = IrkutLibrary.members(receiver.type(), receiver.isStatic()).stream()
                    .filter(m -> m.name().equals(element.getText())).map(IrkutLibrary.Member::signature).toList();
            if (!members.isEmpty()) return "<div class='definition'><pre>" + esc(String.join("\n", members))
                    + "</pre></div><div class='content'>" + IrkutBundle.message("doc.library") + "</div>";
        }
        var library = IrkutLibrary.find(element.getText());
        if (library == null || !library.imported(IrkutProjectSymbols.imports(file))) return null;
        return "<div class='definition'><pre>" + esc(library.qualifiedName()) + "</pre></div>"
                + "<div class='content'>" + IrkutBundle.message("doc.library") + "</div>";
    }

    private static String esc(String value) { return StringUtil.escapeXmlEntities(value == null ? "" : value); }
}
