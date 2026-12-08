package org.irkut.idea.library;

import com.intellij.codeInsight.completion.InsertionContext;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiDocumentManager;
import org.irkut.idea.resolve.IrkutExtendedResolver;
import org.irkut.idea.resolve.IrkutProjectSymbols;
import org.irkut.idea.types.IrkutType;
import org.irkut.idea.types.IrkutExpressionSyntax;
import org.irkut.idea.types.IrkutTypeSystem;

public final class IrkutLibraryContext {
    public record Receiver(IrkutType type, boolean isStatic) {}
    private IrkutLibraryContext() {}
    public static Receiver receiver(PsiFile file, int memberOffset) {
        var span = IrkutExpressionSyntax.receiverBefore(file.getText(), memberOffset);
        if (span == null) return null;
        var visible = IrkutExtendedResolver.visible(file, span.start());
        var symbol = visible.get(span.text());
        var library = IrkutLibrary.find(span.text());
        if (library != null && ((symbol == null && library.imported(IrkutProjectSymbols.imports(file)))
                || (symbol instanceof PsiClass clazz && library.qualifiedName().equals(clazz.getQualifiedName()))))
            return new Receiver(new IrkutType(library.qualifiedName()), true);
        IrkutType type = IrkutTypeSystem.infer(file, span.text(), span.start());
        if (type == null) return null;
        var clazz = IrkutLibrary.find(type.name());
        if (clazz == null) return null;
        var shadow = visible.get(clazz.name());
        if (shadow != null && !(shadow instanceof PsiClass javaClass && clazz.qualifiedName().equals(javaClass.getQualifiedName()))) return null;
        return new Receiver(type, false);
    }
    public static boolean canImport(String text, int offset) {
        int line = text.lastIndexOf('\n', Math.max(-1, offset - 1)) + 1;
        String prefix = text.substring(line, offset).stripLeading();
        return !prefix.startsWith("подключить ") && !prefix.startsWith("модуль ");
    }
    public static int insertionOffset(String text) {
        int last = 0;
        boolean block = false;
        for (int start = 0; start < text.length();) {
            int eol = text.indexOf('\n', start);
            int end = eol < 0 ? text.length() : eol + 1;
            String line = text.substring(start, end).strip();
            if (block) {
                if (line.contains("###")) block = false;
            } else if (line.startsWith("###")) {
                block = line.indexOf("###", 3) < 0;
            } else if (line.startsWith("модуль ") || line.startsWith("подключить ")) {
                last = end;
            } else if (!line.isEmpty() && !line.startsWith("#")) break;
            start = end;
        }
        return last;
    }
    public static void insertImport(InsertionContext context, String qualifiedName) {
        var manager = PsiDocumentManager.getInstance(context.getProject());
        var document = context.getDocument();
        manager.commitDocument(document);
        insertImport(context.getFile(), document, qualifiedName);
    }

    public enum ImportResult { INSERTED, ALREADY_IMPORTED, CONFLICT, INVALID, READ_ONLY }

    public static boolean insertImport(PsiFile file, com.intellij.openapi.editor.Document document, String qualifiedName) {
        return insertImportDetailed(file, document, qualifiedName) == ImportResult.INSERTED;
    }

    public static ImportResult insertImportDetailed(PsiFile file, com.intellij.openapi.editor.Document document, String qualifiedName) {
        int dot = qualifiedName.lastIndexOf('.');
        if (dot <= 0 || dot == qualifiedName.length() - 1) return ImportResult.INVALID;
        if (!file.isWritable() || !document.isWritable()) return ImportResult.READ_ONLY;
        var manager = PsiDocumentManager.getInstance(file.getProject());
        manager.commitDocument(document);
        var imports = IrkutProjectSymbols.imports(file);
        if (imports.contains(qualifiedName) || imports.contains(qualifiedName.substring(0, dot) + ".*")) return ImportResult.ALREADY_IMPORTED;
        String name = qualifiedName.substring(dot + 1);
        if (imports.stream().anyMatch(value -> value.endsWith("." + name) && !value.equals(qualifiedName))) return ImportResult.CONFLICT;
        String text = document.getText();
        int offset = insertionOffset(text);
        String lead = offset > 0 && text.charAt(offset - 1) != '\n' ? "\n" : "";
        document.insertString(offset, lead + "подключить " + qualifiedName + "\n");
        manager.commitDocument(document);
        return ImportResult.INSERTED;
    }
}
