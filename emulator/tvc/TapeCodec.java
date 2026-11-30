/**
 * $Id: $
 */
package emulator.tvc;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

/**
 * Converts between TVC cassette recordings (WAV) and CAS images.
 * Only non-buffered files are supported. The tape format is described in docs/cassette-loading.md.
 */
public final class TapeCodec {

    /** A file recovered from a tape recording, as a complete CAS image. */
    public static final class TapeFile {
        private final String name;
        private final byte[] cas;

        TapeFile(String name, byte[] cas) {
            this.name = name;
            this.cas = cas;
        }

        public String getName() {
            return name;
        }

        public byte[] getCas() {
            return cas;
        }
    }

    public static final int SAMPLE_RATE = 44100;
    private static final int SYNC_BYTE = 0x6A;
    private static final int HEADER_BLOCK = 0xFF;
    private static final int DATA_BLOCK = 0x00;
    private static final int SECTOR_SIZE = 256;
    private static final int MAX_SECTORS = 255;
    private static final int MAX_NAME_LENGTH = 10;
    private static final int CAS_HEADER_SIZE = FileIO.UPM_NONBUFFERED_HEADER_SIZE;
    private static final int CRC_POLY = 0x1021;
    private static final int SEED_COUNT = 0x10000;
    private static final int MIN_LEADER_RUN = 3;

    private static final double LEADER_US = 470.0;
    private static final double SYNC_US = 736.0;
    private static final double ZERO_US = 552.0;
    private static final double ONE_US = 388.0;
    private static final char[] PERIOD_SYMBOLS = {'1', 'L', '0', 'S'};
    private static final double[] PERIOD_CENTRES = {ONE_US, LEADER_US, ZERO_US, SYNC_US};
    private static final double PERIOD_TOLERANCE = 0.12;
    private static final double HYSTERESIS = 0.3;
    private static final int HEADER_LEADER_PERIODS = 10240;
    private static final int DATA_LEADER_PERIODS = 5120;
    private static final int TRAILER_PERIODS = 5;
    private static final int HIGH_LEVEL = 0xE0;
    private static final int LOW_LEVEL = 0x20;

    private TapeCodec() {
    }

    /**
     * Decodes every non-buffered file found on a tape recording.
     *
     * @throws IOException if the WAV is unsupported or a block fails its CRC check
     */
    public static List<TapeFile> decode(byte[] wavBytes) throws IOException {
        Wav wav = parseWav(wavBytes);
        List<Block> blocks = parseBlocks(extractBlocks(classifyPeriods(wav)));
        List<TapeFile> files = new ArrayList<TapeFile>();
        FileAssembly current = null;
        for (Block block : blocks) {
            if (block.type == HEADER_BLOCK) {
                if (current != null) {
                    files.add(current.finish());
                }
                current = new FileAssembly(block);
            } else if (current != null) {
                current.addData(block);
            }
        }
        if (current != null) {
            files.add(current.finish());
        }
        return files;
    }

    /**
     * Encodes a non-buffered CAS image as a mono 8-bit WAV recording at 44100 Hz.
     *
     * @param name tape file name, at most 10 characters
     */
    public static byte[] encodeWav(byte[] cas, String name) {
        return encodeWav(cas, name, 0);
    }

