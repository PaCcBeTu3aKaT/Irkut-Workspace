package org.irkut.idea.types;

import com.intellij.openapi.progress.ProgressManager;
import com.intellij.psi.*;
import org.irkut.idea.codeInsight.IrkutLiteralTypes;
import org.irkut.idea.codeInsight.IrkutSignatures;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.library.IrkutLibrary;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.resolve.IrkutExtendedResolver;
import org.irkut.idea.resolve.IrkutProjectSymbols;
import org.irkut.idea.resolve.IrkutScopeTable;
import org.irkut.idea.types.IrkutExpressionSyntax.Token;

import java.util.*;

public final class IrkutTypeSystem {
    private static final int LIMIT = 32;
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Set<IrkutDeclarationPsi>> ACTIVE = ThreadLocal.withInitial(HashSet::new);
    private static final List<String> NUMBERS = List.of("целое32", "целое64", "дробное32", "дробное64");
    private static final IrkutType NULL = new IrkutType("пусто", List.of(), true);
    private static final IrkutType BOOL = new IrkutType("логическое");
    private static final IrkutType STRING = new IrkutType("строка");
    private IrkutTypeSystem() {}

    public static IrkutType infer(PsiFile file, String text, int offset) {
        if (text.length() > 10000) return null;
        if (file != null) ProgressManager.checkCanceled();
        return guarded(() -> {
            Parser p = new Parser(file, text, offset);
            IrkutType result = p.expression(0, 0);
            p.take(";");
            return p.done() ? result : null;
        });
    }

    public static IrkutType declarationType(IrkutDeclarationPsi declaration) {
        ProgressManager.checkCanceled();
        return guarded(() -> {
            Set<IrkutDeclarationPsi> active = ACTIVE.get();
            if (!active.add(declaration)) return null;
            try { return declarationTypeImpl(declaration); }
            finally { active.remove(declaration); if (active.isEmpty()) ACTIVE.remove(); }
        });
    }

    private static IrkutType declarationTypeImpl(IrkutDeclarationPsi d) {
        if (d.getContainingFile() == null || d.getTextLength() > 100000) return null;
        var kind = d.getNode().getElementType();
        if (kind == IrkutElementTypes.FUNCTION || kind == IrkutElementTypes.CONSTRUCTOR) {
            for (PsiElement child : d.getChildren()) {
                if (child.getNode() != null && child.getNode().getElementType() == IrkutElementTypes.PARAMETERS) {
                    int start = child.getTextRange().getEndOffset();
                    String tail = d.getText().substring(start - d.getTextRange().getStartOffset());
                    Parser p = new Parser(d.getContainingFile(), tail, start);
                    p.take(":");
                    IrkutType result = p.type(0);
                    return result != null && (p.done() || p.at("{") || p.at("=") || p.at("=>") || p.at("->") || p.at(";")) ? result : null;
                }
            }
            return null;
        }
        if (kind != IrkutElementTypes.PARAMETER && kind != IrkutElementTypes.VARIABLE && kind != IrkutElementTypes.PROPERTY) return null;
        PsiElement name = d.getNameIdentifier();
        if (name == null) return null;
        int start = name.getTextRange().getEndOffset();
        String tail = d.getText().substring(start - d.getTextRange().getStartOffset());
        Parser p = new Parser(d.getContainingFile(), tail, start);
        p.take(":");
        if (!p.take("пусть")) p.take("перем");
        if (p.take("=")) {
            IrkutType inferred = p.expression(0, 0);
            p.take(";");
            return p.done() && !NULL.equals(inferred) ? inferred : null;
        }
        IrkutType explicit = p.type(0);
        if (!p.take("пусть")) p.take("перем");
        return explicit != null && (p.done() || p.at("=") || p.at("{") || p.at(";")) ? explicit : null;
    }

    private static <T> T guarded(java.util.function.Supplier<T> action) {
        int depth = DEPTH.get();
        if (depth >= LIMIT) return null;
        DEPTH.set(depth + 1);
        try { return action.get(); }
        finally { if (depth == 0) DEPTH.remove(); else DEPTH.set(depth); }
    }

