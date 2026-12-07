package org.irkut.idea.parser;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.lang.ASTNode;
import com.intellij.lang.PsiBuilder;
import com.intellij.lang.PsiParser;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.psi.IrkutElementTypes;
import org.jetbrains.annotations.NotNull;

public final class IrkutParser implements PsiParser {
    private static final int MAX_NESTING = 256;

    @Override
    public @NotNull ASTNode parse(@NotNull IElementType root, @NotNull PsiBuilder builder) {
        PsiBuilder.Marker file = builder.mark();
        parseItems(builder, false, 0);
        file.done(root);
        return builder.getTreeBuilt();
    }

    private void parseItems(PsiBuilder builder, boolean block, int depth) {
        while (!builder.eof()) {
            if (is(builder, "}")) {
                if (block) return;
                builder.error(IrkutBundle.message("parser.extra"));
                builder.advanceLexer();
                continue;
            }
            if (is(builder, ";")) {
                builder.advanceLexer();
                continue;
            }
            if (is(builder, "@")) {
                annotation(builder, depth);
                continue;
            }
            PsiBuilder.Marker item = builder.mark();
            while (builder.getTokenType() == IrkutTokenTypes.MODIFIER) {
                builder.advanceLexer();
            }
            if (is(builder, "модуль")) {
                simpleDeclaration(builder, item, IrkutElementTypes.MODULE, depth);
            } else if (is(builder, "подключить")) {
                simpleDeclaration(builder, item, IrkutElementTypes.IMPORT, depth);
            } else if (is(builder, "класс") || is(builder, "перечисление") || is(builder, "интерфейс")) {
                IElementType kind = is(builder, "интерфейс") ? IrkutElementTypes.INTERFACE : IrkutElementTypes.CLASS;
                namedDeclaration(builder, item, kind, depth);
            } else if (is(builder, "функция") || is(builder, "создать")) {
                IElementType kind = is(builder, "функция") ? IrkutElementTypes.FUNCTION : IrkutElementTypes.CONSTRUCTOR;
                namedDeclaration(builder, item, kind, depth);
            } else if (is(builder, "свойство")) {
                namedDeclaration(builder, item, IrkutElementTypes.PROPERTY, depth);
            } else if (is(builder, "пусть") || is(builder, "перем")) {
                simpleDeclaration(builder, item, IrkutElementTypes.VARIABLE, depth);
            } else {
                rest(builder, depth, true);
                item.done(IrkutElementTypes.STATEMENT);
            }
        }
    }

    private void namedDeclaration(PsiBuilder builder, PsiBuilder.Marker item, IElementType kind, int depth) {
        builder.advanceLexer();
        if (kind != IrkutElementTypes.CONSTRUCTOR && builder.getTokenType() == IrkutTokenTypes.IDENTIFIER) {
            builder.advanceLexer();
        }
        int lastEnd = -1;
        boolean parsedParameters = false;
        while (!builder.eof() && !is(builder, "}") && !is(builder, ";")) {
            if (lastEnd >= 0 && hasLineBreak(builder, lastEnd)) {
                if (kind == IrkutElementTypes.PROPERTY && !is(builder, "{")) break;
                if (isDeclarationStart(builder) || (kind == IrkutElementTypes.FUNCTION && parsedParameters
                        && !is(builder, "{") && !is(builder, "=") && !is(builder, "=>") && !is(builder, "->"))) break;
            }
            if (is(builder, "{")) {
                block(builder, depth + 1);
                break;
            }
            if (is(builder, "(")) {
                if (!parsedParameters && (kind == IrkutElementTypes.FUNCTION || kind == IrkutElementTypes.CONSTRUCTOR)) {
                    parameters(builder, depth + 1);
                    parsedParameters = true;
                } else delimited(builder, "(", ")", IrkutElementTypes.GROUP, depth + 1);
                lastEnd = previousEnd(builder);
                continue;
            }
            if (is(builder, "[")) {
                delimited(builder, "[", "]", IrkutElementTypes.GROUP, depth + 1);
                continue;
            }
            if ((kind == IrkutElementTypes.FUNCTION && (is(builder, "=") || is(builder, "->")))
                    || (kind == IrkutElementTypes.PROPERTY && is(builder, "=")) || is(builder, "=>")) {
                builder.advanceLexer();
                rest(builder, depth + 1, true);
                break;
            }
            lastEnd = builder.getCurrentOffset() + length(builder);
            builder.advanceLexer();
        }
        if (is(builder, ";")) builder.advanceLexer();
        item.done(kind);
    }

    private void simpleDeclaration(PsiBuilder builder, PsiBuilder.Marker item, IElementType kind, int depth) {
        if (builder.eof()) {
            item.done(kind);
            return;
        }
        builder.advanceLexer();
        rest(builder, depth, true);
        item.done(kind);
    }

    private void annotation(PsiBuilder builder, int depth) {
        PsiBuilder.Marker marker = builder.mark();
        builder.advanceLexer();
        while (!builder.eof() && (builder.getTokenType() == IrkutTokenTypes.IDENTIFIER || is(builder, "."))) {
            builder.advanceLexer();
        }
        if (is(builder, "(")) delimited(builder, "(", ")", IrkutElementTypes.GROUP, depth + 1);
        marker.done(IrkutElementTypes.ANNOTATION);
    }

