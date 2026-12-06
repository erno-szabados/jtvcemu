# JAVA TVC Emulator

**jtvcemu** is an emulator for the Videoton TV-Computer (TVC), a Hungarian home computer from the 1980s.

![Screenshot](docs/screenshot.png)

## Features

- Emulates the core TVC hardware
- SD Card support
- MC6845 CRT controller emulation
- VTDOS ROM emulation
- Printer output to a file (LPRINT)
- Fullscreen mode and screen scaling at preset sizes
- Improved keyboard handling
- Improved Z80 CPU emulation

## Getting Started

### Prerequisites

- Java Development Kit (JDK) 8 or higher

### Building

The project uses Apache Ant (see `build.xml` at the project root). You need:

- Apache Ant (https://ant.apache.org/bindownload.cgi)
- A JDK 8 or higher

From the project root:

```sh
ant           # compile into build/
ant dist      # build dist/tvc.jar
ant run       # build and start the emulator
ant clean     # remove build/ and dist/
```

### Running

After compiling, you can run the emulator from the command line:

```sh
java -jar dist/tvc.jar
```

### Debugging

Breakpoints are set with system properties; values are hex, comma separated:

```sh
java -Dtvc.break=0xc261 -jar tvc.jar        # stop before executing at PC 0xC261
java -Dtvc.portbreak=06&3c -jar tvc.jar     # stop only when a port 06 write sets bits 5-2 (amplitude)
java -Dtvc.break=0x0383 -Dtvc.breakdelay=10 -jar tvc.jar  # arm breakpoints 10 s after startup
```

### Audio output device

Select the output device, sampling rate and buffer length in the **Sound → Sound Settings...** menu. The settings are saved in the user preferences and applied immediately (or when emulation resumes after a pause).

The `tvc.audio.mixer` system property overrides the saved device at startup. Pass the exact mixer name as shown in the device list:

```
java -Dtvc.audio.mixer="NVidia [plughw:1,3]" -jar tvc.jar
```

When a breakpoint is hit, emulation stops and the registers, the PC, and the 16 bytes at PC are written to the log (`tvc.log`). A port breakpoint without a mask stops on any write to that port.

### Printer output

Characters sent to the printer port (for example by `LPRINT`) are written to a file. Choose it in the **Printer → Output file...** menu. New characters are appended to the file, and the choice is saved in the user preferences and reopened at startup. Use **Printer → Disconnect printer** to stop writing; while disconnected, printer output is discarded.

The emulated printer is always ready, so programs never wait for it. The printer port does not emulate a printer's control codes; the file receives the raw bytes.

### SD card images and VT-DOS

The emulated SD cartridge mounts a file as the contents of an SD card, which VT-DOS uses as a floppy-style disk. To use it:

1. Enable VT-DOS. This loads `VTDOS_CR.BIN` into the cartridge ROM. With VT-DOS disabled, the cartridge ROM is cleared.
2. Choose **File → Open SD image 0** (or **image 1**) and select the image file. Emulation pauses while the dialog is open.
3. Work with the files from VT-DOS on the TVC, as with a floppy.

Image types:

- `.dsk`: a FAT12 floppy image (360K or 720K), as described in `docs/fileformats.txt`. The emulator patches the FAT boot signature in sector 0 so the volume is recognized.
- `.img` and other files: a raw SD card image, used as-is.

Because the image is an ordinary file, you can edit it on the PC after closing the emulator. The `.CAS` tape format can be stored on such a disk to move programs from the PC to the TVC.

The VT-DOS disk workflow has not been tested end to end. Try it with a blank image and a small file before relying on it.

### Testing

The Z80 CPU is tested with the ZEXDOC instruction exerciser, run on the emulated CPU through JUnit 4. Setup, once:

```sh
mkdir -p lib
curl -L -o lib/junit-4.13.2.jar https://repo1.maven.org/maven2/junit/junit/4.13.2/junit-4.13.2.jar
curl -L -o lib/hamcrest-core-1.3.jar https://repo1.maven.org/maven2/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar
curl -L -o lib/zexdoc.com https://raw.githubusercontent.com/agn453/ZEXALL/master/zexdoc.com
```

`zexdoc.com` is GPL-licensed, so it is kept out of the repository. `ant test` runs the quick unit tests (MC6845Test, TapeCodecTest). The slow Z80 ZEXDOC run is separate:

```sh
ant test-z80
```

The run takes a few minutes and prints one line per ZEXDOC group. To use a different binary, pass `-Dzexdoc.com=/path/to/zexdoc.com`.

Known gap: the emulator does not implement all undocumented DD/FD-prefixed instructions (mainly ALU operations on B/C/D/E/A with IX/IY). ZEXDOC does not exercise them, so `ant test-z80` passes without covering them. Programs that use these opcodes will halt the emulator.

## Status

The project is under sporadic development.

There is little contribution from me, but I published the code for the public good.
Recent updates include:

- SD Card support
- MC6845 emulation
- VTDOS ROM support
- Enhanced graphics/display features
- Improved keyboard and CPU emulation

## Contribution

Contributions are welcome! Please open issues or pull requests for bug fixes, features, or suggestions.

If you use an AI coding agent, see [AGENTS.md](AGENTS.md) for build, test, and debugging notes.

## Emulator License
Copyright 2003-2025  Gabor Hoffer, Erno Szabados, Pal Sebestyen

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.

## ROM License

The TVC ROM is copyrighted by Videoton Zrt.: https://www.videoton.hu/


## Acknowledgments

- MC6845 CRTC emulation is based on original VHDL code by Mike Stirling (2011)
- The original authors
- http://tvc.homeserver.hu/
---

*For more details, refer to the source code and commit history.*
