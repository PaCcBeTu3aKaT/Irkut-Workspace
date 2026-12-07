package org.irkut.idea.smartinput;

import com.intellij.codeInsight.completion.CompletionResultSet;
import com.intellij.codeInsight.completion.PrefixMatcher;
import com.intellij.codeInsight.completion.PrioritizedLookupElement;
import com.intellij.codeInsight.lookup.AutoCompletionPolicy;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.codeInsight.lookup.LookupElement;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import org.irkut.idea.library.IrkutLibraryContext;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

public final class IrkutSmartInputCompletion {
    private IrkutSmartInputCompletion() {}

    public static LookupElementBuilder alphabet(LookupElementBuilder item, String name) {
        if (IrkutSmartInputNames.labelAlphabet(name))
            return item.withTailText("  " + IrkutSmartInputResolver.alphabetLabel(name) + " · " + IrkutSmartInputNames.codePoints(name), true);
        return item;
    }

    public static void add(CompletionResultSet result, PsiFile file, int offset, String prefix, String receiver, Map<String, PsiElement> visible, boolean globalPrefix) {
        if (prefix.isEmpty()) return;
        int start = offset - prefix.length();
        PsiElement leaf = file.findElementAt(start);
        if (leaf == null || IrkutSmartInputResolver.declaration(leaf)) return;
        var owner = IrkutSmartInputResolver.importOwner(leaf);
        if (owner != null) result.withPrefixMatcher(prefix).restartCompletionOnAnyPrefixChange();
        if (IrkutSmartInputResolver.variants(file, prefix).isEmpty()) return;
        String text = file.getText();
        int end = offset;
        while (end < text.length() && Character.isUnicodeIdentifierPart(text.charAt(end))) end++;
        final String suffix = text.substring(offset, end);
        var candidates = owner == null ? IrkutSmartInputResolver.candidates(file, start, end, prefix, receiver, visible, true, globalPrefix)
                : IrkutSmartInputResolver.importCompletion(file, owner, start, prefix);
        if (owner != null || !candidates.isEmpty()) result.withPrefixMatcher(prefix).restartCompletionOnAnyPrefixChange();
        for (var candidate : candidates) {
            var item = LookupElementBuilder.create(candidate, candidate.name()).withTailText(IrkutSmartInputResolver.tail(candidate), true)
                    .withInsertHandler((ctx, selected) -> {
                        int tail = ctx.getTailOffset();
                        var doc = ctx.getDocument();
                        if (!suffix.isEmpty() && tail + suffix.length() <= doc.getTextLength()
                                && doc.getCharsSequence().subSequence(tail, tail + suffix.length()).toString().equals(suffix))
                            doc.deleteString(tail, tail + suffix.length());
                        if (candidate.originalParent() != null) {
                            int parentStart = ctx.getStartOffset() - candidate.originalParent().length();
                            if (parentStart >= 0 && doc.getCharsSequence().subSequence(parentStart, ctx.getStartOffset()).toString().equals(candidate.originalParent()))
                                doc.replaceString(parentStart, ctx.getStartOffset(), candidate.correctedParent());
                        }
                        if (candidate.importName() != null) IrkutLibraryContext.insertImport(ctx, candidate.importName());
                    });
            result.withPrefixMatcher(new CorrectedPrefix(prefix, candidate.kind())).addElement(
                    AutoCompletionPolicy.NEVER_AUTOCOMPLETE.applyPolicy(PrioritizedLookupElement.withPriority(item, -10.0)));
        }
    }

    private static final class CorrectedPrefix extends PrefixMatcher {
        private final IrkutSmartInputNames.Kind kind;
        private CorrectedPrefix(String prefix, IrkutSmartInputNames.Kind kind) { super(prefix); this.kind = kind; }
        @Override public boolean prefixMatches(@NotNull LookupElement element) { return element.getAllLookupStrings().stream().anyMatch(this::prefixMatches); }
        @Override public boolean prefixMatches(@NotNull String name) {
            String corrected = IrkutSmartInputNames.convert(getPrefix(), kind);
            return corrected != null && name.startsWith(corrected);
        }
        @Override public boolean isStartMatch(@NotNull String name) { return prefixMatches(name); }
        @Override public @NotNull PrefixMatcher cloneWithPrefix(@NotNull String prefix) { return new CorrectedPrefix(prefix, kind); }
    }
}
