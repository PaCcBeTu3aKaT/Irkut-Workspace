package org.irkut.idea.smartinput;

import com.intellij.openapi.module.ModuleUtilCore;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.roots.ProjectRootModificationTracker;
import com.intellij.lang.java.JavaLanguage;
import com.intellij.psi.util.PsiModificationTracker;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.DumbService;
import com.intellij.psi.*;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.search.PsiShortNamesCache;
import com.intellij.psi.util.PsiTreeUtil;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.library.IrkutLibrary;
import org.irkut.idea.library.IrkutLibraryContext;
import org.irkut.idea.psi.*;
import org.irkut.idea.resolve.*;
import org.irkut.idea.sdk.IrkutProjectSettings;
import org.irkut.idea.types.IrkutExpressionSyntax;
import org.irkut.idea.ui.IrkutBundle;

import java.util.*;

public final class IrkutSmartInputResolver {
    public record Candidate(String name, IrkutSmartInputNames.Kind kind, String importName,
                            String originalParent, String correctedParent) {
        public Candidate(String name, IrkutSmartInputNames.Kind kind, String importName) {
            this(name, kind, importName, null, null);
        }
    }
    public record Correction(int start, int end, String original, Candidate candidate) {}
    private record ClassNames(long roots, long javaChanges, long created, String[] sorted) {}
    private static final Key<ClassNames> CLASS_NAMES = Key.create("irkut.smart.input.class.names");
    private IrkutSmartInputResolver() {}

    public static boolean ready(PsiFile file) {
        return file instanceof IrkutFile && file.getTextLength() <= 200000 && !DumbService.isDumb(file.getProject());
    }

    public static List<IrkutSmartInputNames.Variant> variants(PsiFile file, String text) {
        if (!ready(file)) return List.of();
        var state = IrkutProjectSettings.getInstance(file.getProject());
        return IrkutSmartInputNames.variants(text, state.smartLayout(), state.smartHomoglyphs());
    }

    public static String alphabetLabel(String text) {
        String kind = IrkutSmartInputNames.alphabet(text);
        return kind.isEmpty() ? "" : IrkutBundle.message("smart." + kind);
    }

    public static String tail(Candidate candidate) {
        String text = IrkutBundle.message(candidate.kind() == IrkutSmartInputNames.Kind.LAYOUT ? "smart.layout" : "smart.homoglyph");
        if (IrkutSmartInputNames.labelAlphabet(candidate.name())) text += " · " + alphabetLabel(candidate.name()) + " · " + IrkutSmartInputNames.codePoints(candidate.name());
        if (candidate.correctedParent() != null) text += " · " + candidate.correctedParent() + candidate.name();
        if (candidate.importName() != null) text += " · " + candidate.importName();
        return "  " + text;
    }

    public static String message(Correction correction) {
        String original = correction.original(), name = correction.candidate().name();
        if (correction.candidate().kind() == IrkutSmartInputNames.Kind.LAYOUT)
            return IrkutBundle.message("smart.warn.layout") + original + " → " + name;
        return IrkutBundle.message("smart.warn.homoglyph") + " «" + original + "» — " + alphabetLabel(original) + " (" + IrkutSmartInputNames.codePoints(original) + "); "
                + IrkutBundle.message("smart.expected") + " «" + name + "» — " + alphabetLabel(name) + " (" + IrkutSmartInputNames.codePoints(name) + ")";
    }

    public static String fixLabel(Correction correction) {
        String name = correction.candidate().name();
        String label = IrkutBundle.message(correction.candidate().kind() == IrkutSmartInputNames.Kind.HOMOGLYPH ? "smart.fix.latin" : "smart.fix.layout") + " «" + name + "»";
        return correction.candidate().importName() == null ? label : label + " · " + correction.candidate().importName();
    }

