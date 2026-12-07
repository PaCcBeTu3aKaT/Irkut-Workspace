package org.irkut.idea.diagnostics;

import org.irkut.idea.ui.IrkutBundle;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.psi.*;
import com.intellij.psi.util.PsiTreeUtil;
import org.irkut.idea.codeInsight.IrkutSignatures;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.psi.*;
import org.irkut.idea.resolve.*;
import org.irkut.idea.types.*;
import org.irkut.idea.types.IrkutExpressionSyntax.Token;
import java.util.*;

public final class IrkutLocalDiagnostics {
    public record Edit(String label, int start, int end, String replacement) {}
    public record Problem(String code, String message, int start, int end, Edit edit) {}
    private IrkutLocalDiagnostics() {}

    public static List<Problem> inspect(PsiElement element) {
        if (!(element.getContainingFile() instanceof IrkutFile file) || element.getNode() == null
                || element.getTextLength() == 0 || element.getTextLength() > 10000
                || file.getTextLength() > 200000) return List.of();
        var kind = element.getNode().getElementType();
        if (kind != IrkutElementTypes.VARIABLE && kind != IrkutElementTypes.PROPERTY
                && kind != IrkutElementTypes.IMPORT && kind != IrkutElementTypes.STATEMENT
                && kind != IrkutElementTypes.GROUP) return List.of();
        if (PsiTreeUtil.findChildOfType(element, PsiErrorElement.class) != null) return List.of();
        ProgressManager.checkCanceled();
        var out = new ArrayList<Problem>();
        String text = element.getText();
        int base = element.getTextRange().getStartOffset();
        var ts = IrkutExpressionSyntax.tokens(text);
        if (kind == IrkutElementTypes.IMPORT) {
            String imported = IrkutImportSyntax.imported(text);
            if (imported != null && element.getParent() == file) {
                for (PsiElement previous : file.getChildren()) {
                    if (previous == element) break;
                    if (previous.getNode() != null && previous.getNode().getElementType() == IrkutElementTypes.IMPORT
                            && imported.equals(IrkutImportSyntax.imported(previous.getText()))) {
                        out.add(new Problem("IRK-IDE-IMPORT", IrkutBundle.message("diag.duplicate") + imported, base, base + text.length(),
                                new Edit(IrkutBundle.message("diag.remove"), base, base + text.length(), "")));
                        break;
                    }
                }
            }
            return out;
        }
        if (element instanceof IrkutDeclarationPsi d) {
            var id = d.getNameIdentifier();
            if (id == null) return out;
            int nameEnd = id.getTextRange().getEndOffset() - base;
            int eq = firstEquals(ts, nameEnd);
            if (eq >= 0) {
                String typeText = text.substring(nameEnd, ts.get(eq).start()).strip();
                if (typeText.startsWith(":")) typeText = typeText.substring(1).strip();
                typeText = typeText.replaceFirst("\\s+(пусть|перем)$", "");
                var expected = IrkutTypeSystem.parseType(typeText);
                checkValue(file, ts, eq + 1, end(ts), base, expected, out);
            }
            if (kind == IrkutElementTypes.VARIABLE && file.getTextLength() <= 30000 && local(d) && nameOnlyOnce(file.getText(), id.getText())) {
                out.add(new Problem("IRK-IDE-UNUSED", IrkutBundle.message("diag.unused"), id.getTextOffset(), id.getTextRange().getEndOffset(), null));
            }
        }
        if (kind == IrkutElementTypes.STATEMENT && ts.size() >= 3 && ts.getFirst().kind() == IrkutTokenTypes.IDENTIFIER
                && ts.get(1).text().equals("=")) {
            var target = IrkutExtendedResolver.resolve(file, ts.getFirst().text(), base + ts.getFirst().start());
            if (target instanceof IrkutDeclarationPsi d && d.getNode().getElementType() == IrkutElementTypes.VARIABLE) {
                checkValue(file, ts, 2, end(ts), base, IrkutTypeSystem.declarationType(d), out);
            }
        }
        if (kind == IrkutElementTypes.GROUP) inspectCall(element, file, ts, base, out);
        if (ts.stream().anyMatch(t -> t.text().equals("{") || t.text().equals("}"))) return List.copyOf(out);
        if (kind == IrkutElementTypes.STATEMENT || kind == IrkutElementTypes.VARIABLE) {
            inspectSimpleMember(file, ts, base, out);
        }
        if (kind != IrkutElementTypes.GROUP) out.addAll(nullableCalls(file, ts, base));
        return List.copyOf(out);
    }

    public static Problem nullableAt(PsiElement element, int caret) {
        if (!(element.getContainingFile() instanceof IrkutFile file) || element.getNode() == null
                || element.getTextLength() > 10000 || file.getTextLength() > 200000) return null;
        var kind = element.getNode().getElementType();
        if (kind != IrkutElementTypes.VARIABLE && kind != IrkutElementTypes.PROPERTY
                && kind != IrkutElementTypes.STATEMENT) return null;
        var tokens = IrkutExpressionSyntax.tokens(element.getText());
        if (tokens.stream().anyMatch(t -> t.text().equals("{") || t.text().equals("}"))) return null;
        int base = element.getTextRange().getStartOffset();
        for (var problem : nullableCalls(file, tokens, base)) {
            if (caret >= problem.start() && caret <= problem.end()) return problem;
        }
        return null;
    }

