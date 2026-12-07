package org.irkut.idea.completion;

import org.irkut.idea.ui.IrkutBundle;
import org.irkut.idea.smartinput.IrkutSmartInputCompletion;
import com.intellij.codeInsight.completion.CompletionContributor;
import com.intellij.codeInsight.completion.CompletionParameters;
import com.intellij.codeInsight.completion.CompletionProvider;
import com.intellij.codeInsight.completion.CompletionResultSet;
import com.intellij.codeInsight.completion.CompletionType;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.patterns.PlatformPatterns;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.tree.IElementType;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.util.ProcessingContext;
import org.irkut.idea.lexer.IrkutTokenTypes;
import org.irkut.idea.lexer.IrkutLexer;
import org.irkut.idea.psi.IrkutDeclarationPsi;
import org.irkut.idea.psi.IrkutElementTypes;
import org.irkut.idea.resolve.IrkutExtendedResolver;
import org.irkut.idea.resolve.IrkutProjectSymbols;
import org.irkut.idea.resolve.IrkutJavaSymbols;
import org.irkut.idea.library.IrkutLibrary;
import org.irkut.idea.library.IrkutLibraryContext;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiField;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public final class IrkutCompletionContributor extends CompletionContributor {
    public IrkutCompletionContributor() {
        extend(CompletionType.BASIC, PlatformPatterns.psiElement(),
                new CompletionProvider<CompletionParameters>() {
                    @Override
                    protected void addCompletions(@NotNull CompletionParameters parameters,
                                                  @NotNull ProcessingContext context,
                                                  @NotNull CompletionResultSet result) {
                        PsiFile file = parameters.getOriginalFile();
                        if (!file.getLanguage().isKindOf(org.irkut.idea.lang.IrkutLanguage.INSTANCE)) return;
                        PsiElement position = parameters.getPosition();
                        if (position.getNode() == null) return;
                        IElementType token = position.getNode().getElementType();
                        if (token == IrkutTokenTypes.CHARACTER || token == IrkutTokenTypes.STRING || token == IrkutTokenTypes.INTERPOLATED_STRING
                                || token == IrkutTokenTypes.LINE_COMMENT || token == IrkutTokenTypes.BLOCK_COMMENT) return;
                        String text = file.getText();
                        int offset = Math.max(0, Math.min(parameters.getOffset(), text.length()));
                        IrkutCompletionContext query = IrkutCompletionContext.at(text, offset);
                        String receiver = query.receiver();
                        int prefixStart = offset - query.prefix().length();
                        PsiElement prefixLeaf = prefixStart < file.getTextLength() ? file.findElementAt(prefixStart) : null;
                        int lineStart = text.lastIndexOf('\n', Math.max(-1, offset - 1)) + 1;
                        String line = text.substring(lineStart, offset).stripLeading();
                        if (line.startsWith("подключить ")) {
                            String path = line.substring("подключить ".length()).strip();
                            int dot = path.lastIndexOf('.');
                            String parent = dot < 0 ? "" : path.substring(0, dot);
                            String prefix = dot < 0 ? path : path.substring(dot + 1);
                            String base = parent.isEmpty() ? "" : parent + ".";
                            Set<String> children = new java.util.TreeSet<>(org.irkut.idea.sdk.IrkutSdkLibraryService.catalog(file.getProject()).importChildren(parent, prefix));
                            for (var library : IrkutLibrary.classes()) {
                                String qualified = library.qualifiedName();
                                if (!qualified.startsWith(base + prefix)) continue;
                                String rest = qualified.substring(base.length());
                                int next = rest.indexOf('.');
                                children.add(next < 0 ? rest : rest.substring(0, next));
                            }
                            var imports = result.withPrefixMatcher(prefix);
                            for (String child : children)
                                imports.addElement(LookupElementBuilder.create(child).withTypeText(IrkutBundle.message("completion.library")));
                            if (org.irkut.idea.smartinput.IrkutSmartInputNames.hasCyrillic(query.prefix())) {
                                IrkutSmartInputCompletion.add(result, file, offset, query.prefix(), null, Map.of(), true);
                                result.restartCompletionWhenNothingMatches();
                                return;
                            }
                        }
                        if (query.afterDot() && receiver == null) {
                            IrkutSmartInputCompletion.add(result, file, offset, query.prefix(), null, Map.of(), parameters.getInvocationCount() > 0);
                            return;
                        }
                        Map<String, PsiElement> declarations = receiver == null
                                ? IrkutExtendedResolver.visible(file, offset)
                                : IrkutExtendedResolver.members(file, receiver, offset - query.prefix().length());
                        Set<String> names = new LinkedHashSet<>(declarations.keySet());
                        CompletionResultSet suggestions = result.withPrefixMatcher(query.prefix());
                        if (!query.afterDot()) {
                            names.addAll(IrkutLexer.KEYWORDS);
                            names.addAll(IrkutLexer.MODIFIERS);
                            names.addAll(IrkutLexer.TYPES);
                            names.addAll(IrkutLexer.LITERALS);
                            names.addAll(IrkutLexer.BUILTINS);
                            names.addAll(Set.of("число", "получить", "установить", "в"));
                        }
                        if (query.afterDot()) {
                            var library = IrkutLibraryContext.receiver(file, offset - query.prefix().length());
                            if (library != null) {
                                Set<String> libraryNames = new LinkedHashSet<>(names);
                                for (var member : IrkutLibrary.members(library.type(), library.isStatic())) {
                                    if (!libraryNames.add(member.name())) continue;
                                    suggestions.addElement(LookupElementBuilder.create(member.name()).withTypeText(member.result())
                                            .withTailText(IrkutBundle.message("completion.library"), true));
                                }
                            }
                        } else if (!query.prefix().isEmpty()) {
                            var imports = IrkutProjectSymbols.imports(file);
                            for (var library : IrkutLibrary.classes()) {
                                if (names.contains(library.name()) || !library.name().startsWith(query.prefix())) continue;
                                var item = LookupElementBuilder.create(library.name()).withTypeText(library.module());
                                if (!library.imported(imports)) {
                                    if (query.prefix().length() < 2 || !IrkutLibraryContext.canImport(text, offset)) continue;
                                    item = item.withTailText(IrkutBundle.message("completion.import"), true).withInsertHandler((ctx, selected) ->
                                            IrkutLibraryContext.insertImport(ctx, library.qualifiedName()));
                                }
                                suggestions.addElement(item);
                            }
                            var catalog = org.irkut.idea.sdk.IrkutSdkLibraryService.catalog(file.getProject());
                            for (var type : catalog.types().values()) {
                                if (names.contains(type.name()) || IrkutLibrary.classes().stream().anyMatch(builtIn -> builtIn.qualifiedName().equals(type.qualifiedName()))
                                        || !type.name().startsWith(query.prefix())) continue;
                                boolean imported = imports.contains(type.qualifiedName()) || imports.contains(type.packageName() + ".*");
                                var item = LookupElementBuilder.create(type.name()).withTypeText(type.packageName());
                                if (!imported) {
                                    if (query.prefix().length() < 2 || !IrkutLibraryContext.canImport(text, offset)) continue;
                                    item = item.withTailText(IrkutBundle.message("completion.import"), true).withInsertHandler((ctx, selected) ->
                                            IrkutLibraryContext.insertImport(ctx, type.qualifiedName()));
                                }
                                suggestions.addElement(item);
                            }
                            if (!names.contains(query.prefix()) && IrkutLibrary.find(query.prefix()) == null
                                    && IrkutLibraryContext.canImport(text, offset)) {
                                for (var clazz : IrkutJavaSymbols.importCandidates(file.getProject(), query.prefix())) {
                                    String qualified = clazz.getQualifiedName();
                                    if (qualified == null || qualified.startsWith("иркут.")) continue;
                                    suggestions.addElement(LookupElementBuilder.create(clazz, query.prefix())
                                            .withTailText(IrkutBundle.message("completion.import") + " " + qualified, true)
                                            .withInsertHandler((ctx, selected) -> IrkutLibraryContext.insertImport(ctx, qualified)));
                                }
                            }
                        }
                        for (String name : names) {
                            ProgressManager.checkCanceled();
                            PsiElement declaration = declarations.get(name);
                            if (declaration == null) {
                                suggestions.addElement(IrkutSmartInputCompletion.alphabet(LookupElementBuilder.create(name), name));
                            } else {
                                IElementType kind = declaration instanceof IrkutDeclarationPsi
                                        ? declaration.getNode().getElementType() : null;
                                String type = declaration instanceof PsiClass ? IrkutBundle.message("completion.java.class")
                                        : declaration instanceof PsiMethod ? IrkutBundle.message("completion.java.method")
                                        : declaration instanceof PsiField ? IrkutBundle.message("completion.java.field")
                                        : kind == IrkutElementTypes.FUNCTION ? IrkutBundle.message("completion.function")
                                        : kind == IrkutElementTypes.CLASS ? IrkutBundle.message("completion.class")
                                        : kind == IrkutElementTypes.INTERFACE ? IrkutBundle.message("completion.interface")
                                        : kind == IrkutElementTypes.PARAMETER ? IrkutBundle.message("completion.parameter")
                                        : kind == IrkutElementTypes.PROPERTY ? IrkutBundle.message("completion.property") : IrkutBundle.message("completion.variable");
                                suggestions.addElement(IrkutSmartInputCompletion.alphabet(LookupElementBuilder.create(name).withTypeText(type), name));
                            }
                        }
                        IrkutSmartInputCompletion.add(result, file, offset, query.prefix(), receiver, declarations, parameters.getInvocationCount() > 0);
                        if (query.afterDot()) suggestions.stopHere();
                    }
                });
    }
}