    public static boolean declaration(PsiElement leaf) {
        if (leaf == null || leaf.getNode() == null) return true;
        if (leaf.getNode().getElementType() != IrkutTokenTypes.IDENTIFIER) return true;
        for (PsiElement p = leaf.getParent(); p != null && !(p instanceof PsiFile); p = p.getParent()) {
            if (p.getNode().getElementType() == IrkutElementTypes.MODULE) return true;
            if (p instanceof IrkutDeclarationPsi d && d.getNameIdentifier() == leaf) return true;
            if (p.getNode().getElementType() == IrkutElementTypes.GROUP) {
                String source = leaf.getContainingFile().getText();
                int next = skipSpace(source, p.getTextRange().getEndOffset());
                if (source.startsWith("->", next) || source.startsWith("=>", next)) return true;
                String beforeGroup = source.substring(Math.max(0, p.getTextRange().getStartOffset() - 32), p.getTextRange().getStartOffset()).stripTrailing();
                if (beforeGroup.matches("(?s).*(?:^|\\W)(?:для|поймать)$")) return true;
            }
        }
        String text = leaf.getContainingFile().getText();
        int start = leaf.getTextRange().getStartOffset(), end = leaf.getTextRange().getEndOffset();
        int after = skipSpace(text, end);
        if (text.startsWith("->", after) || text.startsWith("=>", after)) return true;
        int before = start;
        while (before > 0 && Character.isWhitespace(text.charAt(before - 1))) before--;
        int wordEnd = before;
        while (before > 0 && Character.isUnicodeIdentifierPart(text.charAt(before - 1))) before--;
        if (Set.of("для", "поймать", "пусть", "перем", "функция", "класс", "интерфейс", "перечисление", "свойство").contains(text.substring(before, wordEnd))) return true;
        if (text.startsWith("=", after) && !text.startsWith("==", after)
                && leaf.getParent().getNode().getElementType() == IrkutElementTypes.GROUP) return true;
        return false;
    }

    private static int skipSpace(String text, int i) {
        while (i < text.length() && Character.isWhitespace(text.charAt(i))) i++;
        return i;
    }

    private static GlobalSearchScope scope(PsiFile file) {
        var module = ModuleUtilCore.findModuleForPsiElement(file);
        return module == null ? GlobalSearchScope.allScope(file.getProject()) : GlobalSearchScope.moduleWithDependenciesAndLibrariesScope(module);
    }

    private static boolean inScope(PsiFile file, PsiElement target) {
        if (!(target instanceof PsiClass || target instanceof PsiMethod || target instanceof PsiField)) return true;
        var source = target.getContainingFile();
        var vf = source == null ? null : source.getVirtualFile();
        return vf == null || scope(file).contains(vf);
    }

    private static boolean acceptable(PsiFile file, PsiElement target, int offset, int end, String receiver, boolean prefix) {
        if (target == null || !target.isValid() || !inScope(file, target)) return false;
        String text = file.getText();
        int after = skipSpace(text, Math.min(end, text.length()));
        boolean call = after < text.length() && text.charAt(after) == '(';
        boolean member = receiver != null;
        boolean typeOnly = !member && typePosition(file, offset);
        if (typeOnly && !(target instanceof PsiClass || target instanceof IrkutDeclarationPsi d && IrkutProjectSymbols.isClass(d))) return false;
        if (target instanceof PsiMethod m) return m.hasModifierProperty(PsiModifier.PUBLIC) && (prefix || call || text.substring(0, offset).stripTrailing().endsWith("::"));
        if (target instanceof PsiField f) return f.hasModifierProperty(PsiModifier.PUBLIC) && !call;
        if (target instanceof PsiClass c) return c.hasModifierProperty(PsiModifier.PUBLIC) && !member;
        if (target instanceof IrkutDeclarationPsi d) {
            var kind = d.getNode().getElementType();
            String header = d.getText().stripLeading();
            if (member && (header.startsWith("приватн") || header.startsWith("защищённ") || kind == IrkutElementTypes.VARIABLE && !header.startsWith("публичн"))) return false;
            if (member) {
                var owner = IrkutExtendedResolver.visible(file, offset).get(receiver);
                boolean staticReceiver = owner instanceof IrkutDeclarationPsi c && IrkutProjectSymbols.isClass(c);
                boolean staticMember = header.matches("(?s)^(?:(?:общий|публичный|публичная|окончательный|переопределить)\\s+)*статический\\s+.*");
                if (staticReceiver != staticMember) return false;
            }
            if (call) return kind == IrkutElementTypes.FUNCTION || IrkutProjectSymbols.isClass(d);
            return true;
        }
        return false;
    }

    private static boolean typePosition(PsiFile file, int offset) {
        var leaf = file.findElementAt(offset);
        if (leaf == null) return false;
        String text = file.getText();
        int before = offset;
        while (before > 0 && Character.isWhitespace(text.charAt(before - 1))) before--;
        int end = before;
        while (before > 0 && Character.isUnicodeIdentifierPart(text.charAt(before - 1))) before--;
        if (Set.of("новый", "наследует", "реализует").contains(text.substring(before, end))) return true;
        if (leaf.getParent() instanceof IrkutDeclarationPsi d) {
            var name = d.getNameIdentifier();
            if (name != null && name.getTextRange().getEndOffset() < offset) {
                String between = text.substring(name.getTextRange().getEndOffset(), offset);
                var kind = d.getNode().getElementType();
                if (kind == IrkutElementTypes.VARIABLE || kind == IrkutElementTypes.PARAMETER || kind == IrkutElementTypes.PROPERTY)
                    return !between.contains("=") && !between.contains("{");
            }
        }
        return false;
    }

