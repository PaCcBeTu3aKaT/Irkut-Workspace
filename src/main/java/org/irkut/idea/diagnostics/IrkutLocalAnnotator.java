package org.irkut.idea.diagnostics;

import com.intellij.lang.annotation.*;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import org.irkut.idea.codeInsight.IrkutTextQuickFix;
import org.jetbrains.annotations.NotNull;
import org.irkut.idea.smartinput.IrkutSmartInputResolver;
import org.irkut.idea.smartinput.IrkutSmartInputFix;

public final class IrkutLocalAnnotator implements Annotator {
    @Override public void annotate(@NotNull PsiElement element, @NotNull AnnotationHolder holder) {
        if (DumbService.isDumb(element.getProject())) return;
        var corrections = IrkutSmartInputResolver.corrections(element);
        if (!corrections.isEmpty()) {
            var groups = new java.util.LinkedHashMap<String, java.util.List<IrkutSmartInputResolver.Correction>>();
            for (var correction : corrections) groups.computeIfAbsent(IrkutSmartInputResolver.message(correction), k -> new java.util.ArrayList<>()).add(correction);
            String snapshot = element.getContainingFile().getText();
            for (var group : groups.entrySet()) {
                var first = group.getValue().getFirst();
                var annotation = holder.newAnnotation(HighlightSeverity.WARNING, group.getKey()).range(new TextRange(first.start(), first.end()));
                for (var correction : group.getValue()) annotation.withFix(new IrkutSmartInputFix(correction, snapshot));
                annotation.create();
            }
        }
        for (var problem : IrkutLocalDiagnostics.inspect(element)) {
            var range = new TextRange(problem.start(), problem.end());
            if (!element.getTextRange().contains(range) || range.isEmpty()) continue;
            var severity = problem.code().equals("IRK-IDE-UNUSED") ? HighlightSeverity.WEAK_WARNING : HighlightSeverity.WARNING;
            var annotation = holder.newAnnotation(severity, problem.message()).range(range);
            if (problem.edit() != null && !problem.code().equals("IRK-IDE-NULL")) {
                var e = problem.edit();
                annotation.withFix(new IrkutTextQuickFix(e.label(), element.getContainingFile().getText(), e.start(), e.end(), e.replacement()));
            }
            annotation.create();
        }
    }
}
