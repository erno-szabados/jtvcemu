package emulator.tvc;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Receives the characters sent to the TVC printer port. Each character is appended to
 * the output file as a raw byte. With no output file set, characters are discarded.
 */
public class Printer {
    private static final Logger LOG = Logger.getLogger(Printer.class.getName());
    private OutputStream out;
    private File file;

    /**
     * Sets the output file, appending to it if it exists. The previous output is closed first.
     *
     * @throws IOException if the file cannot be opened for writing; the printer stays disconnected
     */
    public synchronized void setOutputFile(File f) throws IOException {
        disconnect();
        out = new FileOutputStream(f, true);
        file = f;
    }

    /** Closes the output file and discards further characters until a new file is set. */
    public synchronized void disconnect() {
        if (out != null) {
            try {
                out.close();
            } catch (IOException e) {
                LOG.log(Level.WARNING, "Closing printer output failed", e);
            }
            out = null;
            file = null;
        }
    }

    public synchronized File getOutputFile() {
        return file;
    }

    /** Writes one character and flushes it, so the file is current after each LPRINT byte. */
    public synchronized void print(int ch) {
        if (out == null) {
            return;
        }
        try {
            out.write(ch);
            out.flush();
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Printer output failed", e);
        }
    }
}
