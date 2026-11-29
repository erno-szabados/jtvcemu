# Cassette (tape) loading: key findings

This note summarizes what has been established about the TVC cassette format,
the ROM routines that read it, and the CRC. It is meant for anyone who needs
to change cassette loading or to write a CAS/WAV converter.

Sources:

- `docs/fileformats.txt` (user-provided, Hungarian): tape timing, block layout, CAS header.
- `docs/casettefuncs.txt` and `docs/casfuncs-rom.txt` (user-provided): cassette jump table, CAS-OPEN routine.
- `testprog/CENTAURY_eredeti_8bit_wav.wav`: original 8-bit tape recording, used as the reference.
- `testprog/CENTAURY.CAS`: CAS file that the reference tape contains.
- `rom/TVC12_D7.BIN`: disassembled with `z80dasm`. Routine addresses below use the
  ROM address (`F77Bh`). In the disassembly listing the same code appears 0xE000 lower
  (`177Bh`), so the listing is not at the ROM address.

## 1. Hardware interface

From the user's hardware notes (not yet implemented in the emulator):

| Function | Port | Detail |
|---|---|---|
| Tape out | `50h` | Writing toggles a flip-flop; the level is the output signal. |
| Tape in | `59h` bit 5 | Input level. |
| Motors | `05h` bits 6-7 | Motor control. |

The ROM bit reader at `F919h` polls port `59h` directly (`in a,(59h)` / `and 20h`).
Port `58h` is the keyboard matrix row. The ROM reads it during tape operations
(`in a,(58h)` at `1A66` in the z80dasm listing) and tests bits 3-4 (`18h`) as a
break-key check. A clear result jumps to `F8E6h`. The tape-in bit is not on port `58h`.

Port `05h` is written with bits 6-7 preserved from the shadow at `0B12h`
(`and 0C0h` / `or ...` / `out (05h),a`, for example listing `12C7`–`12D3`). The low bits
are the sound/pitch control, so the motor bits are the preserved high bits. Port `50h`
is written with the tape-output value at listing `1A6F`.

## 2. Signal timing

Measured on the original 8-bit recording (44100 Hz, 8-bit unsigned mono).
Times are full cycle periods between same-direction edges.

| Element | Period | Frequency |
|---|---|---|
| Leader (header block) | 470 µs x 10240 | about 2128 Hz |
| Leader (data block) | 470 µs x 5120 | about 2128 Hz |
| Sync pulse | about 736–750 µs (one period) | about 1340 Hz |
| Bit 0 | about 552 µs (cluster 540–570) | about 1812 Hz |
| Bit 1 | about 388 µs (cluster 385–395) | about 2577 Hz |
| Trailer | 470 µs x 5 | |

Bit 0 and bit 1 are distinguished by period length. Use a classifier with the
thresholds between the clusters, not fixed sample counts. Other period values
seen in the measurements (around 450–480 µs) were not explained and should be
checked before relying on the thresholds.

Bytes are sent least significant bit first. The ROM bit reader (`F919h`) builds
a byte with `rr h`, which confirms this.

## 3. Block layout

Every block starts with a blank byte `00`, then the sync byte `6Ah`.

**Header block** (one sector, sector number `00`):

```
6A  blocktype=FF  filetype(11h non-buffered | 01h buffered)  copyprotect
    sectorcount=01  sectornumber=00  bytecount=19h
    namelen  name...  00  ...  EOF  CRC_lo  CRC_hi
```

**Data block** (blocktype `00`), one or more sectors:

```
6A  blocktype=00  filetype  copyprotect  sectorcount
  per sector:  sectornumber (from 01)  bytecount (00 = 256)  data...  EOF  CRC_lo  CRC_hi
```

- EOF byte is `FFh` on the last sector of the file and `00h` otherwise.
- Non-buffered files: one header block plus at most one data block.
- Buffered files: one header block plus zero or more data blocks.

The header's 25 data bytes in `CENTAURY` are `08 "CENTAURY" 00 01 14 01 FF 00...`.
The bytes after the name are not all confirmed. In particular the 2-byte length
field has not been matched to the CAS size (`0x66FA`). Treat that field as
unverified until it is checked against a second file.