    private static List<Problem> nullableCalls(PsiFile file, List<Token> ts, int base) {
        var out = new ArrayList<Problem>();
        for (int i = 1; i + 1 < ts.size(); i++) {
            Token dot = ts.get(i);
            if (!dot.text().equals(".") || !ts.get(i-1).text().equals(")") || !IrkutExpressionSyntax.name(ts.get(i+1))) continue;
            var receiver = IrkutExpressionSyntax.receiverBefore(file.getText(), base + ts.get(i+1).start());
            if (receiver == null) continue;
            var call = IrkutExpressionSyntax.tokens(receiver.text());
            if (call.size() < 3 || call.getFirst().kind() != IrkutTokenTypes.IDENTIFIER
                    || !call.get(1).text().equals("(") || !call.getLast().text().equals(")")) continue;
            int nesting = 0;
            boolean direct = true;
            for (int j = 1; j < call.size(); j++) {
                String t = call.get(j).text();
                if (t.equals("(")) nesting++;
                else if (t.equals(")")) nesting--;
                if (nesting == 0 && j != call.size() - 1) { direct = false; break; }
            }
            if (!direct || nesting != 0) continue;
            var type = IrkutTypeSystem.infer(file, receiver.text(), receiver.start());
            if (type != null && type.nullable() && !type.name().equals("пусто")) {
                int start = base + dot.start();
                out.add(new Problem("IRK-IDE-NULL", IrkutBundle.message("diag.nullable") + type, start, base + ts.get(i+1).end(),
                        new Edit(IrkutBundle.message("diag.safe"), start, start + 1, "?.")));
            }
        }
        return out;
    }

