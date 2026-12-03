package emulator.tvc;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Localized UI text from messages.properties (English) and messages_hu.properties.
 * The locale is the JVM default; -Dtvc.lang=hu (or another language tag) overrides it.
 */
public final class Messages {
    private static final String BUNDLE_NAME = "emulator.tvc.messages";
    private static final ResourceBundle BUNDLE = ResourceBundle.getBundle(BUNDLE_NAME, selectLocale());

    private Messages() {
    }

    private static Locale selectLocale() {
        String tag = System.getProperty("tvc.lang");
        return tag == null ? Locale.getDefault() : Locale.forLanguageTag(tag);
    }

    public static String get(String key) {
        return BUNDLE.getString(key);
    }

    /** Returns the text for key with {0}, {1}, ... replaced by args. */
    public static String format(String key, Object... args) {
        return MessageFormat.format(get(key), args);
    }
}