    /** Encodes with the given CRC seed. The ROM always uses seed 0; other seeds are for tests. */
    static byte[] encodeWav(byte[] cas, String name, int seed) {
        if (cas.length < FileIO.UPM_HEADER_NONBUFFERED_DATA_START
                || (cas[FileIO.UPM_HEADER_FILETYPE_OFFSET] & 0xFF) != FileIO.FILETYPE_NONBUFFERED) {
            throw new IllegalArgumentException("Only non-buffered CAS images are supported");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Tape file name longer than " + MAX_NAME_LENGTH + " characters");
        }
        int prgSize = (cas[FileIO.UPM_HEADER_NONBUFFERED_SIZE_LO] & 0xFF)
                | (cas[FileIO.UPM_HEADER_NONBUFFERED_SIZE_HI] & 0xFF) << 8;
        int dataEnd = FileIO.UPM_HEADER_NONBUFFERED_DATA_START + prgSize;
        if (dataEnd > cas.length) {
            throw new IllegalArgumentException("CAS image shorter than its size field");
        }
        byte[] casHeader = Arrays.copyOfRange(cas, FileIO.UPM_HEADER_NONBUFFERED_ID,
                FileIO.UPM_HEADER_NONBUFFERED_DATA_START);
        byte[] nameBytes = name.getBytes(StandardCharsets.US_ASCII);
        byte[] headerData = new byte[1 + nameBytes.length + CAS_HEADER_SIZE];
        headerData[0] = (byte) nameBytes.length;
        System.arraycopy(nameBytes, 0, headerData, 1, nameBytes.length);
        System.arraycopy(casHeader, 0, headerData, 1 + nameBytes.length, CAS_HEADER_SIZE);

        TapeWriter writer = new TapeWriter();
        List<byte[]> headerSectors = new ArrayList<byte[]>();
        headerSectors.add(headerData);
        writer.leader(HEADER_LEADER_PERIODS);
        writer.period(SYNC_US);
        writer.bytes(makeBlock(HEADER_BLOCK, FileIO.FILETYPE_NONBUFFERED, headerSectors, false, seed));
        writer.leader(TRAILER_PERIODS);

        if (prgSize > 0) {
            byte[] payload = Arrays.copyOfRange(cas, FileIO.UPM_HEADER_NONBUFFERED_DATA_START, dataEnd);
            List<byte[]> sectors = new ArrayList<byte[]>();
            for (int off = 0; off < payload.length; off += SECTOR_SIZE) {
                sectors.add(Arrays.copyOfRange(payload, off, Math.min(payload.length, off + SECTOR_SIZE)));
            }
            if (sectors.size() > MAX_SECTORS) {
                throw new IllegalArgumentException("File too large for a single tape block");
            }
            writer.leader(DATA_LEADER_PERIODS);
            writer.period(SYNC_US);
            writer.bytes(makeBlock(DATA_BLOCK, FileIO.FILETYPE_NONBUFFERED, sectors, true, seed));
            writer.leader(TRAILER_PERIODS);
        }
        return wavFile(writer.toByteArray());
    }