## 4. CAS file layout

- Bytes `0x00–0x7F`: UPM header. `0x00` file type (`01` or `11`), `0x01` copy
  protect, `0x02–0x03` block count, `0x04` byte count of the last block.
- Bytes `0x80–0x8F`: non-buffered header. `0x81` program type (`01` program,
  `00` data), `0x82–0x83` size (lo, hi), `0x84` autorun (`FF` = autorun).
  `0x8F` version.
- Bytes `0x90` onward: payload. `CENTAURY.CAS` (26624 bytes) has the payload from `0x90`.

`FileIO.loadCAS` currently skips the 128-byte UPM header and copies the rest
straight into memory. It does not read tape data.

## 5. CRC

The CRC is verified by the ROM. It is CRC-CCITT with these parameters.

- Polynomial `1021h`, MSB first, no input or output reflection.
- The register is updated once per received bit:

```
fb  = (crc >> 15) ^ bit
crc = (crc << 1) ^ (fb ? 0x1021 : 0)     (16-bit)
```

The ROM does this in `FAF7h`. Its `jr nc` skips the `scf` on the no-feedback
path, so the low bit is only set through the feedback XOR. Earlier versions of
this analysis got that wrong.

**Coverage:**

- For the first sector of a block, the register starts with the sync byte `6Ah`
  and runs through the sector's EOF byte.
- For later sectors, the register is reloaded with the seed before the sector number,
  so each sector is checked on its own.
- The stored CRC is compared low byte first (`crc == CRC_hi << 8 | CRC_lo`).

**Seed:** the seed comes from the system variable `0B6Fh` (`OB6F`), loaded by
`F829h`/`F864h`. It is zeroed by the STOP handler at `F445h` when a read is stopped.

Observed seeds in `CENTAURY_eredeti_8bit_wav.wav` (each file's header and data
block share one seed):

| File | Header block | Data block | Seed |
|---|---|---|---|
| 1 | block 0 | block 1 | `0000h` |
| 2 | block 2 | block 3 | `00FFh` |
| 3 | block 4 | block 5 | `0063h` |
| 4 | block 6 | block 7 | `0009h` |

The seed is not the previous block's CRC. The source of the seed (the system
variable value at the time of reading) is not established.

**How the seed was found:** for each block, all 65536 seeds were tested
against every sector of that block. The seed that fits every sector was kept.
A single-sector header can match more than one seed, so the header seed is
confirmed by the data block after it.

**Result:** every sector of all 8 blocks verifies with its file seed (120 sectors).

## 6. ROM routines (main code, `rom/TVC12_D7.BIN`)

| Address | Role |
|---|---|
| `F3FA` | CAS jump-table entry 03: CAS-CRTE/OPEN. Read and write open. |
| `F41E` | Open loop: reads blocks until the requested name matches. |
| `F439` | Calls the block reader. |
| `F445` | STOP handling: clears `OB6F`, marks no file open. |
| `F495` | Sets the file type from the block (`F495` subtracts `11h`; `00` = non-buffered). |
| `F4CF` | Open for writing. Checks write-protect and file-open state. |
| `F77B` | Block reader: sync, block type, sector count, sector loop. |
| `F826`–`F87F` | Blank byte, CRC seed load, sync check, file type, sector number and byte count. |
| `F8FD`, `F901` | Read-error and byte-count-error paths. |
| `F919` | Byte reader: 8 bits, LSB first, calls `FAF7` per bit. |
| `F938` | Sample-time loop for one bit. |
| `F969` | Helper: reads port `58h`. |
| `FAF7` | Per-bit CRC step. |

System variables used by the cassette code:

| Variable | Meaning |
|---|---|
| `OB6B` | File type setting from the system variable. |
| `OB6D` | Write-protect flag for the open file (cleared on open). |
| `OB6F` | CRC seed (word). |
| `OBF3` | File type of the file being opened. |
| `OBF4` | File name, up to `10h` characters. |
| `OD05` | Bytes still to read. |
| `OD09` | Bytes left in the current sector (word). |
| `OD0B` | Current error code. |
| `OD0C` | Write-protect flag read from the block. |
| `OD0D` | Expected sector number. |
| `OD13` | Open-in-progress flag and expected block type. |
| `OD14` | File type of the open file. |
| `0C05` | Read buffer. Length-prefixed name, then data. |