    private static int firstEquals(List<Token> ts, int nameEnd) {
        for (int i = 0; i < ts.size(); i++) if (ts.get(i).start() >= nameEnd && ts.get(i).text().equals("=")) return i;
        return -1;
    }
    private static int end(List<Token> ts) { return !ts.isEmpty() && ts.getLast().text().equals(";") ? ts.size()-1 : ts.size(); }
    private static IrkutType literal(List<Token> ts, int a, int b, PsiFile file, int base) {
        if (a >= b || b-a > 2) return null;
        Token first = ts.get(a), last = ts.get(b-1);
        if (b-a == 2 && !(first.text().equals("-") && last.kind() == IrkutTokenTypes.NUMBER)) return null;
        if (last.kind() != IrkutTokenTypes.NUMBER && last.kind() != IrkutTokenTypes.STRING
                && last.kind() != IrkutTokenTypes.CHARACTER && last.kind() != IrkutTokenTypes.LITERAL) return null;
        int start = base + first.start(), end = base + last.end();
        return IrkutTypeSystem.infer(file, file.getText().substring(start, end), start);
    }
    private static void checkValue(PsiFile file, List<Token> ts, int a, int b, int base, IrkutType expected, List<Problem> out) {
        IrkutType actual = literal(ts, a, b, file, base);
        if (!IrkutTypeCompatibility.definitelyIncompatible(actual, expected)) return;
        out.add(new Problem("IRK-IDE-TYPE", IrkutBundle.message("diag.type") + actual + IrkutBundle.message("diag.expected") + expected,
                base + ts.get(a).start(), base + ts.get(b-1).end(), null));
    }
    private static boolean local(IrkutDeclarationPsi d) {
        for (PsiElement p = d.getParent(); p != null && !(p instanceof PsiFile); p = p.getParent()) {
            if (p.getNode() == null) continue;
            var k = p.getNode().getElementType();
            if (k == IrkutElementTypes.FUNCTION || k == IrkutElementTypes.CONSTRUCTOR) return true;
            if (k == IrkutElementTypes.CLASS || k == IrkutElementTypes.INTERFACE) return false;
        }
        return false;
    }
    private static boolean nameOnlyOnce(String text, String name) {
        if (name.length() < 2 || !java.text.Normalizer.isNormalized(text, java.text.Normalizer.Form.NFC)) return false;
        int first = text.indexOf(name);
        return first >= 0 && text.indexOf(name, first + name.length()) < 0;
    }
    private static void inspectSimpleMember(PsiFile file, List<Token> ts, int base, List<Problem> out) {
        for (int i = 1; i + 1 < ts.size(); i++) {
            Token r = ts.get(i-1), dot = ts.get(i), name = ts.get(i+1);
            if (r.kind() != IrkutTokenTypes.IDENTIFIER || name.kind() != IrkutTokenTypes.IDENTIFIER
                    || !(dot.text().equals(".") || dot.text().equals("?."))) continue;
            if (i > 1 && Set.of(".", "?.", "новый", "::").contains(ts.get(i-2).text())) continue;
            var receiver = IrkutExpressionSyntax.receiverBefore(file.getText(), base + name.start());
            if (receiver == null || !receiver.text().equals(r.text())) continue;
            var variable = IrkutExtendedResolver.resolve(file, r.text(), base + r.start());
            if (!(variable instanceof IrkutDeclarationPsi d) || d.getNode().getElementType() != IrkutElementTypes.VARIABLE) continue;
            var type = IrkutTypeSystem.declarationType(d);
            if (type == null || !type.arguments().isEmpty()) continue;
            var target = IrkutExtendedResolver.visible(file, base + r.start()).get(type.name());
            if (!(target instanceof IrkutDeclarationPsi c) || c.getContainingFile() != file
                    || c.getNode().getElementType() != IrkutElementTypes.CLASS) continue;
            String header = c.getText().split("\\{", 2)[0];
            if (!header.stripLeading().startsWith("класс ") || header.contains("наследует") || header.contains("реализует") || header.contains("<")) continue;
            if (!IrkutExtendedResolver.members(file, r.text(), base + name.start()).containsKey(name.text())
                    && !org.irkut.idea.smartinput.IrkutSmartInputResolver.hasCorrection(file, base + name.start()))
                out.add(new Problem("IRK-IDE-MEMBER", IrkutBundle.message("diag.member") + name.text() + IrkutBundle.message("diag.member.type") + type,
                        base + name.start(), base + name.end(), null));
        }
    }
    private static void inspectCall(PsiElement element, PsiFile file, List<Token> ts, int base, List<Problem> out) {
        if (ts.size() < 2 || !ts.getFirst().text().equals("(") || !ts.getLast().text().equals(")")) return;
        PsiElement parent = element.getParent();
        if (parent == null || parent.getNode() == null || parent.getNode().getElementType() != IrkutElementTypes.STATEMENT) return;
        String prefix = parent.getText().substring(0, base - parent.getTextRange().getStartOffset()).strip();
        if (!prefix.matches("[\\p{L}_][\\p{L}\\p{N}_]*")) return;
        if (prefix.equals("вывести") && parent.getParent() == file && IrkutProjectSymbols.imports(file).isEmpty()
                && ts.size() == 3 && ts.get(1).kind() == IrkutTokenTypes.IDENTIFIER) {
            Token t = ts.get(1);
            if (IrkutExtendedResolver.overloads(file, t.text(), base + t.start()).isEmpty()
                    && !org.irkut.idea.smartinput.IrkutSmartInputResolver.hasCorrection(file, base + t.start()))
                out.add(new Problem("IRK-IDE-SYMBOL", IrkutBundle.message("diag.symbol") + t.text() + "»", base + t.start(), base + t.end(), null));
        }
        if (org.irkut.idea.lexer.IrkutLexer.BUILTINS.contains(prefix) || org.irkut.idea.lexer.IrkutLexer.KEYWORDS.contains(prefix)
                || org.irkut.idea.lexer.IrkutLexer.TYPES.contains(prefix)) return;
        int nameOffset = parent.getTextRange().getStartOffset() + parent.getText().indexOf(prefix);
        var candidates = IrkutExtendedResolver.overloads(file, prefix, nameOffset);
        if (candidates.isEmpty()) {
            if (parent.getParent() == file && IrkutProjectSymbols.imports(file).isEmpty()
                    && !org.irkut.idea.smartinput.IrkutSmartInputResolver.hasCorrection(file, nameOffset))
                out.add(new Problem("IRK-IDE-SYMBOL", IrkutBundle.message("diag.function") + prefix + "»", base, base + element.getTextLength(), null));
            return;
        }
        if (candidates.stream().anyMatch(c -> !(c instanceof IrkutDeclarationPsi) || !IrkutSignatures.isCallable(c))) return;
        List<int[]> args = new ArrayList<>();
        int a = 1;
        for (int i = 1; i < ts.size(); i++) if (ts.get(i).text().equals(",") || i == ts.size()-1) {
            if (i == a) { if (i != 1) return; } else args.add(new int[]{a, i});
            a = i+1;
        }
        if (args.stream().anyMatch(r -> literal(ts, r[0], r[1], file, base) == null)) return;
        boolean viable = false;
        for (PsiElement c : candidates) {
            if (!IrkutSignatures.acceptsArity(c, args.size())) continue;
            List<String> params = IrkutSignatures.parameters(c);
            boolean incompatible = false;
            for (int i = 0; i < args.size(); i++) {
                var pt = IrkutExpressionSyntax.tokens(params.get(i));
                if (pt.size() < 2) continue;
                int from = pt.get(1).text().equals(":") ? 2 : 1;
                if (from >= pt.size()) continue;
                String type = params.get(i).substring(pt.get(from).start()).split("=", 2)[0].strip();
                int[] r = args.get(i);
                if (IrkutTypeCompatibility.definitelyIncompatible(literal(ts,r[0],r[1],file,base), IrkutTypeSystem.parseType(type))) incompatible = true;
            }
            if (!incompatible) { viable = true; break; }
        }
        if (!viable) out.add(new Problem("IRK-IDE-CALL", IrkutBundle.message("diag.overload"), base, base + element.getTextLength(), null));
    }
}
