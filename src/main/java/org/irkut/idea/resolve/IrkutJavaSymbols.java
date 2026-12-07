package org.irkut.idea.resolve;

import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiPackage;
import com.intellij.psi.PsiModifier;
import com.intellij.psi.search.GlobalSearchScope;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class IrkutJavaSymbols {
    private static final int MAX_WILDCARD_CLASSES = 512;

    private IrkutJavaSymbols() {
    }

    public static @NotNull Map<String, PsiClass> importedClasses(@NotNull Project project, @NotNull List<String> imports) {
        Map<String, PsiClass> result = new LinkedHashMap<>();
        if (DumbService.isDumb(project)) return result;
        JavaPsiFacade facade = JavaPsiFacade.getInstance(project);
        GlobalSearchScope scope = GlobalSearchScope.allScope(project);
        Set<String> explicitlyImported = new LinkedHashSet<>();
        for (String imported : imports) {
            if (imported.endsWith(".*")) continue;
            PsiClass psiClass = facade.findClass(imported, scope);
            if (psiClass == null || !psiClass.hasModifierProperty(PsiModifier.PUBLIC)) continue;
            String shortName = psiClass.getName();
            if (shortName != null) {
                result.putIfAbsent(shortName, psiClass);
                explicitlyImported.add(shortName);
            }
        }
        Set<String> ambiguous = new LinkedHashSet<>();
        for (String imported : imports) {
            if (!imported.endsWith(".*")) continue;
            PsiPackage psiPackage = facade.findPackage(imported.substring(0, imported.length() - 2));
            if (psiPackage == null) continue;
            PsiClass[] candidates = psiPackage.getClasses(scope);
            if (candidates.length > MAX_WILDCARD_CLASSES) continue;
            for (PsiClass psiClass : candidates) {
                if (!psiClass.hasModifierProperty(PsiModifier.PUBLIC)) continue;
                String shortName = psiClass.getName();
                if (shortName == null || explicitlyImported.contains(shortName) || ambiguous.contains(shortName)) continue;
                PsiClass previous = result.putIfAbsent(shortName, psiClass);
                if (previous != null && previous != psiClass) {
                    result.remove(shortName);
                    ambiguous.add(shortName);
                }
            }
        }
        return result;
    }

    public static List<PsiClass> importCandidates(Project project, String exactName) {
        if (DumbService.isDumb(project) || exactName.length() < 3 || !Character.isUpperCase(exactName.codePointAt(0))) return List.of();
        PsiClass[] classes = com.intellij.psi.search.PsiShortNamesCache.getInstance(project)
                .getClassesByName(exactName, GlobalSearchScope.allScope(project));
        Map<String, PsiClass> unique = new LinkedHashMap<>();
        for (PsiClass clazz : classes) {
            String qualified = clazz.getQualifiedName();
            if (qualified == null || !qualified.contains(".") || clazz.getContainingClass() != null
                    || !clazz.hasModifierProperty(PsiModifier.PUBLIC)) continue;
            unique.putIfAbsent(qualified, clazz);
            if (unique.size() > 8) return List.of();
        }
        return List.copyOf(unique.values());
    }

    public static @Nullable PsiClass find(@NotNull Project project, @NotNull String qualifiedName) {
        if (DumbService.isDumb(project)) return null;
        return JavaPsiFacade.getInstance(project).findClass(qualifiedName, GlobalSearchScope.allScope(project));
    }
}
