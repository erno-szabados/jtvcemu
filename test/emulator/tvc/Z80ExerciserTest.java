package emulator.tvc;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;

import org.junit.Test;

public class Z80ExerciserTest {

    /**
     * Runs the full ZEXDOC suite, which takes a few minutes on the emulator.
     * The path comes from the zexdoc.com system property; see the README.
     */
    @Test(timeout = 900000)
    public void zexdocPasses() throws IOException {
        String path = System.getProperty("zexdoc.com", "lib/zexdoc.com");
        File file = new File(path);
        assertTrue("ZEXDOC binary not found at " + file.getPath() + "; see README", file.isFile());
        assertTrue("ZEXDOC reported failures; see the output above",
                new Z80Exerciser().run(file.getPath()));
    }
}