    public static IrkutType parseType(String text) {
        Parser p = new Parser(null, text, 0);
        IrkutType type = p.type(0);
        return p.done() ? type : null;
    }

    public static List<PsiElement> narrow(PsiFile file, int afterName, List<PsiElement> candidates) {
        if (candidates.size() < 2) return candidates;
        ProgressManager.checkCanceled();
        List<PsiElement> selected = guarded(() -> {
            String text = file.getText();
            if (afterName < 0 || afterName > text.length()) return candidates;
            Parser p = new Parser(file, text.substring(afterName, Math.min(text.length(), afterName + 10000)), afterName);
            if (!p.at("(")) return candidates;
            List<IrkutType> args = p.arguments(0);
            return args == null || p.namedArguments ? candidates : exact(candidates, args);
        });
        return selected == null ? candidates : selected;
    }

    private static List<PsiElement> exact(List<PsiElement> candidates, List<IrkutType> args) {
        if (candidates.size() < 2 || args.stream().anyMatch(Objects::isNull)) return candidates;
        if (candidates.stream().allMatch(PsiMethod.class::isInstance)) return javaExact(candidates, args);
        var matches = new ArrayList<PsiElement>();
        for (PsiElement candidate : candidates) {
            if (!(candidate instanceof IrkutDeclarationPsi d) || !IrkutSignatures.isCallable(d)) return candidates;
            List<IrkutType> parameters = parameterTypes(d);
            if (parameters.size() < args.size() || parameters.stream().anyMatch(Objects::isNull)) return candidates;
            if (!genericNames(d).isEmpty()) return candidates;
            boolean same = true;
            for (int i = 0; i < args.size(); i++) {
                if (!parameters.get(i).equals(args.get(i))) { same = false; break; }
            }
            if (same) matches.add(candidate);
        }
        return matches.isEmpty() ? candidates : List.copyOf(matches);
    }

    private static List<PsiElement> javaExact(List<PsiElement> candidates, List<IrkutType> args) {
        List<PsiElement> matches = new ArrayList<>();
        for (PsiElement candidate : candidates) {
            PsiMethod method = (PsiMethod) candidate;
            if (method.isVarArgs()) continue;
            PsiParameter[] params = method.getParameterList().getParameters();
            if (params.length != args.size()) continue;
            boolean same = true;
            for (int i = 0; i < params.length; i++) {
                IrkutType arg = args.get(i);
                String expected = switch (arg.name()) {
                    case "байт" -> "byte";
                    case "целое16" -> "short";
                    case "символ" -> "char";
                    case "целое32" -> "int";
                    case "целое64" -> "long";
                    case "дробное32" -> "float";
                    case "дробное64" -> "double";
                    case "логическое" -> "boolean";
                    case "строка" -> "java.lang.String";
                    default -> null;
                };
                if (arg.nullable() || expected == null || !expected.equals(params[i].getType().getCanonicalText())) {
                    same = false; break;
                }
            }
            if (same) matches.add(candidate);
        }
        if (matches.isEmpty()) return candidates;
        return matches.stream().filter(candidate -> matches.stream().noneMatch(other -> {
            if (candidate == other) return false;
            PsiClass a = ((PsiMethod) candidate).getContainingClass();
            PsiClass b = ((PsiMethod) other).getContainingClass();
            return a != null && b != null && a != b && b.isInheritor(a, true);
        })).toList();
    }

    private static List<IrkutType> parameterTypes(IrkutDeclarationPsi d) {
        var result = new ArrayList<IrkutType>();
        for (PsiElement child : d.getChildren()) {
            if (child.getNode() == null || child.getNode().getElementType() != IrkutElementTypes.PARAMETERS) continue;
            for (PsiElement p : child.getChildren()) if (p instanceof IrkutDeclarationPsi declaration) result.add(declarationType(declaration));
            break;
        }
        return result;
    }

