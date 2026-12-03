/** $Id: $ */
package emulator.tvc;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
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

    @Test
    public void eightBitUnsignedWavIsCentredOnSilence() throws IOException {
        byte[] data = {0, (byte) 128, (byte) 255, (byte) 192};
        ByteBuffer bb = ByteBuffer.allocate(44 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + data.length);
        bb.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        bb.put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
        bb.putShort((short) 1).putShort((short) 1).putInt(8000).putInt(8000).putShort((short) 1).putShort((short) 8);
        bb.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(data.length).put(data);

        double[] samples = TapeCodec.parseWav(bb.array()).samples;

        assertEquals(4, samples.length);
        assertEquals(-1.0, samples[0], 0.0);
        assertEquals(0.0, samples[1], 0.0);
        assertEquals(127 / 128.0, samples[2], 1e-9);
        assertEquals(0.5, samples[3], 0.0);
    }

    @Test
    public void oneBitPcmWavIsUnpackedMostSignificantBitFirst() throws IOException {
        byte[] data = {(byte) 0xA5};
        ByteBuffer bb = ByteBuffer.allocate(44 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + data.length);
        bb.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        bb.put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
        bb.putShort((short) 1).putShort((short) 1).putInt(44100).putInt(5512).putShort((short) 1).putShort((short) 1);
        bb.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(data.length).put(data);

        double[] samples = TapeCodec.parseWav(bb.array()).samples;

        assertEquals(8, samples.length);
        double[] expected = {1, -1, 1, -1, -1, 1, -1, 1};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], samples[i], 0.0);
        }
    }

    @Test
    public void stereoWavIsRejectedWithClearMessage() throws IOException {
        assertStereoRejected(8);
        assertStereoRejected(1);
    }

    private static void assertStereoRejected(int bits) throws IOException {
        byte[] data = {0};
        ByteBuffer bb = ByteBuffer.allocate(44 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + data.length);
        bb.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        bb.put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
        bb.putShort((short) 1).putShort((short) 2).putInt(44100).putInt(44100 * bits / 8)
                .putShort((short) (bits / 8 * 2)).putShort((short) bits);
        bb.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(data.length).put(data);
        try {
            TapeCodec.parseWav(bb.array());
            fail("stereo " + bits + "-bit WAV was accepted");
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().startsWith("Stereo WAV files are not supported"));
        }
    }

    @Test
    public void speedScaleFollowsStretchedLeader() {
        List<Double> periods = new ArrayList<Double>();
        for (int i = 0; i < 600; i++) {
            periods.add(470.0 * 1.1);
        }
        for (int i = 0; i < 100; i++) {
            periods.add(i % 2 == 0 ? 388.0 : 552.0);
        }
        assertEquals(1.1, TapeCodec.speedScale(periods), 0.001);
    }

    @Test
    public void speedScaleIsNominalWithoutLeader() {
        List<Double> periods = new ArrayList<Double>();
        for (int i = 0; i < 1000; i++) {
            periods.add(i % 2 == 0 ? 388.0 : 552.0);
        }
        assertEquals(1.0, TapeCodec.speedScale(periods), 0.0);
    }

    @Test
    public void debounceRemovesShortGlitchesOnly() {
        boolean[] raw = new boolean[20];
        raw[3] = true;
        for (int i = 10; i < 20; i++) {
            raw[i] = true;
        }
        boolean[] out = TapeCodec.debounce(raw, 3);
        assertEquals(false, out[3]);
        assertEquals(false, out[4]);
        assertEquals(true, out[12]);
    }

    private static boolean[] levelsOf(byte[] wav) throws IOException {
        double[] samples = TapeCodec.parseWav(wav).samples;
        boolean[] levels = new boolean[samples.length];
        for (int i = 0; i < levels.length; i++) {
            levels[i] = samples[i] > 0;
        }
        return levels;
    }

    private static byte[] oneBitWav(boolean[] levels) {
        byte[] data = new byte[(levels.length + 7) / 8];
        for (int i = 0; i < levels.length; i++) {
            if (levels[i]) {
                data[i / 8] |= 0x80 >> (i % 8);
            }
        }
        ByteBuffer bb = ByteBuffer.allocate(44 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + data.length);
        bb.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        bb.put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
        bb.putShort((short) 1).putShort((short) 1).putInt(44100).putInt(5512).putShort((short) 1).putShort((short) 1);
        bb.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(data.length).put(data);
        return bb.array();
    }

    private static boolean[] inverted(boolean[] levels) {
        boolean[] out = new boolean[levels.length];
        for (int i = 0; i < levels.length; i++) {
            out[i] = !levels[i];
        }
        return out;
    }

    /** Delays the rising edge of every short pulse, as a fixed slicing level does to weak high-frequency pulses. */
    private static boolean[] withDisplacedRisingEdges(boolean[] levels) {
        boolean[] out = levels.clone();
        for (int i = 1; i < levels.length; i++) {
            if (levels[i] && !levels[i - 1]) {
                int end = i;
                while (end < levels.length && levels[end]) {
                    end++;
                }
                if (end - i < 10) {
                    for (int k = i; k < i + 3; k++) {
                        out[k] = false;
                    }
                }
            }
        }
        return out;
    }

    private static void assertOneBitDecodes(boolean[] levels, byte[] cas) throws IOException {
        List<TapeCodec.TapeFile> files = TapeCodec.decode(oneBitWav(levels));

        assertEquals(1, files.size());
        assertArrayEquals(cas, files.get(0).getCas());
    }

    @Test
    public void oneBitTapeDecodesInEitherPolarityWithDisplacedEdges() throws IOException {
        byte[] payload = new byte[600];
        new Random(7).nextBytes(payload);
        byte[] cas = casImage(payload);
        boolean[] levels = levelsOf(TapeCodec.encodeWav(cas, "TEST"));

        assertOneBitDecodes(levels, cas);
        assertOneBitDecodes(inverted(levels), cas);
        assertOneBitDecodes(withDisplacedRisingEdges(levels), cas);
        assertOneBitDecodes(inverted(withDisplacedRisingEdges(levels)), cas);
    }

    @Test
    public void shortLeaderRunsBetweenDataSymbolsBecomeBits() {
        List<Double> periods = new ArrayList<Double>();
        for (double us : new double[] {552, 490, 552, 450, 552}) {
            periods.add(us);
        }
        assertEquals("00010", TapeCodec.resolveShortLeaders(new StringBuilder("0L0L0"), periods, 1.0));
        assertEquals("0LLL0", TapeCodec.resolveShortLeaders(new StringBuilder("0LLL0"), periods, 1.0));
        assertEquals("LLL00", TapeCodec.resolveShortLeaders(new StringBuilder("LLL00"), periods, 1.0));
    }

    @Test
    public void speedScaleAveragesQuantizedLeaderPeriods() {
        List<Double> periods = new ArrayList<Double>();
        double sum = 0;
        for (int i = 0; i < 600; i++) {
            double us = (i % 10 < 3 ? 20 : 21) * 1e6 / 44100;
            periods.add(us);
            if (i < 512) {
                sum += us;
            }
        }
        assertEquals(sum / 512 / 470.0, TapeCodec.speedScale(periods), 1e-9);
    }

    /** Writes an unbuffered file whose header sector holds the name and {@code extra} more bytes, but no file header. */
    private static byte[] shortHeaderTape(String name, int extra, byte[] payload) {
        byte[] header = new byte[1 + name.length() + extra];
        header[0] = (byte) name.length();
        System.arraycopy(name.getBytes(StandardCharsets.US_ASCII), 0, header, 1, name.length());
        List<byte[]> headerSectors = new ArrayList<byte[]>();
        headerSectors.add(header);
        List<byte[]> sectors = new ArrayList<byte[]>();
        for (int off = 0; off < payload.length; off += 256) {
            sectors.add(Arrays.copyOfRange(payload, off, Math.min(payload.length, off + 256)));
        }
        TapeCodec.TapeWriter writer = new TapeCodec.TapeWriter();
        writer.leader(10240);
        writer.period(736);
        writer.bytes(TapeCodec.makeBlock(0xFF, 0x11, headerSectors, false, 0));
        writer.leader(5);
        writer.leader(5120);
        writer.period(736);
        writer.bytes(TapeCodec.makeBlock(0x00, 0x11, sectors, true, 0));
        writer.leader(5);
        return TapeCodec.wavFile(writer.toByteArray());
    }

    @Test
    public void headerSectorWithoutFileHeaderTakesTypeAndSizeFromData() throws IOException {
        byte[] payload = new byte[600];
        new Random(3).nextBytes(payload);
        for (int extra = 0; extra <= 1; extra++) {
            List<TapeCodec.TapeFile> files = TapeCodec.decode(shortHeaderTape("DATA", extra, payload));

            assertEquals(1, files.size());
            assertEquals("DATA", files.get(0).getName());
            assertArrayEquals(casImage(payload), files.get(0).getCas());
        }
    }
}
