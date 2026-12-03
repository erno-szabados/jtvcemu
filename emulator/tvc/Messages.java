package emulator.tvc;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Localized UI text from messages.properties (English) and messages_hu.properties.
 * The language is chosen in this order: -Dtvc.lang (or another language tag), the
 * language saved from the Language menu, then the JVM default locale.
 */
public final class Messages {
    private static final String BUNDLE_NAME = "emulator.tvc.messages";
    private static final String PREF_LANGUAGE_KEY = "language";
    private static final Locale LOCALE = selectLocale();
    private static final ResourceBundle BUNDLE = ResourceBundle.getBundle(BUNDLE_NAME, LOCALE);

    private Messages() {
    }

    private static Locale selectLocale() {
        String tag = System.getProperty("tvc.lang");
        if (tag == null) {
            tag = Preferences.userRoot().get(PREF_LANGUAGE_KEY, null);
        }
        return tag == null ? Locale.getDefault() : Locale.forLanguageTag(tag);
    }

    /**
     * Returns the language code in use: "hu" for Hungarian, otherwise "en".
     *
     * @return "hu" or "en".
     */
    public static String getLanguage() {
        return "hu".equals(LOCALE.getLanguage()) ? "hu" : "en";
    }

    /**
     * Saves the language for the next start. The running UI keeps its current language.
     *
     * @param language "hu" or "en".
     * @return true on success, false on error.
     */
    public static boolean setLanguage(String language) {
        Preferences.userRoot().put(PREF_LANGUAGE_KEY, language);
        try {
            Preferences.userRoot().flush();
            return true;
        } catch (BackingStoreException e) {
            return false;
        }
    }

    public static String get(String key) {
        return BUNDLE.getString(key);
    }

    /** Returns the text for key with {0}, {1}, ... replaced by args. */
    public static String format(String key, Object... args) {
        return MessageFormat.format(get(key), args);
    }
}