    private static List<String> genericNames(IrkutDeclarationPsi d) {
        var id = d.getNameIdentifier();
        if (id == null) return List.of();
        String tail = d.getText().substring(id.getTextRange().getEndOffset() - d.getTextRange().getStartOffset());
        Parser p = new Parser(null, tail, 0);
        if (!p.take("<")) return List.of();
        List<String> names = new ArrayList<>();
        do {
            if (p.done() || !IrkutExpressionSyntax.name(p.peek())) return List.of();
            names.add(p.next().text());
        } while (p.take(","));
        return p.take(">") ? names : List.of();
    }

    private static Map<String, IrkutType> bindings(IrkutType receiver, PsiElement owner) {
        Map<String, IrkutType> result = new HashMap<>();
        if (receiver == null || owner == null) return result;
        List<String> names = owner instanceof IrkutDeclarationPsi d ? genericNames(d)
                : owner instanceof PsiClass c ? Arrays.stream(c.getTypeParameters()).map(PsiTypeParameter::getName).toList() : List.of();
        if (owner instanceof IrkutDeclarationPsi d && !Objects.equals(receiver.name(), d.getName())) return result;
        if (names.size() == receiver.arguments().size()) {
            for (int i = 0; i < names.size(); i++) result.put(names.get(i), receiver.arguments().get(i));
        }
        return result;
    }

    private static IrkutType targetType(PsiElement target, IrkutType receiver, List<IrkutType> args) {
        if (target instanceof IrkutDeclarationPsi d) {
            IrkutType type = declarationType(d);
            if (type == null) return null;
            PsiElement owner = d.getParent();
            if (owner != null && owner.getParent() instanceof IrkutDeclarationPsi parent && IrkutProjectSymbols.isClass(parent)) owner = parent;
            Map<String, IrkutType> map = bindings(receiver, owner);
            if (args != null) {
                List<IrkutType> params = parameterTypes(d);
                List<String> generic = genericNames(d);
                for (String name : generic) map.remove(name);
                for (int i = 0; i < Math.min(params.size(), args.size()); i++) {
                    IrkutType p = params.get(i), a = args.get(i);
                    if (p != null && a != null && !bindGeneric(p, a, generic, map)) return null;
                }
                if (!map.keySet().containsAll(generic)) return null;
            }
            return type.substitute(map);
        }
        PsiType javaType = target instanceof PsiMethod method ? method.getReturnType() : target instanceof PsiField field ? field.getType() : null;
        PsiClass owner = target instanceof PsiMethod m ? m.getContainingClass() : target instanceof PsiField f ? f.getContainingClass() : null;
        IrkutType type = javaType == null ? null : javaType(javaType);
        if (type == null) return null;
        Map<String, IrkutType> map = bindings(receiver, owner);
        if (owner != null && (receiver == null || !Objects.equals(receiver.name(), owner.getQualifiedName()) && !Objects.equals(receiver.name(), owner.getName()))) map.clear();
        Set<String> unbound = new HashSet<>();
        if (owner != null) for (PsiTypeParameter p : owner.getTypeParameters()) unbound.add(p.getName());
        if (target instanceof PsiMethod m) for (PsiTypeParameter p : m.getTypeParameters()) unbound.add(p.getName());
        unbound.removeAll(map.keySet());
        IrkutType resolved = eraseUnbound(type.substitute(map), unbound);
        if (resolved == null) return null;
        return Set.of("int", "byte", "short", "char", "long", "float", "double", "boolean", "void")
                .contains(javaType.getCanonicalText()) ? resolved : resolved.optional();
    }

    private static boolean bindGeneric(IrkutType parameter, IrkutType argument, List<String> generics, Map<String, IrkutType> map) {
        if (generics.contains(parameter.name()) && parameter.arguments().isEmpty()) {
            if (argument.equals(NULL) || parameter.nullable()) return true;
            IrkutType old = map.putIfAbsent(parameter.name(), argument);
            return old == null || old.equals(argument);
        }
        if (!parameter.name().equals(argument.name()) || parameter.arguments().size() != argument.arguments().size()) return true;
        for (int i = 0; i < parameter.arguments().size(); i++) {
            if (!bindGeneric(parameter.arguments().get(i), argument.arguments().get(i), generics, map)) return false;
        }
        return true;
    }