    /** Writes a CRC-CCITT block with the given seed: sync byte through end mark, CRC appended low byte first. */
    private static byte[] makeBlock(int type, int fileType, List<byte[]> sectors, boolean fileEnds, int seed) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0);
        out.write(SYNC_BYTE);
        out.write(type);
        out.write(fileType);
        out.write(0);
        out.write(sectors.size());
        for (int i = 0; i < sectors.size(); i++) {
            byte[] data = sectors.get(i);
            int sectorStart = out.size();
            out.write(type == HEADER_BLOCK ? 0 : i + 1);
            out.write(data.length & 0xFF);
            out.write(data, 0, data.length);
            out.write(fileEnds && i == sectors.size() - 1 ? 0xFF : 0);
            int eof = out.size() - 1;
            byte[] raw = out.toByteArray();
            int coverStart = i == 0 ? 1 : sectorStart;
            int crc = crc16(seed, raw, coverStart, eof + 1);
            out.write(crc & 0xFF);
            out.write(crc >> 8);
        }
        return out.toByteArray();
    }

    static Wav parseWav(byte[] d) throws IOException {
        if (d.length < 12 || !"RIFF".equals(ascii(d, 0, 4)) || !"WAVE".equals(ascii(d, 8, 4))) {
            throw new IOException("Not a WAV file");
        }
        ByteBuffer bb = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        int format = 0;
        int channels = 0;
        int rate = 0;
        int bits = 0;
        int dataStart = -1;
        int dataLength = 0;
        long p = 12;
        while (p + 8 <= d.length && dataStart < 0) {
            String id = ascii(d, (int) p, 4);
            long len = bb.getInt((int) p + 4) & 0xFFFFFFFFL;
            int body = (int) p + 8;
            if ("fmt ".equals(id)) {
                format = bb.getShort(body) & 0xFFFF;
                channels = bb.getShort(body + 2) & 0xFFFF;
                rate = bb.getInt(body + 4);
                bits = bb.getShort(body + 14) & 0xFFFF;
            } else if ("data".equals(id)) {
                dataStart = body;
                dataLength = (int) Math.min(len, d.length - body);
            }
            p = body + len + (len & 1);
        }
        if (dataStart < 0 || channels == 0 || rate <= 0
                || (format != 1 && format != 0xFFFE) || (bits != 8 && bits != 16)) {
            throw new IOException("Unsupported WAV format: only 8/16-bit PCM is supported");
        }
        int bytesPerSample = bits / 8;
        int frameSize = bytesPerSample * channels;
        int frames = dataLength / frameSize;
        double[] samples = new double[frames];
        for (int i = 0; i < frames; i++) {
            double sum = 0;
            for (int c = 0; c < channels; c++) {
                int off = dataStart + i * frameSize + c * bytesPerSample;
                if (bytesPerSample == 1) {
                    sum += ((d[off] & 0xFF) - 128) / 128.0;
                } else {
                    sum += bb.getShort(off) / 32768.0;
                }
            }
            samples[i] = sum / channels;
        }
        return new Wav(rate, samples);
    }

    /** Converts the recording into a symbol string: one symbol per half-period-pair (period). */
    private static String classifyPeriods(Wav wav) {
        boolean[] high = digitize(wav.samples);
        StringBuilder symbols = new StringBuilder();
        int previousRise = -1;
        for (int i = 0; i < high.length; i++) {
            if (high[i] && (i == 0 || !high[i - 1])) {
                if (previousRise >= 0) {
                    symbols.append(classifyPeriod((i - previousRise) * 1e6 / wav.rate));
                }
                previousRise = i;
            }
        }
        return symbols.toString();
    }

    /** Turns analogue samples into a digital level using hysteresis around the mean. */
    static boolean[] digitize(double[] s) {
        double mean = 0;
        for (double x : s) {
            mean += x;
        }
        mean /= Math.max(1, s.length);
        double peak = 0;
        for (double x : s) {
            peak = Math.max(peak, Math.abs(x - mean));
        }
        double high = mean + HYSTERESIS * peak;
        double low = mean - HYSTERESIS * peak;
        boolean[] levels = new boolean[s.length];
        boolean state = false;
        for (int i = 0; i < s.length; i++) {
            if (!state && s[i] > high) {
                state = true;
            } else if (state && s[i] < low) {
                state = false;
            }
            levels[i] = state;
        }
        return levels;
    }

    private static char classifyPeriod(double us) {
        int best = 0;
        for (int i = 1; i < PERIOD_CENTRES.length; i++) {
            if (Math.abs(us - PERIOD_CENTRES[i]) < Math.abs(us - PERIOD_CENTRES[best])) {
                best = i;
            }
        }
        return Math.abs(us - PERIOD_CENTRES[best]) <= PERIOD_TOLERANCE * PERIOD_CENTRES[best]
                ? PERIOD_SYMBOLS[best] : '?';
    }

    /** Splits the symbol stream at sync periods, ending each block at a run of leader periods. */
    private static List<byte[]> extractBlocks(String symbols) {
        List<byte[]> raws = new ArrayList<byte[]>();
        StringBuilder bits = null;
        boolean corrupt = false;
        int leaders = 0;
        for (int i = 0; i < symbols.length(); i++) {
            char c = symbols.charAt(i);
            if (c == 'L') {
                leaders++;
                if (leaders == MIN_LEADER_RUN) {
                    finishBlock(bits, corrupt, raws);
                    bits = null;
                    corrupt = false;
                }
                continue;
            }
            leaders = 0;
            if (c == 'S') {
                finishBlock(bits, corrupt, raws);
                bits = new StringBuilder();
                corrupt = false;
            } else if (bits != null) {
                if (c == '0' || c == '1') {
                    bits.append(c);
                } else {
                    corrupt = true;
                }
            }
        }
        finishBlock(bits, corrupt, raws);
        return raws;
    }

    /** Bits arrive least significant first. */
    private static void finishBlock(StringBuilder bits, boolean corrupt, List<byte[]> out) {
        if (bits == null || corrupt) {
            return;
        }
        byte[] raw = new byte[bits.length() / 8];
        for (int i = 0; i < raw.length; i++) {
            int value = 0;
            for (int k = 0; k < 8; k++) {
                if (bits.charAt(i * 8 + k) == '1') {
                    value |= 1 << k;
                }
            }
            raw[i] = (byte) value;
        }
        out.add(raw);
    }

    private static List<Block> parseBlocks(List<byte[]> raws) {
        List<Block> blocks = new ArrayList<Block>();
        for (byte[] raw : raws) {
            Block block = parseBlock(raw);
            if (block != null) {
                blocks.add(block);
            }
        }
        return blocks;
    }

    private static Block parseBlock(byte[] raw) {
        if (raw.length < 6 || (raw[1] & 0xFF) != SYNC_BYTE) {
            return null;
        }
        int type = raw[2] & 0xFF;
        int sectorCount = raw[5] & 0xFF;
        if ((type != HEADER_BLOCK && type != DATA_BLOCK) || sectorCount == 0) {
            return null;
        }
        Block block = new Block(type, raw[3] & 0xFF, raw);
        int pos = 6;
        for (int s = 0; s < sectorCount; s++) {
            if (pos + 2 > raw.length) {
                return null;
            }
            int length = raw[pos + 1] & 0xFF;
            if (length == 0) {
                length = SECTOR_SIZE;
            }
            int eof = pos + 2 + length;
            if (eof + 2 >= raw.length) {
                return null;
            }
            block.sectors.add(new Sector(pos + 2, length, eof, s == 0 ? 1 : pos));
            pos = eof + 3;
        }
        return block;
    }

    /**
     * Returns the CRC seeds that fit the block, limited to {@code allowed} when it is not null. Seed 0 is tried
     * first, since the ROM always uses it. The full search runs only when seed 0 does not fit.
     */
    private static BitSet matchingSeeds(Block block, BitSet allowed) {
        BitSet seeds = new BitSet(SEED_COUNT);
        if (sectorsMatch(0, block)) {
            seeds.set(0);
        }
        if (allowed != null) {
            seeds.and(allowed);
        }
        if (seeds.isEmpty()) {
            seeds = validSeeds(block);
            if (allowed != null) {
                seeds.and(allowed);
            }
        }
        return seeds;
    }

    /**
     * Returns the CRC seeds (the ROM's CRC start value) for which every sector of the block checks out.
     */
    private static BitSet validSeeds(Block block) {
        BitSet seeds = new BitSet(SEED_COUNT);
        Sector first = block.sectors.get(0);
        int stored = storedCrc(block.raw, first);
        for (int seed = 0; seed < SEED_COUNT; seed++) {
            if (crc16(seed, block.raw, first.coverStart, first.eof + 1) == stored
                    && sectorsMatch(seed, block)) {
                seeds.set(seed);
            }
        }
        return seeds;
    }

    private static boolean sectorsMatch(int seed, Block block) {
        for (Sector sector : block.sectors) {
            if (crc16(seed, block.raw, sector.coverStart, sector.eof + 1) != storedCrc(block.raw, sector)) {
                return false;
            }
        }
        return true;
    }

    private static int storedCrc(byte[] raw, Sector sector) {
        return (raw[sector.eof + 1] & 0xFF) | (raw[sector.eof + 2] & 0xFF) << 8;
    }

    /** CRC-CCITT (polynomial 0x1021), bits processed least significant first as on tape. */
    private static int crc16(int seed, byte[] data, int from, int to) {
        int crc = seed;
        for (int i = from; i < to; i++) {
            int value = data[i] & 0xFF;
            for (int k = 0; k < 8; k++) {
                int feedback = ((crc >> 15) & 1) ^ ((value >> k) & 1);
                crc = ((crc << 1) ^ (feedback != 0 ? CRC_POLY : 0)) & 0xFFFF;
            }
        }
        return crc;
    }

    static byte[] wavFile(byte[] pcm) {
        ByteBuffer bb = ByteBuffer.allocate(44 + pcm.length).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        bb.putInt(36 + pcm.length);
        bb.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        bb.put("fmt ".getBytes(StandardCharsets.US_ASCII));
        bb.putInt(16);
        bb.putShort((short) 1);
        bb.putShort((short) 1);
        bb.putInt(SAMPLE_RATE);
        bb.putInt(SAMPLE_RATE);
        bb.putShort((short) 1);
        bb.putShort((short) 8);
        bb.put("data".getBytes(StandardCharsets.US_ASCII));
        bb.putInt(pcm.length);
        bb.put(pcm);
        return bb.array();
    }

    private static String ascii(byte[] d, int off, int len) {
        return new String(d, off, len, StandardCharsets.US_ASCII);
    }

    static final class Wav {
        final int rate;
        final double[] samples;

        Wav(int rate, double[] samples) {
            this.rate = rate;
            this.samples = samples;
        }
    }

    private static final class Sector {
        final int dataStart;
        final int length;
        final int eof;
        final int coverStart;

        Sector(int dataStart, int length, int eof, int coverStart) {
            this.dataStart = dataStart;
            this.length = length;
            this.eof = eof;
            this.coverStart = coverStart;
        }
    }

    private static final class Block {
        final int type;
        final int fileType;
        final byte[] raw;
        final List<Sector> sectors = new ArrayList<Sector>();

        Block(int type, int fileType, byte[] raw) {
            this.type = type;
            this.fileType = fileType;
            this.raw = raw;
        }
    }

    /** Collects the blocks of one tape file and builds its CAS image. */
    private static final class FileAssembly {
        private final String name;
        private final int copyProtect;
        private final byte[] casHeader;
        private final int prgSize;
        private final ByteArrayOutputStream payload = new ByteArrayOutputStream();
        private BitSet seeds;

        FileAssembly(Block header) throws IOException {
            Sector sector = header.sectors.get(0);
            byte[] raw = header.raw;
            int nameLength = raw[sector.dataStart] & 0xFF;
            if (sector.length < 1 + nameLength + CAS_HEADER_SIZE) {
                throw new IOException("Tape header too short");
            }
            name = ascii(raw, sector.dataStart + 1, nameLength);
            if (header.fileType != FileIO.FILETYPE_NONBUFFERED) {
                throw new IOException("Buffered tape files are not supported: " + name);
            }
            casHeader = Arrays.copyOfRange(raw, sector.dataStart + 1 + nameLength,
                    sector.dataStart + 1 + nameLength + CAS_HEADER_SIZE);
            prgSize = (casHeader[2] & 0xFF) | (casHeader[3] & 0xFF) << 8;
            copyProtect = header.raw[4] & 0xFF;
            seeds = matchingSeeds(header, null);
            if (seeds.isEmpty()) {
                throw new IOException("CRC error in header of " + name);
            }
        }

        void addData(Block block) throws IOException {
            seeds = matchingSeeds(block, seeds);
            if (seeds.isEmpty()) {
                throw new IOException("CRC error in data block of " + name);
            }
            for (Sector sector : block.sectors) {
                payload.write(block.raw, sector.dataStart, sector.length);
            }
        }

        TapeFile finish() throws IOException {
            if (payload.size() < prgSize) {
                throw new IOException("Tape file " + name + " is incomplete");
            }
            return new TapeFile(name, buildCas(copyProtect, casHeader, payload.toByteArray(), prgSize));
        }

        private static byte[] buildCas(int copyProtect, byte[] casHeader, byte[] payload, int prgSize) {
            int total = FileIO.UPM_HEADER_SIZE + CAS_HEADER_SIZE + prgSize;
            int blocks = total / FileIO.UPM_BLOCK_SIZE;
            byte[] cas = new byte[total];
            cas[FileIO.UPM_HEADER_FILETYPE_OFFSET] = (byte) FileIO.FILETYPE_NONBUFFERED;
            cas[FileIO.UPM_HEADER_COPYPROTECT_OFFSET] = (byte) copyProtect;
            cas[FileIO.UPM_HEADER_BLOCK_NUMBER_OFFSET_LO] = (byte) blocks;
            cas[FileIO.UPM_HEADER_BLOCK_NUMBER_OFFSET_HI] = (byte) (blocks >> 8);
            cas[FileIO.UPM_HEADER_LAST_BLOCK_BYTES] = (byte) (total % FileIO.UPM_BLOCK_SIZE);
            System.arraycopy(casHeader, 0, cas, FileIO.UPM_HEADER_SIZE, CAS_HEADER_SIZE);
            System.arraycopy(payload, 0, cas, FileIO.UPM_HEADER_NONBUFFERED_DATA_START, prgSize);
            return cas;
        }
    }

    /** Builds the pulse train: each period is one full square-wave cycle, starting with a rising edge. */
    private static final class TapeWriter {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();
        private double position;

        void period(double us) {
            double end = position + us * SAMPLE_RATE / 1e6;
            int from = (int) Math.round(position);
            int to = (int) Math.round(end);
            int half = from + (to - from) / 2;
            for (int i = from; i < to; i++) {
                out.write(i < half ? HIGH_LEVEL : LOW_LEVEL);
            }
            position = end;
        }

        void leader(int periods) {
            for (int i = 0; i < periods; i++) {
                period(LEADER_US);
            }
        }

        void bytes(byte[] data) {
            for (byte b : data) {
                for (int k = 0; k < 8; k++) {
                    period(((b >> k) & 1) != 0 ? ONE_US : ZERO_US);
                }
            }
        }

        byte[] toByteArray() {
            return out.toByteArray();
        }
    }

    /**
     * Usage:
     * <pre>
     *   TapeCodec wav2cas recording.wav outdir
     *   TapeCodec cas2wav file.cas recording.wav   (or an existing outdir: writes outdir/file.wav)
     * </pre>
     */
    public static void main(String[] args) throws IOException {
        if (args.length == 3 && "wav2cas".equals(args[0])) {
            File outDir = new File(args[2]);
            if (!outDir.isDirectory() && !outDir.mkdirs()) {
                throw new IOException("Cannot create " + outDir);
            }
            int index = 0;
            for (TapeFile file : decode(Files.readAllBytes(new File(args[1]).toPath()))) {
                index++;
                String fileName = index + "-" + file.getName().replaceAll("[^A-Za-z0-9._-]", "_") + ".CAS";
                Files.write(new File(outDir, fileName).toPath(), file.getCas());
                System.out.println("Wrote " + fileName);
            }
        } else if (args.length == 3 && "cas2wav".equals(args[0])) {
            String base = new File(args[1]).getName();
            int dot = base.lastIndexOf('.');
            if (dot > 0) {
                base = base.substring(0, dot);
            }
            String name = base.toUpperCase().replaceAll("[^A-Z0-9._-]", "_");
            name = name.substring(0, Math.min(name.length(), MAX_NAME_LENGTH));
            byte[] cas = Files.readAllBytes(new File(args[1]).toPath());
            File out = new File(args[2]);
            if (out.isDirectory()) {
                out = new File(out, base + ".wav");
            }
            Files.write(out.toPath(), encodeWav(cas, name));
            System.out.println("Wrote " + out);
        } else {
            System.err.println("Usage: TapeCodec wav2cas <recording.wav> <outdir>");
            System.err.println("       TapeCodec cas2wav <file.cas> <recording.wav|outdir>");
            System.exit(1);
        }
    }
}
