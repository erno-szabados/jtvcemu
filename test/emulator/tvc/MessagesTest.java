package emulator.tvc;

import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.PropertyResourceBundle;
import org.junit.Test;

public class MessagesTest {

    private static Set<String> keys(String resource) throws IOException {
        try (InputStream in = MessagesTest.class.getResourceAsStream(resource)) {
            assertTrue("missing " + resource, in != null);
            PropertyResourceBundle bundle = new PropertyResourceBundle(new InputStreamReader(in, StandardCharsets.UTF_8));
            Set<String> keys = new HashSet<String>(Collections.list(bundle.getKeys()));
            return keys;
        }
    }

    @Test
    public void hungarianBundleHasEveryEnglishKey() throws IOException {
        Set<String> english = keys("/emulator/tvc/messages.properties");
        Set<String> hungarian = keys("/emulator/tvc/messages_hu.properties");
        Set<String> missing = new HashSet<String>(english);
        missing.removeAll(hungarian);
        assertTrue("missing Hungarian keys: " + missing, missing.isEmpty());
        Set<String> extra = new HashSet<String>(hungarian);
        extra.removeAll(english);
        assertTrue("Hungarian-only keys: " + extra, extra.isEmpty());
    }
}