    private static boolean reserved(String name) {
        return IrkutLexer.KEYWORDS.contains(name) || IrkutLexer.MODIFIERS.contains(name) || IrkutLexer.TYPES.contains(name)
                || IrkutLexer.BUILTINS.contains(name) || IrkutLexer.LITERALS.contains(name);
    }

    private static List<PsiClass> imports(PsiFile file, String name) {
        if (name.length() < 3 || !Character.isUpperCase(name.codePointAt(0))) return List.of();
        Map<String, PsiClass> unique = new LinkedHashMap<>();
        for (PsiClass c : PsiShortNamesCache.getInstance(file.getProject()).getClassesByName(name, scope(file))) {
            ProgressManager.checkCanceled();
            String q = c.getQualifiedName();
            if (q == null || !q.contains(".") || c.getContainingClass() != null || !c.hasModifierProperty(PsiModifier.PUBLIC)) continue;
            unique.putIfAbsent(q, c);
            if (unique.size() > 8) return List.of();
        }
        return List.copyOf(unique.values());
    }

    private static List<String> indexedClassPrefixes(PsiFile file, String prefix) {
        if (prefix.length() < 3 || !Character.isUpperCase(prefix.codePointAt(0)) || !ready(file)) return List.of();
        var project = file.getProject();
        long roots = ProjectRootModificationTracker.getInstance(project).getModificationCount();
        long javaChanges = PsiModificationTracker.getInstance(project).forLanguage(JavaLanguage.INSTANCE).getModificationCount();
        long now = System.nanoTime();
        ClassNames cached = project.getUserData(CLASS_NAMES);
        if (cached == null || cached.roots() != roots || cached.javaChanges() != javaChanges || now - cached.created() > 15_000_000_000L) {
            String[] all = PsiShortNamesCache.getInstance(project).getAllClassNames();
            ProgressManager.checkCanceled();
            if (all.length > 200000) return List.of();
            String[] sorted = all.clone();
            Arrays.sort(sorted);
            cached = new ClassNames(roots, javaChanges, now, sorted);
            if (!ready(file)) return List.of();
            project.putUserData(CLASS_NAMES, cached);
        }
        return IrkutSmartInputNames.rankedClassPrefixes(cached.sorted(), prefix, 64, ProgressManager::checkCanceled);
    }

    public static List<Candidate> candidates(PsiFile file, int start, int end, String source, String receiver,
                                             Map<String, PsiElement> visible, boolean prefix, boolean globalPrefix) {
        var variants = variants(file, source);
        if (variants.isEmpty() || reserved(source)) return List.of();
        boolean original = visible.containsKey(source) || (!prefix && !IrkutExtendedResolver.overloads(file, source, start).isEmpty());
        if (original && !prefix) return List.of();
        var library = receiver == null ? null : IrkutLibraryContext.receiver(file, start);
        if (library != null && IrkutLibrary.members(library.type(), library.isStatic()).stream().anyMatch(m -> m.name().equals(source)) && !prefix) return List.of();
        if (receiver == null && (IrkutLibrary.find(source) != null || !imports(file, source).isEmpty()) && !prefix) return List.of();
        List<Candidate> out = new ArrayList<>();
        for (var v : variants) {
            if (original && v.kind() == IrkutSmartInputNames.Kind.LAYOUT) continue;
            for (var entry : visible.entrySet()) {
                ProgressManager.checkCanceled();
                String name = entry.getKey();
                if (prefix ? !name.startsWith(v.name()) : !name.equals(v.name())) continue;
                if (name.equals(source) || !acceptable(file, entry.getValue(), start, end, receiver, prefix)) continue;
                add(out, new Candidate(name, v.kind(), null));
            }
            if (library != null) {
                for (var member : IrkutLibrary.members(library.type(), library.isStatic())) {
                    if (visible.containsKey(member.name()) || (prefix ? !member.name().startsWith(v.name()) : !member.name().equals(v.name()))) continue;
                    if (!prefix) {
                        int after = skipSpace(file.getText(), end);
                        if (after >= file.getTextLength() || file.getText().charAt(after) != '(') continue;
                    }
                    add(out, new Candidate(member.name(), v.kind(), null));
                }
            }
            if (receiver == null && !original && IrkutLibraryContext.canImport(file.getText(), start)) {
                if (!visible.containsKey(v.name())) for (var clazz : imports(file, v.name())) add(out, new Candidate(v.name(), v.kind(), clazz.getQualifiedName()));
                if (prefix && (globalPrefix || source.length() >= 3 && typePosition(file, start)) && out.size() < 20) {
                    for (String n : indexedClassPrefixes(file, v.name())) {
                        if (n.equals(v.name()) || visible.containsKey(n)) continue;
                        for (var clazz : imports(file, n)) add(out, new Candidate(n, v.kind(), clazz.getQualifiedName()));
                        if (out.size() >= 20) break;
                    }
                }
            }
        }
        return List.copyOf(out);
    }

