package org.irkut.idea.ui;

import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.application.ApplicationManager;

import java.util.Locale;
import java.util.ResourceBundle;

public final class IrkutBundle {
    private static final String PROPERTY = "irkut.ui.language";
    private static final ResourceBundle RUSSIAN = ResourceBundle.getBundle("messages.IrkutMessages", Locale.forLanguageTag("ru"), IrkutBundle.class.getClassLoader());
    private static final ResourceBundle ENGLISH = ResourceBundle.getBundle("messages.IrkutMessages", Locale.ENGLISH, IrkutBundle.class.getClassLoader());

    private IrkutBundle() {}

    public static String language() {
        if (ApplicationManager.getApplication() == null) return "ru";
        return "en".equals(PropertiesComponent.getInstance().getValue(PROPERTY)) ? "en" : "ru";
    }

    public static void setLanguage(String value) {
        PropertiesComponent.getInstance().setValue(PROPERTY, "en".equals(value) ? "en" : "ru", "ru");
    }

    public static String message(String key) { return messageFor(language(), key); }

    public static String messageFor(String language, String key) {
        return ("en".equals(language) ? ENGLISH : RUSSIAN).getString(key);
    }
}
