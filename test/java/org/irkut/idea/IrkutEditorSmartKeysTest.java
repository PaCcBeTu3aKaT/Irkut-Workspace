package org.irkut.idea;

import com.intellij.codeInsight.CodeInsightSettings;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import org.irkut.idea.lang.IrkutFileType;

public final class IrkutEditorSmartKeysTest extends BasePlatformTestCase {
    public void testParenthesesAutoPair() {
        CodeInsightSettings settings = CodeInsightSettings.getInstance();
        boolean original = settings.AUTOINSERT_PAIR_BRACKET;
        try {
            settings.AUTOINSERT_PAIR_BRACKET = true;
            myFixture.configureByText(IrkutFileType.INSTANCE, "вывести<caret>");
            myFixture.type("(");
            myFixture.checkResult("вывести(<caret>)");
        } finally {
            settings.AUTOINSERT_PAIR_BRACKET = original;
        }
    }

    public void testDoubleQuotesAutoPair() {
        CodeInsightSettings settings = CodeInsightSettings.getInstance();
        boolean original = settings.AUTOINSERT_PAIR_QUOTE;
        try {
            settings.AUTOINSERT_PAIR_QUOTE = true;
            myFixture.configureByText(IrkutFileType.INSTANCE, "вывести(<caret>)");
            myFixture.type("\"");
            myFixture.checkResult("вывести(\"<caret>\")");
        } finally {
            settings.AUTOINSERT_PAIR_QUOTE = original;
        }
    }

    public void testSquareBracketsAutoPair() {
        CodeInsightSettings settings = CodeInsightSettings.getInstance();
        boolean original = settings.AUTOINSERT_PAIR_BRACKET;
        try {
            settings.AUTOINSERT_PAIR_BRACKET = true;
            myFixture.configureByText(IrkutFileType.INSTANCE, "пусть список = <caret>");
            myFixture.type("[");
            myFixture.checkResult("пусть список = [<caret>]");
        } finally {
            settings.AUTOINSERT_PAIR_BRACKET = original;
        }
    }
}
