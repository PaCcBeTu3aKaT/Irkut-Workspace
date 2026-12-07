package org.irkut.idea.resolve;

import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiClass;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiField;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiModifier;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.tree.IElementType;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.types.IrkutType;
import org.irkut.idea.types.IrkutTypeSystem;
import org.irkut.idea.types.IrkutExpressionSyntax;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.codeInsight.IrkutSignatures;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class IrkutExtendedResolver {
    private static final String TYPE_NAME = "[\\p{L}_][\\p{L}\\p{N}_]*(?:\\.[\\p{L}_][\\p{L}\\p{N}_]*)*";
    private static final Pattern PARENT = Pattern.compile("(?<![\\p{L}\\p{N}_])наследует\\s+(" + TYPE_NAME + ")");
    private static final Pattern INTERFACES = Pattern.compile("(?<![\\p{L}\\p{N}_])реализует\\s+([^\\{\\n]+)");
    private static final Pattern IDENTIFIER = Pattern.compile("(" + TYPE_NAME + ")");
    private static final int MAX_INHERITANCE_DEPTH = 16;

    private IrkutExtendedResolver() {
    }

    public static @NotNull Map<String, PsiElement> visible(@NotNull PsiFile file, int offset) {
        Map<String, PsiElement> result = new LinkedHashMap<>();
        IrkutSymbolResolver.visible(file, offset).forEach(result::putIfAbsent);
        IrkutProjectSymbols.accessible(file).forEach(result::putIfAbsent);
        IrkutJavaSymbols.importedClasses(file.getProject(), IrkutProjectSymbols.imports(file))
                .forEach(result::putIfAbsent);
        return result;
    }

    public static @Nullable PsiElement resolve(@NotNull PsiFile file, @NotNull String name, int offset) {
        List<PsiElement> candidates = candidates(file, name, offset);
        return candidates.size() == 1 ? candidates.get(0) : null;
    }

    public static @NotNull List<PsiElement> candidates(@NotNull PsiFile file, @NotNull String name, int offset) {
        List<PsiElement> all = distinctTargets(overloads(file, name, offset));
        if (all.size() < 2) return all;
        int arity = callArity(file, name, offset);
        if (arity < 0) return all;
        List<PsiElement> matching = all.stream().filter(IrkutSignatures::isCallable)
                .filter(e -> IrkutSignatures.acceptsArity(e, arity)).toList();
        return matching.isEmpty() ? all : IrkutTypeSystem.narrow(file, offset + name.length(), matching);
    }

    private static List<PsiElement> distinctTargets(List<PsiElement> targets) {
        List<PsiElement> result = new ArrayList<>();
        for (PsiElement target : targets) {
            if (result.stream().noneMatch(previous -> previous == target || previous.isEquivalentTo(target))) result.add(target);
        }
        return List.copyOf(result);
    }

    public static @NotNull List<PsiElement> overloads(@NotNull PsiFile file, @NotNull String name, int offset) {
        String receiver = IrkutSymbolResolver.receiverBefore(file.getText(), offset);
        if (receiver == null) {
            List<IrkutDeclarationPsi> local = IrkutScopeTable.of(file).lookup(name, offset);
            if (!local.isEmpty()) {
                IrkutDeclarationPsi first = local.getFirst();
                if (first.getParent() != file || first.getNode().getElementType() != IrkutElementTypes.FUNCTION) {
                    return List.copyOf(local);
                }
                List<PsiElement> combined = new ArrayList<>(local);
                String module = IrkutProjectSymbols.module(file);
                if (module.isEmpty() && IrkutProjectSymbols.manifestRoot(file) == null) return List.copyOf(local);
                for (IrkutDeclarationPsi candidate : IrkutProjectSymbols.accessibleGroups(file).getOrDefault(name, List.of())) {
                    if (candidate.getNode().getElementType() == IrkutElementTypes.FUNCTION
                            && module.equals(IrkutProjectSymbols.module(candidate.getContainingFile()))) combined.add(candidate);
                }
                return List.copyOf(combined);
            }
            List<IrkutDeclarationPsi> imported = IrkutProjectSymbols.accessibleGroups(file).get(name);
            if (imported != null) return List.copyOf(imported);
        }
        PsiElement target = receiver == null ? visible(file, offset).get(name)
                : members(file, receiver, offset).get(name);
        return memberOverloads(target, name);
    }

    public static @NotNull List<PsiElement> memberOverloads(@Nullable PsiElement target, String name) {
        if (target == null) return List.of();
        if (target instanceof PsiMethod method) {
            PsiClass owner = method.getContainingClass();
            if (owner != null) {
                List<PsiElement> methods = new ArrayList<>();
                for (PsiMethod candidate : owner.getAllMethods()) {
                    if (name.equals(candidate.getName()) && candidate.hasModifierProperty(PsiModifier.PUBLIC)
                            && candidate.hasModifierProperty(PsiModifier.STATIC) == method.hasModifierProperty(PsiModifier.STATIC)) {
                        methods.add(candidate);
                    }
                }
                if (methods.size() > 1) return methods;
            }
        }
        if (target instanceof IrkutDeclarationPsi declaration
                && declaration.getNode().getElementType() == IrkutElementTypes.FUNCTION) {
            PsiElement owner = declaration.getParent();
            if (owner != null) {
                List<PsiElement> methods = new ArrayList<>();
                for (PsiElement child : owner.getChildren()) {
                    if (!(child instanceof IrkutDeclarationPsi candidate)) continue;
                    if (candidate.getNode().getElementType() == IrkutElementTypes.FUNCTION
                            && name.equals(candidate.getName())) methods.add(candidate);
                }
                if (methods.size() > 1) return methods;
            }
        }
        return List.of(target);
    }

    private static int callArity(PsiFile file, String name, int offset) {
        String code = file.getText();
        int start = offset + name.length();
        while (start < code.length() && Character.isWhitespace(code.charAt(start))) start++;
        if (start >= code.length() || code.charAt(start) != '(') return -1;
        IrkutLexer lexer = new IrkutLexer();
        lexer.start(code, start, code.length(), 0);
        int depth = 0;
        int arguments = 0;
        boolean populated = false;
        boolean constructor = false;
        int genericDepth = 0;
        while (lexer.getTokenType() != null) {
            var kind = lexer.getTokenType();
            String token = lexer.getTokenText();
            if (depth == 1) {
                if ("новый".equals(token)) constructor = true;
                else if (constructor && "<".equals(token)) genericDepth++;
                else if (genericDepth > 0 && ">".equals(token)) genericDepth--;
                else if (kind == IrkutTokenTypes.LPAREN && genericDepth == 0) constructor = false;
            }
            if (kind == IrkutTokenTypes.LPAREN || kind == IrkutTokenTypes.LBRACE
                    || kind == IrkutTokenTypes.LBRACKET) {
                depth++;
                if (depth == 1) {
                    lexer.advance();
                    continue;
                }
            } else if (kind == IrkutTokenTypes.RPAREN || kind == IrkutTokenTypes.RBRACE
                    || kind == IrkutTokenTypes.RBRACKET) {
                depth--;
                if (depth == 0) return populated ? arguments + 1 : 0;
            } else if (depth == 1 && genericDepth == 0 && kind == IrkutTokenTypes.PUNCTUATION && ",".equals(lexer.getTokenText())) {
                arguments++;
                constructor = false;
            }
            if (depth >= 1 && kind != com.intellij.psi.TokenType.WHITE_SPACE
                    && kind != IrkutTokenTypes.LINE_COMMENT && kind != IrkutTokenTypes.BLOCK_COMMENT
                    && !",".equals(lexer.getTokenText())) populated = true;
            lexer.advance();
        }
        return -1;
    }

    public static @NotNull Map<String, PsiElement> members(@NotNull PsiFile file, @NotNull String receiver, int offset) {
        ReceiverType resolved = receiverType(file, receiver, offset);
        if (resolved == null) return Map.of();
        return membersOf(resolved.type, resolved.staticReceiver);
    }

    public static @NotNull Map<String, PsiElement> membersForType(@Nullable PsiFile file, IrkutType type, int offset, boolean staticReceiver) {
        if (file == null || type == null) return Map.of();
        PsiElement target = findType(file, type.name(), offset);
        return target == null ? Map.of() : membersOf(target, staticReceiver);
    }

    private static Map<String, PsiElement> membersOf(PsiElement target, boolean staticReceiver) {
        Map<String, PsiElement> result = new LinkedHashMap<>();
        if (target instanceof IrkutDeclarationPsi declaration) {
            appendIrkutMembers(declaration, result, new HashSet<>(), 0);
        } else if (target instanceof PsiClass javaType) {
            appendJavaMembers(javaType, result, staticReceiver);
        }
        return result;
    }

    private static @Nullable ReceiverType receiverType(PsiFile file, String receiver, int offset) {
        if (receiver.equals("это")) {
            IrkutDeclarationPsi innermost = IrkutScopeTable.of(file).enclosingClass(offset);
            return innermost == null ? null : new ReceiverType(innermost, false);
        }
        PsiElement declaration = visible(file, offset).get(receiver);
        if (declaration instanceof PsiClass) return new ReceiverType(declaration, true);
        if (declaration instanceof IrkutDeclarationPsi d) {
            if (IrkutProjectSymbols.isClass(d)) return new ReceiverType(d, true);
            IrkutType inferred = IrkutTypeSystem.declarationType(d);
            if (inferred == null) return null;
            PsiFile source = d.getContainingFile();
            PsiElement type = source == null ? null : findType(source, inferred.name(), d.getTextOffset());
            return type == null ? null : new ReceiverType(type, false);
        }
        var span = IrkutExpressionSyntax.receiverBefore(file.getText(), offset);
        int start = span != null && span.text().equals(receiver) ? span.start() : offset;
        IrkutType inferred = IrkutTypeSystem.infer(file, receiver, start);
        if (inferred == null) return null;
        PsiElement type = findType(file, inferred.name(), offset);
        return type == null ? null : new ReceiverType(type, false);
    }

    private static @Nullable PsiElement findType(PsiFile file, String name, int offset) {
        PsiElement found = visible(file, offset).get(name);
        if (found instanceof IrkutDeclarationPsi declaration && IrkutProjectSymbols.isClass(declaration)) return found;
        if (found instanceof PsiClass) return found;
        return name.indexOf('.') >= 0 ? javaClass(file.getProject(), name) : null;
    }

    private static void appendIrkutMembers(IrkutDeclarationPsi type, Map<String, PsiElement> result,
                                           Set<PsiElement> visited, int depth) {
        if (depth >= MAX_INHERITANCE_DEPTH || !visited.add(type)) return;
        for (IrkutDeclarationPsi declaration : IrkutScopeTable.of(type.getContainingFile()).directMembers(type)) {
            IElementType kind = declaration.getNode().getElementType();
            if (kind != IrkutElementTypes.FUNCTION && kind != IrkutElementTypes.PROPERTY
                    && kind != IrkutElementTypes.VARIABLE) continue;
            String name = declaration.getName();
            if (name != null) result.putIfAbsent(name, declaration);
        }
        String header = type.getText();
        int brace = header.indexOf('{');
        if (brace >= 0) header = header.substring(0, brace);
        Matcher parent = PARENT.matcher(header);
        if (parent.find()) appendBase(type, result, visited, depth, parent.group(1));
        Matcher interfaces = INTERFACES.matcher(header);
        if (interfaces.find()) {
            for (String part : interfaces.group(1).split(",")) {
                Matcher name = IDENTIFIER.matcher(part.strip());
                if (name.find()) appendBase(type, result, visited, depth, name.group(1));
            }
        }
    }

    private static void appendBase(IrkutDeclarationPsi current, Map<String, PsiElement> result,
                                   Set<PsiElement> visited, int depth, String name) {
        PsiFile source = current.getContainingFile();
        if (source == null) return;
        PsiElement base = findType(source, name, current.getTextOffset());
        if (base instanceof IrkutDeclarationPsi declaration) appendIrkutMembers(declaration, result, visited, depth + 1);
        if (base instanceof PsiClass javaType) appendJavaMembers(javaType, result, false);
    }

    private static void appendJavaMembers(PsiClass javaType, Map<String, PsiElement> result, boolean staticReceiver) {
        for (PsiMethod method : javaType.getAllMethods()) {
            if (!method.hasModifierProperty(PsiModifier.PUBLIC)) continue;
            if (staticReceiver != method.hasModifierProperty(PsiModifier.STATIC)) continue;
            result.putIfAbsent(method.getName(), method);
        }
        for (PsiField field : javaType.getAllFields()) {
            if (!field.hasModifierProperty(PsiModifier.PUBLIC)) continue;
            if (staticReceiver != field.hasModifierProperty(PsiModifier.STATIC)) continue;
            result.putIfAbsent(field.getName(), field);
        }
    }

    private static @Nullable PsiClass javaClass(Project project, String qualifiedName) {
        if (DumbService.isDumb(project)) return null;
        return JavaPsiFacade.getInstance(project).findClass(qualifiedName, GlobalSearchScope.allScope(project));
    }

    private record ReceiverType(PsiElement type, boolean staticReceiver) {
    }
}
