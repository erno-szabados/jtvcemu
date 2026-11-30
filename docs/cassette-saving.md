# Cassette (tape) saving: key findings

This note records how the TVC ROM writes a cassette, so that the emulator can
capture a `SAVE "tape:..."` and turn it back into a CAS image or WAV. It
complements [cassette-loading.md](./cassette-loading.md), which covers the read
side and the file format. The ROM listings below come from `rom/TVC12_D7.BIN`
(origin `E000h`) and `rom/TVC12_D3.BIN` (origin `E000h`), disassembled with
`z80dasm -a -l`.

## 1. Write path in the ROM

| Address | Role |
|---|---|
| `F4CF` | Open for write. Checks write-protect and file-open state, sets the file type and name variables. |
| `F985`–`F9CD` | Block writer setup. Initialises the tape ports, then emits the leader, the sync pulse, the sync byte `6Ah`, and the block fields. |
| `F9D5`–`FA3C` | Data sector loop. Each byte goes through `sub_fa3dh`. |
| `FA31` | Leader: `djnz` loop of `sub_fa5dh` calls, with the count in `C`. |
| `FA3D` | Byte writer: 8 bits, LSB first (`rrc c`). Per bit it sends two half-cycles and updates the CRC. |
| `FA4F` | Half-cycle selector. Picks the level constant from bit 7 of `C`. |
| `FA5D`, `FA62` | Leader and sync half-cycle entry points. |
| `FA65` | Half-cycle body: break-key check, `ei` / `halt`, `out (50h),a`, `out (04h),a`, `out (07h),a`, then `F956`. |
| `FA7C` | Writer setup: clears ports `58h`–`5Bh`, `04h`, `03h`, `05h`, and sound `70h`/`71h`. |
| `FAF7` | Per-bit CRC step. Shared with the read side (see [cassette-loading.md](./cassette-loading.md)). |
| `F956` | Helper. Optionally writes port `00h` (from `OBF0h`), then re-checks the break key on port `58h`. |

## 2. Each half-cycle is interrupt-paced

For every half-cycle the ROM does:

1. `in a,(58h)` and `and 18h`. Zero jumps to the break handler at `F8E6h`.
2. `ei` / `halt`. It waits for the sound interrupt.
3. `out (50h),a`. This is the tape-out toggle.
4. `out (04h),a` with the bit constant. Port `04h` sets the pitch low byte.
5. `out (07h),a`. Acknowledges the interrupt.

So the time between successive `out (50h)` writes is one tone period. The
tape output changes level at each write, and the level value itself seems not
to matter. The `A` written to `50h` is `58h & 18h`, which looks like a toggle.
This still needs confirming in the emulator.

## 3. Bit constants and timing

Port `05h` is written with low nibble `F`, so the pitch is `F00h | constant`.
A tone period is `16 × (4096 − pitch)` T-states.

| Element | Constant | Pitch | Half-cycle | Full cycle (+ ROM overhead) | Doc value |
|---|---|---|---|---|---|
| Leader | `D6h` | `FD6h` | 672 T (215 µs) | 430 µs + ≈40 µs | 470 µs |
| Bit 1 | `DEh` | `FDEh` | 544 T (174 µs) | 348 µs + ≈40 µs | 388 µs |
| Bit 0 | `CEh` | `FCEh` | 800 T (256 µs) | 512 µs + ≈40 µs | 552 µs |
| Sync | `BCh` | `FBCh` | 1088 T (348 µs) | 696 µs + ≈40 µs | 736–750 µs |

The ≈40 µs overhead per cycle is the ROM work between the sound interrupt and the
next toggle. It explains the doc values from [cassette-loading.md](./cassette-loading.md),
section 2. Bits are sent LSB first, as on the read side.

## 4. Block layout on write

The writer emits, in order:

1. Leader: `D6h` half-cycles, `B = 00h` (256 loops) times `C` outer loops. `C = 14h`
   when `OE32h` is zero, and `C = 28h` otherwise (`F98D`–`F999`).
2. Sync: two `BCh` half-cycles (one full sync period).
3. Sync byte `6Ah`, block type, file type, copy-protect, sector count, then the
   per-sector bytes and CRC. The CRC is seeded from `0B6Fh` (see section 4a).
