package org.irkut.idea.resolve;

import com.intellij.lang.ASTNode;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.util.CachedValueProvider;
import com.intellij.psi.util.CachedValuesManager;
import com.intellij.psi.util.PsiTreeUtil;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class IrkutScopeTable {
    private record Scope(PsiElement owner, TextRange range, int depth,
                         Map<String, List<IrkutDeclarationPsi>> symbols) {}

    private final PsiFile file;
    private final List<Scope> scopes;
    private final Map<PsiElement, Scope> byOwner;

    private IrkutScopeTable(PsiFile file) {
        this.file = file;
        Map<PsiElement, Scope> owners = new LinkedHashMap<>();
        for (IrkutDeclarationPsi declaration : PsiTreeUtil.findChildrenOfType(file, IrkutDeclarationPsi.class)) {
            ProgressManager.checkCanceled();
            String name = declaration.getName();
            if (name == null || name.isEmpty()) continue;
            PsiElement owner = scopeOf(declaration);
            Scope scope = owners.computeIfAbsent(owner, key -> new Scope(key, key.getTextRange(), depth(key), new LinkedHashMap<>()));
            scope.symbols().computeIfAbsent(name, key -> new ArrayList<>()).add(declaration);
        }
        for (Scope scope : owners.values()) {
            scope.symbols().replaceAll((name, declarations) -> declarations.stream()
                    .sorted(Comparator.comparingInt(IrkutDeclarationPsi::getTextOffset)).toList());
        }
        byOwner = Collections.unmodifiableMap(owners);
        scopes = owners.values().stream().sorted(Comparator.comparingInt(Scope::depth).reversed()).toList();
    }

    public static @NotNull IrkutScopeTable of(@NotNull PsiFile file) {
        return CachedValuesManager.getCachedValue(file, () ->
                CachedValueProvider.Result.create(new IrkutScopeTable(file), file));
    }

    public @NotNull Map<String, List<IrkutDeclarationPsi>> visibleGroups(int offset) {
        Map<String, List<IrkutDeclarationPsi>> result = new LinkedHashMap<>();
        boolean fileVariables = fileVariablesVisible(offset);
        for (Scope scope : scopes) {
            ProgressManager.checkCanceled();
            if (!contains(scope, offset)) continue;
            scope.symbols().forEach((name, declarations) -> {
                if (result.containsKey(name)) return;
                List<IrkutDeclarationPsi> visible = visibleInScope(scope, declarations, offset, fileVariables);
                if (!visible.isEmpty()) result.put(name, visible);
            });
        }
        return Collections.unmodifiableMap(result);
    }

    public @NotNull List<IrkutDeclarationPsi> lookup(@NotNull String name, int offset) {
        boolean fileVariables = fileVariablesVisible(offset);
        for (Scope scope : scopes) {
            ProgressManager.checkCanceled();
            if (!contains(scope, offset)) continue;
            List<IrkutDeclarationPsi> declarations = scope.symbols().get(name);
            if (declarations == null) continue;
            List<IrkutDeclarationPsi> visible = visibleInScope(scope, declarations, offset, fileVariables);
            if (!visible.isEmpty()) return visible;
        }
        return List.of();
    }

    private boolean contains(Scope scope, int offset) {
        return offset >= scope.range().getStartOffset() && (offset < scope.range().getEndOffset()
                || scope.owner() == file && offset == scope.range().getEndOffset());
    }

    private static List<IrkutDeclarationPsi> visibleInScope(Scope scope, List<IrkutDeclarationPsi> declarations,
                                                            int offset, boolean fileVariables) {
        List<IrkutDeclarationPsi> visible = declarations.stream().filter(d -> {
            if (d.getNode().getElementType() != IrkutElementTypes.VARIABLE) return true;
            if (scope.owner() instanceof PsiFile && !fileVariables) return false;
            return directClassBody(scope.owner()) || d.getTextRange().getEndOffset() <= offset;
        }).toList();
        if (visible.isEmpty()) return List.of();
        if (visible.stream().allMatch(d -> d.getNode().getElementType() == IrkutElementTypes.FUNCTION)) return visible;
        return List.of(visible.getLast());
    }

    public @NotNull List<IrkutDeclarationPsi> directMembers(@NotNull IrkutDeclarationPsi type) {
        List<IrkutDeclarationPsi> result = new ArrayList<>();
        for (PsiElement child : type.getChildren()) {
            if (child.getNode().getElementType() != IrkutElementTypes.BLOCK) continue;
            Scope scope = byOwner.get(child);
            if (scope == null) continue;
            for (List<IrkutDeclarationPsi> group : scope.symbols().values()) {
                for (IrkutDeclarationPsi declaration : group) {
                    var kind = declaration.getNode().getElementType();
                    if (kind == IrkutElementTypes.FUNCTION || kind == IrkutElementTypes.PROPERTY
                            || kind == IrkutElementTypes.VARIABLE) result.add(declaration);
                }
            }
        }
        return List.copyOf(result);
    }

    public @Nullable IrkutDeclarationPsi enclosingClass(int offset) {
        if (offset < 0 || offset >= file.getTextLength()) return null;
        for (PsiElement current = file.findElementAt(offset);
             current != null && !(current instanceof PsiFile); current = current.getParent()) {
            if (current instanceof IrkutDeclarationPsi d && IrkutProjectSymbols.isClass(d)) return d;
        }
        return null;
    }

    private boolean fileVariablesVisible(int offset) {
        if (offset < 0 || offset >= file.getTextLength()) return true;
        for (PsiElement current = file.findElementAt(offset);
             current != null && !(current instanceof PsiFile); current = current.getParent()) {
            ASTNode node = current.getNode();
            if (node == null) continue;
            var kind = node.getElementType();
            if (kind == IrkutElementTypes.FUNCTION || kind == IrkutElementTypes.CONSTRUCTOR
                    || kind == IrkutElementTypes.CLASS || kind == IrkutElementTypes.INTERFACE) return false;
        }
        return true;
    }

    private static boolean directClassBody(PsiElement scope) {
        ASTNode node = scope.getNode();
        return node != null && node.getElementType() == IrkutElementTypes.BLOCK
                && scope.getParent() instanceof IrkutDeclarationPsi type && IrkutProjectSymbols.isClass(type);
    }

    private static PsiElement scopeOf(IrkutDeclarationPsi declaration) {
        if (declaration.getNode().getElementType() == IrkutElementTypes.PARAMETER) {
            for (PsiElement owner = declaration.getParent();
                 owner != null && !(owner instanceof PsiFile); owner = owner.getParent()) {
                ASTNode node = owner.getNode();
                if (node == null) continue;
                var kind = node.getElementType();
                if (kind == IrkutElementTypes.FUNCTION || kind == IrkutElementTypes.CONSTRUCTOR) return owner;
            }
        }
        return declaration.getParent() == null ? declaration.getContainingFile() : declaration.getParent();
    }

    private static int depth(PsiElement scope) {
        int result = 0;
        for (PsiElement current = scope; current != null && !(current instanceof PsiFile); current = current.getParent()) result++;
        return result;
    }
}
