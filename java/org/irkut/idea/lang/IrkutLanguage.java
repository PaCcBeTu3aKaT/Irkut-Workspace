package org.irkut.idea.lang;

import com.intellij.lang.Language;

public final class IrkutLanguage extends Language {
    public static final IrkutLanguage INSTANCE = new IrkutLanguage();

    private IrkutLanguage() {
        super("Irkut");
    }
}
