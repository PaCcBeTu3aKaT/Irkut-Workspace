package org.irkut.idea.resolve;

import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiManager;
import com.intellij.psi.search.FileTypeIndex;
import com.intellij.psi.util.CachedValueProvider;
import com.intellij.psi.util.CachedValuesManager;
import com.intellij.psi.util.PsiModificationTracker;
import com.intellij.psi.search.GlobalSearchScope;
import org.irkut.idea.lang.IrkutFileType;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class IrkutProjectSymbols {
    private IrkutProjectSymbols() {
    }

    private record Header(String module, List<String> imports) {}

    private static Header header(PsiFile file) {
        return CachedValuesManager.getCachedValue(file, () -> {
            String module = "";
            boolean moduleFound = false;
            List<String> imports = new ArrayList<>();
            for (PsiElement element : file.getChildren()) {
                com.intellij.openapi.progress.ProgressManager.checkCanceled();
                var node = element.getNode();
                if (node == null) continue;
                if (!moduleFound && node.getElementType() == IrkutElementTypes.MODULE) {
                    String value = IrkutImportSyntax.module(element.getText());
                    if (value != null) { module = value; moduleFound = true; }
                } else if (node.getElementType() == IrkutElementTypes.IMPORT) {
                    String value = IrkutImportSyntax.imported(element.getText());
                    if (value != null) imports.add(value);
                }
            }
            return CachedValueProvider.Result.create(new Header(module, List.copyOf(imports)), file);
        });
    }

    public static @NotNull String module(@NotNull PsiFile file) { return header(file).module(); }

    public static @NotNull List<String> imports(@NotNull PsiFile file) { return header(file).imports(); }

    public static @NotNull Map<String, IrkutDeclarationPsi> accessible(@NotNull PsiFile context) {
        Map<String, IrkutDeclarationPsi> result = new LinkedHashMap<>();
        accessibleGroups(context).forEach((name, declarations) -> result.put(name, declarations.getFirst()));
        return result;
    }

    public static @NotNull Map<String, List<IrkutDeclarationPsi>> accessibleGroups(@NotNull PsiFile context) {
        if (DumbService.isDumb(context.getProject())) return collectAccessible(context);
        return CachedValuesManager.getCachedValue(context, () ->
                CachedValueProvider.Result.create(collectAccessible(context), PsiModificationTracker.MODIFICATION_COUNT));
    }

    private static @NotNull Map<String, List<IrkutDeclarationPsi>> collectAccessible(@NotNull PsiFile context) {
        Map<String, List<IrkutDeclarationPsi>> found = new LinkedHashMap<>();
        Set<String> ambiguous = new LinkedHashSet<>();
        String currentModule = module(context);
        VirtualFile root = manifestRoot(context);
        Set<String> imported = new LinkedHashSet<>(imports(context));
        Set<String> importedModules = new LinkedHashSet<>();
        for (String name : imported) {
            int dot = name.lastIndexOf('.');
            importedModules.add(dot < 0 ? "" : name.substring(0, dot));
        }
        for (PsiFile other : projectFiles(context)) {
            com.intellij.openapi.progress.ProgressManager.checkCanceled();
            if (!java.util.Objects.equals(root, manifestRoot(other))) continue;
            String otherModule = module(other);
            boolean sameModule = currentModule.equals(otherModule);
            if (!sameModule && !importedModules.contains(otherModule)) continue;
            for (PsiElement node : other.getChildren()) {
                if (!(node instanceof IrkutDeclarationPsi declaration)) continue;
                if (!isClass(declaration) && node.getNode().getElementType() != IrkutElementTypes.FUNCTION) continue;
                String name = declaration.getName();
                if (name == null || name.isBlank()) continue;
                boolean explicit = imported.contains(otherModule.isEmpty() ? name : otherModule + "." + name);
                boolean wildcard = imported.contains(otherModule + ".*") && !otherModule.isEmpty();
                if (!sameModule && !explicit && !wildcard) continue;
                if (!sameModule && declaration.getText().stripLeading().startsWith("внутренний ")) continue;
                if (ambiguous.contains(name)) continue;
                List<IrkutDeclarationPsi> group = found.computeIfAbsent(name, key -> new ArrayList<>());
                if (!group.isEmpty() && ((otherModule.isEmpty() && root == null) || !isFunction(declaration) || !isFunction(group.getFirst())
                        || !otherModule.equals(module(group.getFirst().getContainingFile())))) {
                    found.remove(name);
                    ambiguous.add(name);
                    continue;
                }
                group.add(declaration);
            }
        }
        found.replaceAll((name, declarations) -> List.copyOf(declarations));
        return java.util.Collections.unmodifiableMap(found);
    }

    public static boolean hasImportTarget(PsiFile context, String path) {
        if (org.irkut.idea.sdk.IrkutSdkLibraryService.catalog(context.getProject()).hasTarget(path)) return true;
        if (org.irkut.idea.library.IrkutLibrary.classes().stream().anyMatch(c -> c.qualifiedName().equals(path)
                || path.equals(c.module() + ".*"))) return true;
        int dot = path.lastIndexOf('.');
        if (dot < 0) return false;
        String module = path.substring(0, dot), name = path.substring(dot + 1);
        List<PsiFile> sources = new ArrayList<>(projectFiles(context));
        sources.add(context);
        for (PsiFile source : sources) {
            com.intellij.openapi.progress.ProgressManager.checkCanceled();
            if (!java.util.Objects.equals(manifestRoot(context), manifestRoot(source)) || !module.equals(module(source))) continue;
            if (name.equals("*")) return true;
            for (PsiElement child : source.getChildren())
                if (child instanceof IrkutDeclarationPsi d && name.equals(d.getName())) return true;
        }
        return false;
    }

    public static boolean hasImportPrefix(PsiFile context, String prefix) {
        if (hasImportTarget(context, prefix)) return true;
        if (org.irkut.idea.sdk.IrkutSdkLibraryService.catalog(context.getProject()).hasPrefix(prefix)) return true;
        if (org.irkut.idea.library.IrkutLibrary.classes().stream().anyMatch(c -> c.qualifiedName().startsWith(prefix))) return true;
        List<PsiFile> sources = new ArrayList<>(projectFiles(context));
        sources.add(context);
        var root = manifestRoot(context);
        for (PsiFile source : sources) {
            com.intellij.openapi.progress.ProgressManager.checkCanceled();
            if (!java.util.Objects.equals(root, manifestRoot(source))) continue;
            String module = module(source);
            if (module.isEmpty()) continue;
            if (module.startsWith(prefix)) return true;
            if (!prefix.startsWith(module + ".")) continue;
            for (PsiElement child : source.getChildren()) {
                if (child instanceof IrkutDeclarationPsi d && d.getName() != null
                        && (module + "." + d.getName()).startsWith(prefix)) return true;
            }
        }
        return false;
    }

    static @org.jetbrains.annotations.Nullable VirtualFile manifestRoot(PsiFile file) {
        VirtualFile source = file.getVirtualFile();
        for (VirtualFile dir = source == null ? null : source.getParent(); dir != null; dir = dir.getParent()) {
            VirtualFile manifest = dir.findChild("irk.toml");
            if (manifest != null && !manifest.isDirectory()) return dir;
        }
        return null;
    }

    private static boolean isFunction(IrkutDeclarationPsi declaration) {
        return declaration.getNode().getElementType() == IrkutElementTypes.FUNCTION;
    }

    public static boolean isClass(@NotNull IrkutDeclarationPsi declaration) {
        return declaration.getNode().getElementType() == IrkutElementTypes.CLASS
                || declaration.getNode().getElementType() == IrkutElementTypes.INTERFACE;
    }

    private static @NotNull List<PsiFile> projectFiles(PsiFile context) {
        Project project = context.getProject();
        PsiManager manager = PsiManager.getInstance(project);
        VirtualFile own = context.getVirtualFile();
        List<VirtualFile> candidates = new ArrayList<>();
        if (!DumbService.isDumb(project)) {
            candidates.addAll(FileTypeIndex.getFiles(IrkutFileType.INSTANCE, GlobalSearchScope.projectScope(project)));
        } else if (own != null && own.getParent() != null) {
            for (VirtualFile sibling : own.getParent().getChildren()) {
                if (!sibling.isDirectory() && "irk".equalsIgnoreCase(sibling.getExtension())) candidates.add(sibling);
            }
        }
        candidates.sort(Comparator.comparing(VirtualFile::getPath));
        List<PsiFile> result = new ArrayList<>();
        for (VirtualFile candidate : candidates) {
            com.intellij.openapi.progress.ProgressManager.checkCanceled();
            if (candidate.equals(own)) continue;
            PsiFile other = manager.findFile(candidate);
            if (other != null && other.getLanguage().equals(context.getLanguage())) result.add(other);
        }
        return result;
    }
}
