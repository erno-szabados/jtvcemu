package emulator.tvc;

/**
 * $Id: $
 */

/**
 *
 * TODO argument processing.
 */
public class Main {
    public static void main(String[] argv) {
        Logging.init();
        GUI surface = new GUI();
        Logging.close();
    }
}