    private static IrkutType eraseUnbound(IrkutType type, Set<String> names) {
        if (names.contains(type.name()) && type.arguments().isEmpty()) return null;
        List<IrkutType> args = new ArrayList<>();
        for (IrkutType argument : type.arguments()) {
            IrkutType item = eraseUnbound(argument, names);
            if (item == null) return new IrkutType(type.name(), List.of(), type.nullable());
            args.add(item);
        }
        return new IrkutType(type.name(), args, type.nullable());
    }

    private static IrkutType javaType(PsiType t) {
        String name = t.getCanonicalText();
        return switch (name) {
            case "byte" -> new IrkutType("байт");
            case "short" -> new IrkutType("целое16");
            case "char" -> new IrkutType("символ");
            case "int" -> new IrkutType("целое32");
            case "long" -> new IrkutType("целое64");
            case "float" -> new IrkutType("дробное32");
            case "double" -> new IrkutType("дробное64");
            case "boolean" -> BOOL;
            case "java.lang.String" -> STRING;
            case "void" -> new IrkutType("ничего");
            default -> parseType(name);
        };
    }

    private static IrkutType merge(IrkutType a, IrkutType b) {
        if (a == null || b == null) return null;
        if (a.equals(b)) return a;
        if (a.equals(NULL)) return b.optional();
        if (b.equals(NULL)) return a.optional();
        if (a.required().equals(b.required())) return a.optional();
        return null;
    }

    private static IrkutType binary(String op, IrkutType a, IrkutType b) {
        if (a == null || b == null) return null;
        if (op.equals("??")) return a.equals(NULL) ? b : merge(a.required(), b);
        if (Set.of("==", "!=", "===", "!==").contains(op)) return BOOL;
        if (Set.of("и", "или", "&&", "||").contains(op)) return a.equals(BOOL) && b.equals(BOOL) ? BOOL : null;
        if (a.nullable() || b.nullable()) return null;
        if (op.equals("+") && (a.equals(STRING) || b.equals(STRING))) return STRING;
        int x = NUMBERS.indexOf(a.name()), y = NUMBERS.indexOf(b.name());
        if (x < 0 || y < 0) return null;
        if (x != y && !(Math.min(x, y) == 0 && (Math.max(x, y) == 1 || Math.max(x, y) == 3))
                && !(Math.min(x, y) == 2 && Math.max(x, y) == 3)) return null;
        if (Set.of("<", ">", "<=", ">=").contains(op)) return BOOL;
        if (op.equals("//") && Math.max(x, y) > 1) return null;
        int rank = Math.max(x, y);
        if (op.equals("/") && rank < 2) rank = 3;
        return new IrkutType(NUMBERS.get(rank));
    }