    private void block(PsiBuilder builder, int depth) {
        if (depth > MAX_NESTING) {
            builder.error(IrkutBundle.message("parser.depth"));
            builder.advanceLexer();
            return;
        }
        PsiBuilder.Marker marker = builder.mark();
        builder.advanceLexer();
        parseItems(builder, true, depth);
        if (is(builder, "}")) builder.advanceLexer();
        else builder.error(IrkutBundle.message("parser.closing") + "}");
        marker.done(IrkutElementTypes.BLOCK);
    }

    private void parameters(PsiBuilder builder, int depth) {
        if (depth > MAX_NESTING) {
            builder.error(IrkutBundle.message("parser.depth"));
            builder.advanceLexer();
            return;
        }
        PsiBuilder.Marker list = builder.mark();
        builder.advanceLexer();
        while (!builder.eof() && !is(builder, ")") && !is(builder, "}")) {
            if (is(builder, ",")) {
                builder.advanceLexer();
                continue;
            }
            PsiBuilder.Marker parameter = builder.mark();
            int start = builder.getCurrentOffset();
            int genericDepth = 0;
            while (!builder.eof() && !is(builder, ")") && !is(builder, "}")
                    && (genericDepth > 0 || !is(builder, ","))) {
                if (is(builder, "<")) genericDepth++;
                else if (is(builder, ">") && genericDepth > 0) genericDepth--;
                if (is(builder, "(")) delimited(builder, "(", ")", IrkutElementTypes.GROUP, depth + 1);
                else if (is(builder, "[")) delimited(builder, "[", "]", IrkutElementTypes.GROUP, depth + 1);
                else if (is(builder, "{")) block(builder, depth + 1);
                else builder.advanceLexer();
            }
            if (builder.getCurrentOffset() > start) parameter.done(IrkutElementTypes.PARAMETER);
            else parameter.drop();
        }
        if (is(builder, ")")) builder.advanceLexer();
        else builder.error(IrkutBundle.message("parser.closing") + ")");
        list.done(IrkutElementTypes.PARAMETERS);
    }

    private void delimited(PsiBuilder builder, String open, String close, IElementType type, int depth) {
        if (depth > MAX_NESTING) {
            builder.error(IrkutBundle.message("parser.depth"));
            builder.advanceLexer();
            return;
        }
        PsiBuilder.Marker marker = builder.mark();
        builder.advanceLexer();
        while (!builder.eof() && !is(builder, close) && !is(builder, "}")) {
            if (is(builder, "(")) delimited(builder, "(", ")", IrkutElementTypes.GROUP, depth + 1);
            else if (is(builder, "[")) delimited(builder, "[", "]", IrkutElementTypes.GROUP, depth + 1);
            else if (is(builder, "{")) block(builder, depth + 1);
            else builder.advanceLexer();
        }
        if (is(builder, close)) builder.advanceLexer();
        else builder.error(IrkutBundle.message("parser.closing") + close);
        marker.done(type);
    }

    private void rest(PsiBuilder builder, int depth, boolean stopAtLine) {
        int oldEnd = -1;
        while (!builder.eof() && !is(builder, "}")) {
            if (stopAtLine && oldEnd >= 0 && hasLineBreak(builder, oldEnd)) break;
            if (is(builder, ";")) {
                builder.advanceLexer();
                break;
            }
            if (is(builder, "{")) block(builder, depth + 1);
            else if (is(builder, "(")) delimited(builder, "(", ")", IrkutElementTypes.GROUP, depth + 1);
            else if (is(builder, "[")) delimited(builder, "[", "]", IrkutElementTypes.GROUP, depth + 1);
            else {
                oldEnd = builder.getCurrentOffset() + length(builder);
                builder.advanceLexer();
                continue;
            }
            oldEnd = previousEnd(builder);
        }
    }

    private int previousEnd(PsiBuilder builder) {
        int offset = builder.getCurrentOffset();
        CharSequence text = builder.getOriginalText();
        while (offset > 0 && Character.isWhitespace(text.charAt(offset - 1))) offset--;
        return offset;
    }

    private boolean hasLineBreak(PsiBuilder builder, int lastEnd) {
        CharSequence text = builder.getOriginalText();
        int position = builder.getCurrentOffset();
        for (int i = Math.min(lastEnd, position); i < position; i++) {
            if (text.charAt(i) == '\n' || text.charAt(i) == '\r') return true;
        }
        return false;
    }

    private int length(PsiBuilder builder) {
        String text = builder.getTokenText();
        return text == null ? 0 : text.length();
    }

    private boolean isDeclarationStart(PsiBuilder builder) {
        if (builder.getTokenType() == IrkutTokenTypes.MODIFIER) return true;
        if (is(builder, "@")) return true;
        return is(builder, "функция") || is(builder, "создать") || is(builder, "класс")
                || is(builder, "перечисление") || is(builder, "интерфейс") || is(builder, "свойство") || is(builder, "пусть")
                || is(builder, "перем") || is(builder, "модуль") || is(builder, "подключить");
    }

    private boolean is(PsiBuilder builder, String value) {
        return value.equals(builder.getTokenText());
    }
}
