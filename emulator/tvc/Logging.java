package emulator.tvc;

import java.io.IOException;
import java.util.logging.FileHandler;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Routes java.util.logging output to tvc.log. Until init() is called the JDK default console handler applies.
 */
public final class Logging {

    public static final String TVC_LOGFILE = "tvc.log";
    public static final String LEVEL_PROPERTY = "tvc.log.level";
    private static final int LIMIT_BYTES = 5 * 1024 * 1024;

    private static FileHandler fileHandler;

    private Logging() {
    }

    public static void init() {
        Logger root = Logger.getLogger("");
        for (Handler handler : root.getHandlers()) {
            root.removeHandler(handler);
        }
        try {
            fileHandler = new FileHandler(TVC_LOGFILE, LIMIT_BYTES, 1, false);
        } catch (IOException ioe) {
            System.err.println(ioe);
            return;
        }
        fileHandler.setFormatter(new Formatter() {
            @Override
            public String format(LogRecord record) {
                return String.format("%1$tH:%1$tM:%1$tS.%1$tL %2$s%n", record.getMillis(), formatMessage(record));
            }
        });
        root.addHandler(fileHandler);
        root.setLevel(levelFromProperty());
    }

    private static Level levelFromProperty() {
        String name = System.getProperty(LEVEL_PROPERTY);
        if (name == null) {
            return Level.INFO;
        }
        try {
            return Level.parse(name.trim().toUpperCase());
        } catch (IllegalArgumentException iae) {
            return Level.INFO;
        }
    }

    public static void close() {
        if (fileHandler != null) {
            fileHandler.close();
        }
    }
}