    private static void add(List<Candidate> out, Candidate c) {
        if (out.size() < 20 && out.stream().noneMatch(x -> x.name().equals(c.name()) && Objects.equals(x.importName(), c.importName()) && Objects.equals(x.correctedParent(), c.correctedParent()))) out.add(c);
    }

    public static PsiElement importOwner(PsiElement leaf) {
        for (PsiElement p = leaf; p != null && !(p instanceof PsiFile); p = p.getParent())
            if (p.getNode() != null && p.getNode().getElementType() == IrkutElementTypes.IMPORT) return p;
        return null;
    }

    private static boolean validJavaPath(PsiFile file, String name) {
        var facade = JavaPsiFacade.getInstance(file.getProject());
        if (name.endsWith(".*")) {
            var pkg = facade.findPackage(name.substring(0, name.length() - 2));
            return pkg != null && packageVisible(file, pkg);
        }
        var clazz = facade.findClass(name, scope(file));
        return clazz != null && clazz.hasModifierProperty(PsiModifier.PUBLIC);
    }

    private static boolean packageVisible(PsiFile file, PsiPackage pkg) {
        var scope = scope(file);
        return pkg.getDirectories(scope).length > 0 || pkg.getSubPackages(scope).length > 0 || pkg.getClasses(scope).length > 0;
    }

    private static boolean validImportPrefix(PsiFile file, String name) {
        if (validJavaPath(file, name)) return true;
        if (name.endsWith(".*")) return false;
        var pkg = JavaPsiFacade.getInstance(file.getProject()).findPackage(name);
        return (pkg != null && packageVisible(file, pkg)) || IrkutJavaPackageFallback.contains(file, name);
    }

