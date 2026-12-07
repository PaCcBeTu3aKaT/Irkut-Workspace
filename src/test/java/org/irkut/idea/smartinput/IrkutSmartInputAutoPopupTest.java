package org.irkut.idea.smartinput;

import com.intellij.codeInsight.CodeInsightSettings;
import com.intellij.codeInsight.lookup.Lookup;
import com.intellij.openapi.projectRoots.JavaSdk;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.testFramework.EdtTestUtil;
import com.intellij.testFramework.LightProjectDescriptor;
import com.intellij.testFramework.fixtures.CompletionAutoPopupTestCase;
import org.jetbrains.annotations.NotNull;

public final class IrkutSmartInputAutoPopupTest extends CompletionAutoPopupTestCase {
    private static final LightProjectDescriptor JAVA_PROJECT = new LightProjectDescriptor() {
        private Sdk sdk;
        @Override public @NotNull String getModuleTypeId() { return "JAVA_MODULE"; }
        @Override public @NotNull Sdk getSdk() {
            if (sdk == null) sdk = JavaSdk.getInstance().createJdk("Irkut auto popup JDK", System.getProperty("java.home"), false);
            return sdk;
        }
    };
    @Override protected LightProjectDescriptor getProjectDescriptor() { return JAVA_PROJECT; }

    public void testTypedRootPackageOffersCorrectionWithoutManualCompletion() {
        boolean old = CodeInsightSettings.getInstance().AUTO_POPUP_COMPLETION_LOOKUP;
        try {
            CodeInsightSettings.getInstance().AUTO_POPUP_COMPLETION_LOOKUP = true;
            EdtTestUtil.runInEdtAndWait(() -> myFixture.configureByText("auto.irk", "подключить <caret>\n"));
            type("офмф");
            EdtTestUtil.runInEdtAndWait(() -> {
                var lookup = getLookup();
                assertNotNull("Typing must open completion without Ctrl+Space", lookup);
                var java = lookup.getItems().stream().filter(item -> item.getLookupString().equals("java")).findFirst().orElseThrow();
                assertEquals("подключить офмф\n", myFixture.getEditor().getDocument().getText());
                lookup.setCurrentItem(java);
                myFixture.finishLookup(Lookup.NORMAL_SELECT_CHAR);
                assertEquals("подключить java\n", myFixture.getEditor().getDocument().getText());
            });
        } finally {
            CodeInsightSettings.getInstance().AUTO_POPUP_COMPLETION_LOOKUP = old;
        }
    }
}
