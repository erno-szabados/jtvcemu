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

Tape loading (open issues)
--------------------------
- The tape position is zeroed at WAV insertion. Playback runs while the motor (port 05h bits 6-7)
  is on: motor-off pauses it, motor-on resumes from the current position (see TapeInput.java and
  Port.java). If the motor is already running at insertion, playback starts immediately.
  Reset does not touch the tape (matches hardware).
- The autoloader (CENTAURY) shows Searching / Reading: CENTAURY, then the animation, then keeps
  loading. The load now completes without CRC errors (earlier System error 234 came from the
  motor-restart bug). The end state fills the screen with red vertical bars, probably a separate
  screen or program issue, not tape. No "ok" appears for autoloader programs.
- Generated WAVs (cas2wav) used to fail with CRC error 234. Cause: the sound interrupt fired 8 x N T
  after a divider reset (port 5Bh) instead of 16 x N T, so the ROM's ei;halt bit-timing sync did not
  wait. Fixed in Sound.java; see docs/cassette-loading.md section 10.
- The footer status shows [T] (tape loaded), [C:MM:SS] (tape position) and [M1]/[M2] (motor on).
- TODO: tell the user in the status bar when a reset leaves the tape position unchanged.
- Open bug: double-clicking the tape file name in the chooser sometimes throws
  ArrayIndexOutOfBoundsException (index 100, length 100) in Sound.run(), killing the TVC thread
  (probable race with the sound thread). Not investigated yet.
- Footer status jumped when the motor indicator appeared or vanished, because the label width
  followed its text. The label is now fixed to the widest status text (GUI.java). Not yet
  confirmed in the GUI.