    public static List<Candidate> importCompletion(PsiFile file, PsiElement owner, int start, String prefix) {
        var variants = variants(file, prefix);
        if (variants.isEmpty()) return List.of();
        String before = file.getText().substring(owner.getTextRange().getStartOffset(), start).strip();
        if (!before.startsWith("подключить")) return List.of();
        String parent = before.substring("подключить".length()).strip();
        if (!parent.isEmpty() && !parent.endsWith(".")) return List.of();
        String original = parent + prefix;
        if (validImportPrefix(file, original) || IrkutProjectSymbols.hasImportPrefix(file, original)) return List.of();
        String originalPackage = parent.isEmpty() ? "" : parent.substring(0, parent.length() - 1);
        var facade = JavaPsiFacade.getInstance(file.getProject());
        List<Candidate> out = new ArrayList<>();
        for (var v : variants) {
            String packageName = originalPackage;
            if (!packageName.isEmpty() && !validImportPrefix(file, packageName)) {
                if (IrkutProjectSymbols.hasImportPrefix(file, packageName)) continue;
                String corrected = IrkutSmartInputNames.convert(packageName, v.kind());
                if (corrected == null || !validImportPrefix(file, corrected)) continue;
                packageName = corrected;
            }
            String correctedParent = packageName.isEmpty() ? "" : packageName + ".";
            String oldParent = correctedParent.equals(parent) ? null : parent;
            String newParent = oldParent == null ? null : correctedParent;
            PsiPackage pkg = facade.findPackage(packageName);
            String qualified = correctedParent + v.name();
            if (validImportPrefix(file, qualified))
                add(out, new Candidate(v.name(), v.kind(), null, oldParent, newParent));
            var subNames = new TreeSet<String>(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
            if (pkg != null) for (PsiPackage sub : pkg.getSubPackages(scope(file))) {
                ProgressManager.checkCanceled();
                String n = sub.getName();
                if (n != null && n.startsWith(v.name())) subNames.add(n);
            }
            subNames.addAll(IrkutJavaPackageFallback.children(file, packageName, v.name()));
            for (String n : subNames) {
                add(out, new Candidate(n, v.kind(), null, oldParent, newParent));
                if (out.size() >= 20) break;
            }
            if (out.size() >= 20) break;
            if (pkg == null || packageName.isEmpty()) continue;
            PsiClass[] classes = pkg.getClasses(scope(file));
            if (classes.length > 512) continue;
            for (PsiClass c : classes) {
                ProgressManager.checkCanceled();
                String n = c.getName();
                if (n != null && n.startsWith(v.name()) && c.hasModifierProperty(PsiModifier.PUBLIC))
                    add(out, new Candidate(n, v.kind(), null, oldParent, newParent));
                if (out.size() >= 20) break;
            }
        }
        return List.copyOf(out);
    }

    public static List<Correction> corrections(PsiElement element) {
        PsiFile file = element.getContainingFile();
        if (!ready(file) || element.getNode() == null) return List.of();
        var kind = element.getNode().getElementType();
        if (kind == IrkutElementTypes.IMPORT) {
            String source = element.getText();
            String path = IrkutImportSyntax.imported(source);
            boolean trailingDot = false;
            if (path == null && source.stripTrailing().endsWith(".")) {
                trailingDot = true;
                String trimmed = source.stripTrailing();
                path = IrkutImportSyntax.imported(trimmed.substring(0, trimmed.length() - 1));
            }
            if (path == null || variants(file, path).isEmpty() || validImportPrefix(file, path)) return List.of();
            int start = element.getTextRange().getStartOffset() + source.indexOf(path);
            List<Correction> result = new ArrayList<>();
            for (var v : variants(file, path)) {
                if (trailingDot && v.name().endsWith(".*")) continue;
                if (validImportPrefix(file, v.name()))
                    result.add(new Correction(start, start + path.length(), path, new Candidate(v.name(), v.kind(), null)));
            }
            if (!result.isEmpty() && IrkutProjectSymbols.hasImportPrefix(file, path)) return List.of();
            return List.copyOf(result);
        }
        if (kind != IrkutTokenTypes.IDENTIFIER || !IrkutSmartInputNames.hasCyrillic(element.getText()) || declaration(element)
                || importOwner(element) != null || PsiTreeUtil.getParentOfType(element, PsiErrorElement.class) != null) return List.of();
        String name = element.getText();
        if (variants(file, name).isEmpty()) return List.of();
        int start = element.getTextRange().getStartOffset(), end = element.getTextRange().getEndOffset();
        var query = org.irkut.idea.completion.IrkutCompletionContext.at(file.getText(), end);
        if (query.afterDot() && query.receiver() == null) return List.of();
        var qualified = qualifiedCorrections(file, start, end, name);
        if (!qualified.isEmpty()) return qualified;
        String receiver = query.receiver();
        Map<String, PsiElement> visible = receiver == null ? IrkutExtendedResolver.visible(file, start) : IrkutExtendedResolver.members(file, receiver, start);
        return candidates(file, start, end, name, receiver, visible, false, false).stream().map(c -> new Correction(start, end, name, c)).toList();
    }

    private static List<Correction> qualifiedCorrections(PsiFile file, int start, int end, String name) {
        String text = file.getText();
        int left = start, right = end;
        while (left > 0 && (text.charAt(left - 1) == '.' || Character.isUnicodeIdentifierPart(text.charAt(left - 1)))) left--;
        while (right < text.length() && (text.charAt(right) == '.' || Character.isUnicodeIdentifierPart(text.charAt(right)))) right++;
        String path = text.substring(left, right);
        if (!path.contains(".") || path.length() > 256 || !IrkutSmartInputNames.validPath(path)) return List.of();
        String root = path.substring(0, path.indexOf('.'));
        if (IrkutExtendedResolver.visible(file, left).containsKey(root)) return List.of();
        var facade = JavaPsiFacade.getInstance(file.getProject());
        String through = text.substring(left, end);
        if (validJavaPath(file, through) || facade.findPackage(through) != null) return List.of();
        List<Correction> result = new ArrayList<>();
        for (var v : variants(file, name)) {
            String corrected = text.substring(left, start) + v.name() + text.substring(end, right);
            while (corrected.length() >= end - left) {
                if (validJavaPath(file, corrected)) {
                    result.add(new Correction(start, end, name, new Candidate(v.name(), v.kind(), null)));
                    break;
                }
                int last = corrected.lastIndexOf('.');
                if (last < end - left) break;
                corrected = corrected.substring(0, last);
            }
        }
        return List.copyOf(result);
    }

    public static boolean hasCorrection(PsiFile file, int offset) {
        PsiElement leaf = file.findElementAt(offset);
        if (leaf == null) return false;
        var owner = importOwner(leaf);
        return !corrections(owner == null ? leaf : owner).isEmpty();
    }
}