4. Trailer: `B = 05h`, `C = 01h` (5 full periods).

The sector writes use the same `sub_fa3dh` byte writer as the read side, so the CRC
rules in [cassette-loading.md](./cassette-loading.md), section 5 apply to writing too.

## 4a. CRC seed

The per-bit CRC step `FAF7` works on the shadow register `HL'`. The block writer
(`F9A5`, and again at `F9D6` for the data sector) loads `HL'` from the 16-bit word at
`0B6Fh` before emitting the block fields. The read side loads it the same way
(`F82A`, `F864`).

Every store to `0B6Fh` in `TVC12_D7.BIN` writes `0000h`:

| Address | Code | Context |
|---|---|---|
| `F448` | `ld hl,0000h` / `ld (0B6Fh),hl` | Routine at `F445` |
| `F58F` | `ld hl,0000h` / `ld (0B6Fh),hl` | Routine at `F58C` |
| `F71D` | `ld hl,0000h` / `ld (0B6Fh),hl` | Setup in `F707`–`F725` |

Nothing writes a non-zero value there, and the CRC result is never stored back.
The seed is therefore always `0000h` for ROM-written tapes. The encoder uses seed 0
(`TapeCodec.encodeWav`, `crc16(0, ...)`).

This was established by static disassembly. It has not yet been checked by decoding
a tape with a non-zero seed. The label `muddle` used in discussion is not a symbol
in the ROM; the address is `0B6Fh`.

## 5. Leader count (open question)

`FA31` runs `C` outer iterations of `B = 256` inner iterations, and each inner
iteration makes two `out (50h)` toggles. The header leader is therefore
`20 × 256 × 2 = 10240` toggles, which is 5120 full periods. The current encoder
(`TapeCodec.encodeWav`) writes `HEADER_LEADER_PERIODS = 10240` full periods, which
is twice as long. The decoder accepts either count, so this has not caused a
decode failure. The count should be checked against the reference WAV
`testprog/CENTAURY_eredeti_8bit_wav.wav` before the encoder or the doc is changed.

## 6. Error 169 on `SAVE "tape:..."` (resolved by the recording path)

`cassette-loading.md`, section 7, says `E9FBh` only accepts device codes `50h`
and `60h`. Reading the listing, `E9FB` is a helper (`sub_e9fbh`) that sets a flag
and sends to device `50h` through `sub_fbeeh`. The device-code checks are at
`E8B5`–`E8D0` in `TVC12_D3.BIN` (`cp 50h`).

The emulator now records port `50h` toggles (`TapeOutput`). A GUI session saved a
small BASIC program with Start/Stop tape recording, and the resulting WAV loaded
with `LOAD` after trimming leading silence. The recording renders from the first
toggle, so the silence before the ROM starts writing is no longer included.

The footer has a tape deck. Rec starts recording and changes to "Stop rec", which
opens the save dialog. Play latches playback: the tape runs only while the ROM has a
tape motor on (port `05h`, bits 6–7), so the ROM's motor control decides when it moves.
Stop releases Play and pauses. Rew and FF move the position back or forward by 10
seconds, clamped to the tape. Load opens the tape chooser when no tape is inserted and
changes to Eject once one is loaded. The Load/Eject button's tooltip shows the loaded
WAV file. Play, Stop, Rew and FF are enabled only when a tape is inserted. Eject releases
Play. A motor-off from the ROM pauses playback but keeps the Play latch, so the next
motor-on resumes it. The position counter advances only while the tape streams and stops
at the end of the tape. While recording, it advances only while a motor is on.

## 7. Implications for the emulator

- Port `50h` writes must be captured with `cpu.t` at the moment of the write.
  The interrupt pacing then gives the correct tone spacing without extra modelling.
- The captured levels can be rendered to 44100 Hz samples and passed to the
  existing `TapeCodec` decoder. The ROM's CRC seed is always `0000h` (section 4a),
  so `TapeCodec` tries seed 0 first for each block. It runs the full 65,536-seed
  search only when seed 0 does not fit, which keeps non-standard tapes readable.
- The output format is a WAV recording, which round-trips through `TapeCodec`.
