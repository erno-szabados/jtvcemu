/** $Id: $ */
package emulator.tvc;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.io.IOException;
import java.util.List;
import java.util.Random;

import org.junit.Test;

public class TapeCodecTest {

    private static byte[] casImage(byte[] payload) {
        byte[] cas = new byte[FileIO.UPM_HEADER_NONBUFFERED_DATA_START + payload.length];
        cas[FileIO.UPM_HEADER_FILETYPE_OFFSET] = (byte) FileIO.FILETYPE_NONBUFFERED;
        cas[FileIO.UPM_HEADER_BLOCK_NUMBER_OFFSET_LO] = (byte) (cas.length / FileIO.UPM_BLOCK_SIZE);
        cas[FileIO.UPM_HEADER_LAST_BLOCK_BYTES] = (byte) (cas.length % FileIO.UPM_BLOCK_SIZE);
        cas[FileIO.UPM_HEADER_NONBUFFERED_ID + 1] = 0x01;
        cas[FileIO.UPM_HEADER_NONBUFFERED_SIZE_LO] = (byte) payload.length;
        cas[FileIO.UPM_HEADER_NONBUFFERED_SIZE_HI] = (byte) (payload.length >> 8);
        System.arraycopy(payload, 0, cas, FileIO.UPM_HEADER_NONBUFFERED_DATA_START, payload.length);
        return cas;
    }

    private static void assertRoundTrip(int size) throws IOException {
        byte[] payload = new byte[size];
        new Random(size).nextBytes(payload);
        byte[] cas = casImage(payload);

        List<TapeCodec.TapeFile> files = TapeCodec.decode(TapeCodec.encodeWav(cas, "TEST"));

        assertEquals(1, files.size());
        assertEquals("TEST", files.get(0).getName());
        assertArrayEquals(cas, files.get(0).getCas());
    }

    @Test
    public void roundTripPayloadFitsOneSector() throws IOException {
        assertRoundTrip(1);
    }

    @Test
    public void roundTripPayloadFillsExactSectors() throws IOException {
        assertRoundTrip(256);
    }

    @Test
    public void roundTripPayloadSpansSectors() throws IOException {
        assertRoundTrip(1000);
    }

    @Test
    public void nonZeroCrcSeedDecodesThroughFullSearch() throws IOException {
        byte[] payload = new byte[300];
        new Random(7).nextBytes(payload);
        byte[] cas = casImage(payload);

        List<TapeCodec.TapeFile> files = TapeCodec.decode(TapeCodec.encodeWav(cas, "TEST", 0x1234));

        assertEquals(1, files.size());
        assertArrayEquals(cas, files.get(0).getCas());
    }

    @Test(expected = IllegalArgumentException.class)
    public void encodeRejectsBufferedImage() {
        byte[] cas = casImage(new byte[16]);
        cas[FileIO.UPM_HEADER_FILETYPE_OFFSET] = (byte) FileIO.FILETYPE_BUFFERED;
        TapeCodec.encodeWav(cas, "TEST");
    }

    @Test
    public void recordedToggleTimesDecodeToOriginalTape() throws IOException {
        byte[] payload = new byte[300];
        new Random(7).nextBytes(payload);
        byte[] cas = casImage(payload);

        boolean[] levels = TapeCodec.digitize(TapeCodec.parseWav(TapeCodec.encodeWav(cas, "TEST")).samples);
        TapeOutput out = new TapeOutput(0, true);
        boolean level = false;
        for (int i = 0; i < levels.length; i++) {
            if (levels[i] != level) {
                out.toggle(i * TapeInput.CPU_HZ / TapeCodec.SAMPLE_RATE);
                level = levels[i];
            }
        }

        List<TapeCodec.TapeFile> files = TapeCodec.decode(out.toWav());

        assertEquals(1, files.size());
        assertEquals("TEST", files.get(0).getName());
        assertArrayEquals(cas, files.get(0).getCas());
    }

    @Test
    public void tapeResumesFromPositionAfterMotorStop() {
        // One T-state per sample, so sample index equals T-states played
        boolean[] levels = new boolean[10];
        levels[2] = true;
        TapeInput tape = new TapeInput((int) TapeInput.CPU_HZ, levels);
        tape.start(0);
        assertEquals(true, tape.levelAt(2));
        tape.pause(2);
        assertEquals(false, tape.levelAt(2));
        tape.start(100);
        assertEquals(true, tape.levelAt(100));
        assertEquals(false, tape.levelAt(101));
    }

    @Test
    public void seekClampsToTapeLength() {
        TapeInput tape = new TapeInput(100, new boolean[100]);
        tape.seek(0, 5 * TapeInput.CPU_HZ);
        assertEquals(TapeInput.CPU_HZ, tape.positionT(0));
        tape.seek(0, -10 * TapeInput.CPU_HZ);
        assertEquals(0, tape.positionT(0));
    }
}
