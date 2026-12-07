package org.irkut.idea.smartinput;

import com.intellij.openapi.module.ModuleUtilCore;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.psi.PsiFile;

import java.lang.module.ModuleFinder;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableSet;
import java.util.TreeSet;

final class IrkutJavaPackageFallback {
    private IrkutJavaPackageFallback() {}

    private static final class Packages {
        static final NavigableSet<String> NAMES = collect();
        private static NavigableSet<String> collect() {
            var names = new TreeSet<String>();
            for (var module : ModuleFinder.ofSystem().findAll()) {
                for (var export : module.descriptor().exports()) {
                    if (export.isQualified()) continue;
                    String name = export.source();
                    if (!name.startsWith("java.") && !name.startsWith("javax.")) continue;
                    for (;;) {
                        names.add(name);
                        int dot = name.lastIndexOf('.');
                        if (dot < 0) break;
                        name = name.substring(0, dot);
                    }
                }
            }
            return java.util.Collections.unmodifiableNavigableSet(names);
        }
    }

    static boolean enabled(PsiFile file) {
        var module = ModuleUtilCore.findModuleForPsiElement(file);
        return module != null ? ModuleRootManager.getInstance(module).getSdk() == null
                : ProjectRootManager.getInstance(file.getProject()).getProjectSdk() == null;
    }

    static boolean contains(PsiFile file, String name) {
        return enabled(file) && Packages.NAMES.contains(name);
    }

    static List<String> children(PsiFile file, String parent, String prefix) {
        if (!enabled(file)) return List.of();
        String base = parent.isEmpty() ? "" : parent + ".";
        String start = base + prefix;
        var result = new ArrayList<String>();
        for (String name : Packages.NAMES.tailSet(start, true)) {
            if (!name.startsWith(start)) break;
            String child = name.substring(base.length());
            if (!child.isEmpty() && !child.contains(".")) result.add(child);
        }
        return List.copyOf(result);
    }
}