    private static final class Parser {
        private final PsiFile file;
        private final int base;
        private final List<Token> tokens;
        private int index;
        private boolean namedArguments;
        Parser(PsiFile file, String text, int base) { this.file = file; this.base = base; tokens = IrkutExpressionSyntax.tokens(text); }
        boolean done() { return index >= tokens.size(); }
        Token peek() { return tokens.get(index); }
        Token next() { return tokens.get(index++); }
        boolean at(String text) { return !done() && peek().text().equals(text); }
        boolean take(String text) { if (!at(text)) return false; index++; return true; }
        IrkutType type(int depth) {
            if (depth >= LIMIT || done() || !IrkutExpressionSyntax.name(peek())) return null;
            String name = next().text();
            while (take(".")) {
                if (done() || !IrkutExpressionSyntax.name(peek())) return null;
                name += "." + next().text();
            }
            List<IrkutType> args = new ArrayList<>();
            if (take("<")) {
                do { IrkutType arg = type(depth + 1); if (arg == null) return null; args.add(arg); } while (take(","));
                if (!take(">")) return null;
            }
            return new IrkutType(name, args, take("?"));
        }
        boolean skipConstructorArguments() {
            if (!take("(")) return false;
            Deque<String> closing = new ArrayDeque<>();
            closing.push(")");
            while (!done()) {
                String t = next().text();
                switch (t) {
                    case "(" -> closing.push(")");
                    case "[" -> closing.push("]");
                    case "{" -> closing.push("}");
                    case ")", "]", "}" -> {
                        if (!t.equals(closing.pop())) return false;
                        if (closing.isEmpty()) return true;
                    }
                    default -> { }
                }
                if (closing.size() > 256) return false;
            }
            return false;
        }
        List<IrkutType> arguments(int depth) {
            if (depth >= LIMIT || !take("(")) return null;
            var args = new ArrayList<IrkutType>();
            if (take(")")) return args;
            do {
                int before = index;
                if (index + 1 < tokens.size() && IrkutExpressionSyntax.name(peek()) && tokens.get(index + 1).text().equals("=")) {
                    index += 2; namedArguments = true;
                    expression(0, depth + 1);
                    args.add(null);
                    continue;
                }
                args.add(expression(0, depth + 1));
                if (index == before) return null;
            } while (take(","));
            return take(")") ? args : null;
        }
        IrkutType expression(int min, int depth) {
            if (depth >= LIMIT || done()) return null;
            IrkutType a = primary(depth + 1);
            while (!done()) {
                String op = peek().text();
                int priority = switch (op) {
                    case "??" -> 1;
                    case "или", "||" -> 2;
                    case "и", "&&" -> 3;
                    case "==", "!=", "===", "!==" -> 4;
                    case "<", ">", "<=", ">=" -> 5;
                    case "+", "-" -> 6;
                    case "*", "/", "//", "%" -> 7;
                    default -> -1;
                };
                if (priority < min) break;
                next();
                IrkutType b = expression(priority + (op.equals("??") ? 0 : 1), depth + 1);
                a = binary(op, a, b);
            }
            return a;
        }
        IrkutType primary(int depth) {
            if (depth >= LIMIT || done()) return null;
            if (at("-") && index + 1 < tokens.size() && tokens.get(index + 1).kind() == IrkutTokenTypes.NUMBER) {
                next();
                String n = IrkutLiteralTypes.numeric("-" + next().text());
                return n == null ? null : new IrkutType(n);
            }
            if (take("-") || take("+")) {
                IrkutType t = primary(depth + 1);
                return t != null && !t.nullable() && NUMBERS.contains(t.name()) ? t : null;
            }
            if (take("не") || take("!")) return BOOL.equals(primary(depth + 1)) ? BOOL : null;
            IrkutType value;
            boolean staticReceiver = false;
            boolean javaResult = false;
            if (take("новый")) {
                value = type(depth + 1);
                if (!skipConstructorArguments()) return null;
            } else if (take("(")) {
                value = expression(0, depth + 1);
                if (!take(")")) return null;
            } else if (take("[")) {
                if (take("]")) return null;
                value = expression(0, depth + 1);
                while (take(",")) {
                    IrkutType item = expression(0, depth + 1);
                    if (!Objects.equals(value, item)) value = null;
                }
                if (!take("]")) return null;
                value = value == null || value.equals(NULL) ? null : new IrkutType("Список", List.of(value), false);
            } else {
                Token t = next();
                if (t.kind() == IrkutTokenTypes.NUMBER) {
                    String n = IrkutLiteralTypes.numeric(t.text());
                    value = n == null ? null : new IrkutType(n);
                } else if (t.kind() == IrkutTokenTypes.CHARACTER) value = new IrkutType("символ");
                else if (t.kind() == IrkutTokenTypes.STRING || t.kind() == IrkutTokenTypes.INTERPOLATED_STRING) value = STRING;
                else if (t.text().equals("истина") || t.text().equals("ложь")) value = BOOL;
                else if (t.text().equals("пусто")) value = NULL;
                else if (Set.of("байт", "целое16", "символ", "целое32", "целое64", "дробное32", "дробное64").contains(t.text()) && at("(")) {
                    List<IrkutType> args = arguments(depth + 1);
                    value = args != null && args.size() == 1 && args.getFirst() != null && !args.getFirst().nullable()
                            && Set.of("байт", "целое16", "символ", "целое32", "целое64", "дробное32", "дробное64", "строка").contains(args.getFirst().name())
                            ? new IrkutType(t.text()) : null;
                }
                else if (file != null && IrkutExpressionSyntax.name(t)) {
                    int offset = base + t.start();
                    if (at("(")) {
                        List<IrkutType> args = arguments(depth + 1);
                        value = args == null ? null : call(IrkutExtendedResolver.overloads(file, t.text(), offset), null, args);
                    } else if (t.text().equals("это")) {
                        var clazz = IrkutScopeTable.of(file).enclosingClass(offset);
                        value = clazz == null || clazz.getName() == null ? null : new IrkutType(clazz.getName());
                    } else {
                        PsiElement target = IrkutExtendedResolver.visible(file, offset).get(t.text());
                        value = target instanceof IrkutDeclarationPsi d && IrkutSignatures.isCallable(d) ? null : targetType(target, null, null);
                        if (target instanceof PsiClass clazz && clazz.getQualifiedName() != null) {
                            value = new IrkutType(clazz.getQualifiedName());
                            staticReceiver = true;
                        } else if (target == null) {
                            var library = IrkutLibrary.find(t.text());
                            if (library != null && library.imported(IrkutProjectSymbols.imports(file))) {
                                value = new IrkutType(library.qualifiedName());
                                staticReceiver = true;
                            }
                        }
                    }
                } else value = null;
            }
            while (!done()) {
                if (take("[")) {
                    IrkutType key = expression(0, depth + 1);
                    if (!take("]")) return null;
                    value = key == null ? null : indexed(value);
                    staticReceiver = false;
                    javaResult = false;
                } else if (at(".") || at("?.")) {
                    boolean safe = next().text().equals("?.");
                    if (done() || !IrkutExpressionSyntax.name(peek())) return null;
                    Token member = next();
                    boolean call = at("(");
                    List<IrkutType> args = call ? arguments(depth + 1) : null;
                    if (call && args == null) return null;
                    if (value == null || (value.nullable() && !safe && !javaResult)) { value = null; staticReceiver = false; javaResult = false; continue; }
                    IrkutType receiver = value;
                    PsiElement target = IrkutExtendedResolver.membersForType(file, receiver, base + member.start(), staticReceiver).get(member.text());
                    boolean libraryTarget = target instanceof PsiMethod method && method.getContainingClass() != null
                            && IrkutLibrary.find(method.getContainingClass().getQualifiedName()) != null;
                    boolean libraryFallback = target == null;
                    if (libraryFallback && file != null && IrkutLibrary.find(receiver.name()) != null) {
                        PsiElement shadow = IrkutExtendedResolver.visible(file, base + member.start()).get(receiver.name());
                        if (shadow instanceof IrkutDeclarationPsi d && IrkutProjectSymbols.isClass(d)) libraryFallback = false;
                    }
                    IrkutType builtIn = libraryFallback || libraryTarget ? IrkutLibrary.call(receiver, staticReceiver, member.text(), args) : null;
                    staticReceiver = false;
                    value = builtIn != null ? builtIn : target == null ? null : call ? call(IrkutExtendedResolver.memberOverloads(target, member.text()), receiver, args) : targetType(target, receiver, null);
                    javaResult = builtIn == null && !safe && (target instanceof PsiMethod || target instanceof PsiField);
                    if (safe && value != null) value = value.optional();
                } else break;
            }
            return value;
        }
    }

    private static IrkutType call(List<PsiElement> candidates, IrkutType receiver, List<IrkutType> args) {
        var matching = candidates.stream().filter(IrkutSignatures::isCallable).filter(e -> IrkutSignatures.acceptsArity(e, args.size())).toList();
        var selected = exact(matching, args);
        IrkutType result = null;
        for (PsiElement target : selected) {
            IrkutType type = targetType(target, receiver, args);
            if (type == null || result != null && !result.equals(type)) return null;
            result = type;
        }
        return result;
    }

    private static IrkutType indexed(IrkutType type) {
        if (type == null || type.nullable()) return null;
        if (Set.of("Список", "Массив").contains(type.name()) && type.arguments().size() == 1) return type.arguments().getFirst();
        return null;
    }

}
