package org.irkut.idea.color;

import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.util.Key;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.util.CachedValue;
import com.intellij.psi.util.CachedValueProvider;
import com.intellij.psi.util.CachedValuesManager;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.psi.IrkutFile;
import org.irkut.idea.resolve.IrkutJavaSymbols;
import org.irkut.idea.resolve.IrkutProjectSymbols;
import org.irkut.idea.resolve.IrkutScopeTable;
import org.irkut.idea.types.IrkutExpressionSyntax;
import org.irkut.idea.types.IrkutTypeSystem;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class IrkutColorResolver {
    private static final Set<String> NAMES = Set.of("Color", "valueOf", "web", "rgb", "color", "hsb", "setColor", "set");
    private static final int MAX_FILE = 200_000;
    private static final int MAX_CALL = 1024;
    private static final Key<CachedValue<List<IrkutExpressionSyntax.Token>>> TOKENS = Key.create("irkut.color.tokens");

    record Span(int start, int end) {}
    record Match(IrkutColorCodec.Value value, List<Span> spans, String original, int start, int end, int callEnd) {
        Match { spans = List.copyOf(spans); }
        String replacement(Color color) {
            var args = IrkutColorCodec.encode(value, color);
            if (args.equals(value.arguments())) return original;
            var text = new StringBuilder(original);
            if (args.size() > spans.size()) text.append(", ").append(args.getLast());
            for (int i = spans.size() - 1; i >= 0; i--) {
                var span = spans.get(i);
                text.replace(span.start - start, span.end - start, args.get(i));
            }
            return text.toString();
        }
    }

    static Match resolve(PsiElement element) {
        if (!element.isValid() || element.getFirstChild() != null || element.getNode() == null
                || element.getNode().getElementType() != IrkutTokenTypes.IDENTIFIER) return null;
        String name = element.getText();
        if (!NAMES.contains(name) || !(element.getContainingFile() instanceof IrkutFile file)
                || file.getTextLength() > MAX_FILE || DumbService.isDumb(file.getProject())) return null;
        int offset = element.getTextRange().getStartOffset();
        var tokens = CachedValuesManager.getManager(file.getProject()).getCachedValue(file, TOKENS,
                () -> CachedValueProvider.Result.create(List.copyOf(IrkutExpressionSyntax.tokens(file.getText())), file), false);
        int i = find(tokens, offset);
        if (i < 0 || !at(tokens, i+1, "(")) return null;
        var form = form(file, tokens, i);
        if (form == null) return null;
        return arguments(file, tokens, i+1, form);
    }

    private static IrkutColorRegistry.Form form(PsiFile file, List<IrkutExpressionSyntax.Token> ts, int i) {
        String name = ts.get(i).text();
        if (name.equals("Color")) {
            int start = qualifiedStart(ts, i);
            if (!at(ts,start-1,"новый")) return null;
            return IrkutColorRegistry.constructor(className(file, qualified(ts,start,i), ts.get(start).start()));
        }
        if (!at(ts,i-1,".") || i < 2 || !IrkutExpressionSyntax.name(ts.get(i-2))) return null;
        int end = i-2, start = qualifiedStart(ts,end);
        String receiver = qualified(ts,start,end);
        int offset = ts.get(start).start();
        if (at(ts,start-1,".") || at(ts,start-1,"?.")) return null;
        if (name.equals("setColor") || name.equals("set")) {
            if (start != end) return null;
            var declarations = IrkutScopeTable.of(file).lookup(receiver,offset);
            var declaration = declarations.size() == 1 ? declarations.getFirst() : null;
            if (declaration == null || IrkutProjectSymbols.isClass(declaration)) return null;
            var type = IrkutTypeSystem.declarationType(declaration);
            if (type == null || type.nullable() || !type.arguments().isEmpty()) return null;
            String owner = className(declaration.getContainingFile(),type.name(),declaration.getTextOffset());
            return IrkutColorRegistry.method(owner,name,true);
        }
        return IrkutColorRegistry.method(className(file,receiver,offset),name,false);
    }

    private static String className(PsiFile file, String name, int offset) {
        if (file == null) return null;
        if (name.contains(".")) {
            String root = name.substring(0,name.indexOf('.'));
            if (!IrkutScopeTable.of(file).lookup(root,offset).isEmpty() || IrkutProjectSymbols.accessible(file).containsKey(root)) return null;
            return IrkutColorRegistry.known(name) ? name : null;
        }
        if (!IrkutScopeTable.of(file).lookup(name,offset).isEmpty() || IrkutProjectSymbols.accessible(file).containsKey(name)) return null;
        var imports = IrkutProjectSymbols.imports(file);
        var explicit = imports.stream().filter(s -> s.endsWith("."+name)).distinct().toList();
        if (explicit.size() == 1) return IrkutColorRegistry.known(explicit.getFirst()) ? explicit.getFirst() : null;
        if (!explicit.isEmpty()) return null;
        PsiClass resolved = IrkutJavaSymbols.importedClasses(file.getProject(), imports).get(name);
        String owner = resolved == null ? null : resolved.getQualifiedName();
        return IrkutColorRegistry.known(owner) ? owner : null;
    }

    private static Match arguments(PsiFile file, List<IrkutExpressionSyntax.Token> ts, int open, IrkutColorRegistry.Form form) {
        var spans = new ArrayList<Span>();
        int start = open+1, depth = 0;
        int close = -1;
        for (int j = start; j < ts.size() && j < open+100; j++) {
            ProgressManager.checkCanceled();
            var token = ts.get(j);
            if (token.end()-ts.get(open).start() > MAX_CALL) return null;
            String t = token.text();
            if (t.equals("(")) { if (++depth > 12) return null; }
            else if (t.equals(")")) {
                if (depth > 0) { depth--; continue; }
                if (j == start) return null;
                spans.add(new Span(ts.get(start).start(),ts.get(j-1).end()));
                close = j;
                break;
            } else if (t.equals(",") && depth == 0) {
                if (j == start || spans.size() >= 4) return null;
                spans.add(new Span(ts.get(start).start(),ts.get(j-1).end()));
                start = j+1;
            }
        }
        if (close < 0 || spans.size() > 4) return null;
        String text = file.getText();
        int from = spans.getFirst().start, to = spans.getLast().end;
        var args = spans.stream().map(s -> text.substring(s.start,s.end)).toList();
        var value = IrkutColorCodec.decode(form,args);
        return value == null ? null : new Match(value,spans,text.substring(from,to),from,to,ts.get(close).end());
    }

    private static int qualifiedStart(List<IrkutExpressionSyntax.Token> ts,int end) {
        int start = end;
        while (start >= 2 && at(ts,start-1,".") && IrkutExpressionSyntax.name(ts.get(start-2))) start -= 2;
        return start;
    }
    private static String qualified(List<IrkutExpressionSyntax.Token> ts,int start,int end) {
        var b = new StringBuilder();
        for (int i=start;i<=end;i++) b.append(ts.get(i).text());
        return b.toString();
    }
    private static boolean at(List<IrkutExpressionSyntax.Token> ts,int i,String value) { return i>=0 && i<ts.size() && ts.get(i).text().equals(value); }
    private static int find(List<IrkutExpressionSyntax.Token> ts,int offset) {
        int lo=0, hi=ts.size()-1;
        while (lo<=hi) {
            int mid=(lo+hi)>>>1, start=ts.get(mid).start();
            if (start==offset) return mid;
            if (start<offset) lo=mid+1; else hi=mid-1;
        }
        return -1;
    }
}