Error codes used by the open routine (from `docs/casfuncs-rom.txt`):
`EBh` (file already open), `E6h` (write-protected), `F5h` (CTRL+ESC pressed).

## 7. Errors and the SAVE failure (`system error 169`)

- Cassette error codes `E5h`–`ECh` (from `docs/casettefuncs.txt`) do not include 169.
- Error 169 (`A9h`) is raised by the VTDOS/SYS layer, not the tape routines.
  The chain runs `E9FBh` → `FBEEh` → `E8C7h`, and `E9FBh` only accepts device
  codes `50h` and `60h`.
- So the `tape:` device path must be implemented before `SAVE "tape:..."` can work.

## 8. Known gaps

- Buffered files (`filetype 01`) are not tested. Only non-buffered files
  (`11`) were in the reference recording.
- The meaning of the 2-byte length field and the other header fields after the name is unconfirmed.
- The writing side (CAS-CRTE, `F4CF`) has not been traced.
- Port `50h` (tape out) is still a no-op in the emulator. Tape-in (`59h` bit 5) is wired to `TapeInput`.
- The timing thresholds are from one recording. Other recordings may need different tolerances.

## 9. Reference implementation status

`emulator/tvc/TapeCodec.java` implements the format. It decodes an 8-bit or
16-bit PCM WAV into CAS images, and encodes a non-buffered CAS as an 8-bit
44100 Hz WAV:

```
java -cp build emulator.tvc.TapeCodec wav2cas <recording.wav> <outdir>
java -cp build emulator.tvc.TapeCodec cas2wav <file.cas> <recording.wav>
```

The CRC seed is found by searching all 65536 values on the first sector and
intersecting the results with the later blocks of the same file. The decoder
stops at the size in the CAS header. Buffered files are rejected. Tests are in
`test/emulator/tvc/TapeCodecTest.java`. The CAS block count and last-block byte
follow the reference images: the count is `size / 128` (full blocks), and the
last-block byte is the remainder.

Verified against the 8-bit recording: all four files decode byte-exact to the
reference `N-*.cas` files, and each survives a CAS → WAV → CAS round trip.

The emulator plays a WAV back through `TapeInput` (T-state to sample mapping at
`CPU_HZ = 3125000`). Port `59h` bit 5 reports the level, and port `05h` bits 6–7
start and pause playback.

## 10. Resolved: `CASIO.wav` CRC error (system error 234)

`cas2wav` output (`CASIO.wav`, `CENTAURY_FROMCAS.WAV`) loaded with CRC error 234 after
about 10 s of tape read, although the WAVs were correct (another emulator loads them).
The cause was the sound interrupt timing in `Sound.java`, not the encoder.

How the ROM times a bit (`F938`):

- After each bit the ROM reads port `5Bh`, which clears the sound frequency divider.
- The next call runs `ei; halt` and waits for the sound interrupt. That interrupt is the time
  reference: the pulse is measured from it, and `E` counts about 48 T per pass.
- This only works if the interrupt arrives later than the ROM's own work between the divider
  reset and the `ei` (about 300 T per bit, up to about 550 T at a byte boundary).

The emulator raised the interrupt on the rising edge of divider bit 3, i.e. 8 x (4096 - pitch)
after the reset. The tape routine uses pitch `FDC`, so that is 288 T, shorter than the ROM's work.
The interrupt was already pending at `ei`, the halt did not wait, and `E` depended on how long
the ROM spent between bits. The first bit of every byte measured about 4 counts short, and
a 0-bit that fell under the threshold read as 1.

The hardware (and MAME's TVC sound device) raises the interrupt once per tone period, so the first
one comes `16 x (4096 - pitch)` T (576 T here) after a divider reset. `Sound.run` now sets the
interrupt request on the 4-bit divider wrap-around instead. `SoundTest` covers it.

Verified: `CASIO.wav` and `CENTAURY_FROMCAS.WAV` load completely; the original recording loads as before.
