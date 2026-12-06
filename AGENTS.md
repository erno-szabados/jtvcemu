Notes for AI agents working in this repository
==============================================

Boot behaviour
--------------
The TVC does not go straight to the BASIC interpreter. After reset the ROM plays a
boot animation and then waits for a keypress. Until a key is pressed the CPU sits in
a keyboard wait loop, so a headless run that only steps the CPU will look idle.
Press a key (or inject one through the keyboard matrix) before sending commands such
as LOAD. Do not assume a fixed T-state count for the animation; wait for the ROM to
reach the keyboard wait loop instead.

Headless testing
----------------
- The GUI cannot be used from tests. TVC.run() needs an audio device (Sound.Open).
  Step the CPU directly instead: call reset(true) through reflection, set z80.t = 0,
  then loop z80.interrupt() when screen.getCursorInt() == 0, z80.run(), screen.run().
  Interrupt when screen.getCursorInt() == 0 || sound.isIntPending(), as TVC.run() does.
  Sound interrupts are a separate source from the CRTC cursor; out (07h) clears both.
- ROM files are loaded as classpath resources (/rom/...), so run with the repo root
  on the classpath (for example -cp build:.).
- Keys go through Keyboard.setMatrix(KeyEvent code, pressed). Hold each key for about
  0.15 s of emulated time (468750 T-states); the ROM reads the matrix in its interrupt handler.
- emulator/tvc/Headless.java runs a .cas without the GUI: it waits for the ROM idle loop, presses Enter,
  loads the file, types RUN, and prints the clock rate and audio counters. From build/:
  java -Djava.awt.headless=true -cp .:.. emulator.tvc.Headless ../testprog/backto85.cas 20


Build and test
--------------
- `ant` compiles into build/ (default target). `ant dist` writes dist/tvc.jar with the ROM
  files included. `ant run` builds and starts the emulator. `ant tapecodec` writes
  dist/tapecodec.jar. `ant clean` removes build/ and dist/.
- `ant deb` builds a trimmed Debian package (dist/jtvc_<version>_amd64.deb) with jpackage:
  only the jar is packaged, the bundled runtime is jlinked down to java.desktop, and the
  desktop entry from packaging/jtvc.desktop plus jtvc.png (installed into the hicolor icon
  theme) and a /usr/bin/jtvc symlink are added by post-processing the .deb with dpkg-deb.
  Override app.version, deb.maintainer etc. with -D. Needs jpackage and dpkg-deb.
- Sources are UTF-8 and compiled with encoding UTF-8 (build.xml). Keep Java files in UTF-8 when editing or adding files.
- UI text comes from emulator/tvc/messages.properties (English) and messages_hu.properties, read through emulator/tvc/Messages.java. Add new strings to both files with the same key; MessagesTest fails if the key sets differ. The language is -Dtvc.lang if set, else the choice saved by the File > Language menu (java.util.prefs), else the JVM default locale. A menu change applies after restart. Keep the .properties files UTF-8 (Java 9+ reads them as UTF-8). Do not use single apostrophes in values, because Messages.format uses MessageFormat. build.xml copies the bundles into build/.
- `ant test` compiles test/ with release 8 and runs emulator.tvc.MC6845Test,
  Z80ExerciserTest and TapeCodecTest. It fails if lib/junit-4.13.2.jar or
  lib/hamcrest-core-1.3.jar is missing. Z80ExerciserTest needs lib/zexdoc.com (passed as
  -Dzexdoc.com) and takes a few minutes. Setup download commands are in README.md, Testing.
- The ZEXDOC run does not cover undocumented DD/FD-prefixed ALU operations on B/C/D/E/A
  with IX/IY. These are not implemented, and programs that use them halt the emulator.

Source map
----------
- emulator/tvc/TVC.java: machine setup and the main run loop.
- emulator/tvc/Z80.java: CPU. emulator/tvc/MC6845.java: CRT controller.
- emulator/tvc/Port.java: I/O ports, including the tape motor bits (port 05h).
- emulator/tvc/Keyboard.java: keyboard matrix (setMatrix).
- emulator/tvc/Sound.java: sound output and sound interrupt.
- emulator/tvc/TapeInput.java, TapeCodec.java: WAV tape input and tape codec.
- emulator/tvc/SDcard.java, SDcartridge.java: SD card images and the VT-DOS cartridge.
- emulator/tvc/GUI.java: Swing window, footer status, menus.
- emulator/tvc/Main.java: entry point (Main-Class in dist/tvc.jar).

Debugging and runtime options
-----------------------------
- Breakpoints: -Dtvc.break, -Dtvc.portbreak and -Dtvc.breakdelay. Usage is in README.md,
  Debugging. A hit writes registers, PC and the 16 bytes at PC to tvc.log.
- -Dtvc.audio.mixer selects the audio device at startup. See the headless notes above, since
  Sound.Open needs an audio device.

Open issues
--------------------------
- Fixed, pending GUI verification: double-clicking the tape file name in the chooser threw
  ArrayIndexOutOfBoundsException (index 100, length 100) in Sound.run(). Cause: TVC.start()
  created a second emulator thread on every dialog. The fix makes TVC own a single emulator
  thread. Other threads send work through TVC.post()/TVC.runOnEmulator(), and pause is
  TVC.setPaused(). Confirm that the tape, SD, and load/save dialogs work in the GUI.
- The VT-DOS disk workflow (SD image 0/1 with VTDOS_CR.BIN) has not been tested end to end.
  Verify it with a blank image and a small file before relying on it.

TVC reference material
----------------------
- The original manuals are not in the repo. The Hungarian manuals are scanned PDFs, and the
  English chunks in lib/manuals/ are a local, uncommitted machine translation. Like lib/, the
  folder is gitignored. Copy it in from the local manual store if it is missing.
- lib/manuals/tvcrom/ is the ROM manual (disassembly and commentary). lib/manuals/tvchardver/
  is the hardware manual (Z80A, 6845, memory map, I/O, tape). Chapter file names are in English.
- Read a chapter for orientation only. Its text is unverified, and its listings can contain
  OCR errors. Grep for an address (for example "CB73") and read the narrow line range.
- Check any address, routine or byte you rely on against the ROM binaries in rom/ (disassemble
  or dump the bytes at that address). The binaries are the authority, not the text.
- Source lines in each chapter name the Hungarian GLM-OCR chunk they were translated from.
  That chunk is not in the repo.
- There is an additional document describing some details of the cassette and disk file formats in manual/fileformats.txt
