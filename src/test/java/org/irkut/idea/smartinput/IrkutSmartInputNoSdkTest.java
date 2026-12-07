package org.irkut.idea.smartinput;

import com.intellij.testFramework.fixtures.BasePlatformTestCase;

public final class IrkutSmartInputNoSdkTest extends BasePlatformTestCase {
    public void testRootPackageWithoutJavaSdk() {
        var file = myFixture.configureByText("noSdk.irk", "подключить офмф<caret>\n");
        if (!IrkutJavaPackageFallback.enabled(file)) fail("Expected project without Java SDK");
        myFixture.completeBasic();
        var names = myFixture.getLookupElementStrings();
        assertNotNull(names);
        assertTrue(names.toString(), names.contains("java"));
    }
    public void testKnownPackageQuickFixWithoutJavaSdk() {
        var file = myFixture.configureByText("noSdk.irk", "подключить <caret>офмф.гешд\n");
        var leaf = file.findElementAt(myFixture.getEditor().getCaretModel().getOffset());
        var fixes = IrkutSmartInputResolver.corrections(IrkutSmartInputResolver.importOwner(leaf));
        assertTrue(fixes.toString(), fixes.stream().anyMatch(x -> x.candidate().name().equals("java.util")));
    }
}
