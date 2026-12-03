package emulator.tvc;

/*
 * Created on Jul 24, 2003
 *
 */
/**
 * @author gah
 *
 */
import java.awt.BorderLayout;
import java.awt.Button;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GraphicsEnvironment;
import java.awt.GraphicsDevice;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.image.*;
import java.io.File;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JLabel;
import javax.swing.Timer;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import java.util.logging.Logger;

public class GUI {
    private static final Logger LOG = Logger.getLogger(GUI.class.getName());

    public static final String FRAME_TITLE = Messages.get("frame.title");
    public static final String ACTIONCOMMAND_TRACE = "ACTIONCOMMAND_TRACE";
    public static final String ACTIONCOMMAND_PAUSE = "ACTIONCOMMAND_PAUSE";
    public static final String ACTIONCOMMAND_SAVE_BIN = "ACTIONCOMMAND_SAVE_BIN";
    public static final String ACTIONCOMMAND_LOAD_BIN = "ACTIONCOMMAND_LOAD_BIN";
    public static final String ACTIONCOMMAND_LOAD_CAS = "ACTIONCOMMAND_LOAD_CAS";
    public static final String ACTIONCOMMAND_INSERT_TAPE = "ACTIONCOMMAND_INSERT_TAPE";
    public static final String ACTIONCOMMAND_EJECT_TAPE = "ACTIONCOMMAND_EJECT_TAPE";
    public static final String ACTIONCOMMAND_START_TAPE_RECORDING = "ACTIONCOMMAND_START_TAPE_RECORDING";
    public static final String ACTIONCOMMAND_STOP_TAPE_RECORDING = "ACTIONCOMMAND_STOP_TAPE_RECORDING";
    public static final String ACTIONCOMMAND_PLAY_TAPE = "ACTIONCOMMAND_PLAY_TAPE";
    public static final String ACTIONCOMMAND_STOP_TAPE = "ACTIONCOMMAND_STOP_TAPE";
    public static final String ACTIONCOMMAND_REWIND_TAPE = "ACTIONCOMMAND_REWIND_TAPE";
    public static final String ACTIONCOMMAND_FORWARD_TAPE = "ACTIONCOMMAND_FORWARD_TAPE";
    public static final String ACTIONCOMMAND_OPEN_SD0 = "ACTIONCOMMAND_OPEN_SD0";
    public static final String ACTIONCOMMAND_OPEN_SD1 = "ACTIONCOMMAND_OPEN_SD1";
    public static final String ACTIONCOMMAND_RESET_COLD = "ACTIONCOMMAND_RESET_COLD";
    public static final String ACTIONCOMMAND_VTDOS_CARTRIDGE = "ACTIONCOMMAND_VTDOS_CARTRIDGE";
    public static final String ACTIONCOMMAND_MACHINE_PREFIX = "ACTIONCOMMAND_MACHINE_";
    public static final String ACTIONCOMMAND_RESET_WARM = "ACTIONCOMMAND_RESET_WARM";
    public static final String ACTIONCOMMAND_EXIT = "ACTIONCOMMAND_EXIT";
    public static final String ACTIONCOMMAND_SCALE_FAST = "ACTIONCOMMAND_SCALE_FAST";
    public static final String ACTIONCOMMAND_SCALE_SMOOTH = "ACTIONCOMMAND_SCALE_SMOOTH";
    public static final String ACTIONCOMMAND_PHOSPHOR = "ACTIONCOMMAND_PHOSPHOR";
    public static final String ACTIONCOMMAND_COLORKILL_ON = "ACTIONCOMMAND_COLORKILL_ON";
    public static final String ACTIONCOMMAND_COLORKILL_OFF = "ACTIONCOMMAND_COLORKILL_OFF";
    public static final String ACTIONCOMMAND_SCREENSIZE_05X = "ACTIONCOMMAND_SCREENSIZE_05X";
    public static final String ACTIONCOMMAND_SCREENSIZE_1X = "ACTIONCOMMAND_SCREENSIZE_1X";
    public static final String ACTIONCOMMAND_SCREENSIZE_2X = "ACTIONCOMMAND_SCREENSIZE_2X";
    public static final String ACTIONCOMMAND_FULLSCREEN = "ACTIONCOMMAND_FULLSCREEN";
    public static final String ACTIONCOMMAND_TRACE_ENABLE = "ACTIONCOMMAND_TRACE_ENABLE";
    public static final String ACTIONCOMMAND_ABOUT = "ACTIONCOMMAND_ABOUT";
    public static final String ACTIONCOMMAND_SOUND_SETTINGS = "ACTIONCOMMAND_SOUND_SETTINGS";
    public static final String ACTIONCOMMAND_PRINTER_OUTPUT = "ACTIONCOMMAND_PRINTER_OUTPUT";
    public static final String ACTIONCOMMAND_PRINTER_DISCONNECT = "ACTIONCOMMAND_PRINTER_DISCONNECT";
    public static final String ACTIONCOMMAND_LANGUAGE_PREFIX = "ACTIONCOMMAND_LANGUAGE_";
    public JFrame mainFrame, fullFrame;
    public Button start, stop, trace;
    public BorderLayout layout;
    public GridBagConstraints c;
    public TVC tvc;
    public Z80 z80;
    public Screen screen;
    public Memory mem;
    private MenuController menuController;
    private JMenuBar menuBar;
    private JMenuItem itemEnableButtons;
    private JPanel footer;
    /** Widest footer tape status text; the status label is fixed to its width so the footer does not jump. */
    private static final String TAPE_STATUS_WIDEST = "[T][C:99:59][M1][M2]";
    private JLabel tapeStatus;
    private Timer tapeStatusTimer;
    private JButton recButton;
    private JButton playButton;
    private JButton stopTapeButton;
    private JButton rewindButton;
    private JButton forwardButton;
    private JButton loadEjectButton;
    private JToggleButton pauseButton;
    private JToggleButton traceButton;
    private boolean FullScreen;

    public GUI() {
        tvc = new TVC(this);
        z80 = tvc.getZ80();
        screen = tvc.getScreen();
        initialize();
        tvc.start();
    }

    private void initialize() {
        menuController = new MenuController(this);
        // Menubar
        menuBar = new JMenuBar();
        JMenu fileMenu = new JMenu(Messages.get("menu.file"));
        JMenuItem itemSaveBin = new JMenuItem(Messages.get("file.saveBinary"));
        itemSaveBin.setActionCommand(ACTIONCOMMAND_SAVE_BIN);
        itemSaveBin.addActionListener(menuController);
        JMenuItem itemLoadBin = new JMenuItem(Messages.get("file.loadBinary"));
        itemLoadBin.setActionCommand(ACTIONCOMMAND_LOAD_BIN);
        itemLoadBin.addActionListener(menuController);
        fileMenu.add(itemSaveBin);
        fileMenu.add(itemLoadBin);
        fileMenu.addSeparator();
        JMenuItem itemLoadCas = new JMenuItem(Messages.get("file.loadCas"));
        itemLoadCas.setActionCommand(ACTIONCOMMAND_LOAD_CAS);
        itemLoadCas.addActionListener(menuController);
        fileMenu.add(itemLoadCas);
        JMenuItem itemInsertTape = new JMenuItem(Messages.get("file.insertTape"));
        itemInsertTape.setActionCommand(ACTIONCOMMAND_INSERT_TAPE);
        itemInsertTape.addActionListener(menuController);
        fileMenu.add(itemInsertTape);
        JMenuItem itemEjectTape = new JMenuItem(Messages.get("file.ejectTape"));
        itemEjectTape.setActionCommand(ACTIONCOMMAND_EJECT_TAPE);
        itemEjectTape.addActionListener(menuController);
        fileMenu.add(itemEjectTape);
        JMenuItem itemPlayTape = new JMenuItem(Messages.get("file.playTape"));
        itemPlayTape.setActionCommand(ACTIONCOMMAND_PLAY_TAPE);
        itemPlayTape.addActionListener(menuController);
        fileMenu.add(itemPlayTape);
        JMenuItem itemStopTape = new JMenuItem(Messages.get("file.stopTape"));
        itemStopTape.setActionCommand(ACTIONCOMMAND_STOP_TAPE);
        itemStopTape.addActionListener(menuController);
        fileMenu.add(itemStopTape);
        JMenuItem itemStartTapeRecording = new JMenuItem(Messages.get("file.startRecording"));
        itemStartTapeRecording.setActionCommand(ACTIONCOMMAND_START_TAPE_RECORDING);
        itemStartTapeRecording.addActionListener(menuController);
        fileMenu.add(itemStartTapeRecording);
        JMenuItem itemStopTapeRecording = new JMenuItem(Messages.get("file.stopRecording"));
        itemStopTapeRecording.setActionCommand(ACTIONCOMMAND_STOP_TAPE_RECORDING);
        itemStopTapeRecording.addActionListener(menuController);
        fileMenu.add(itemStopTapeRecording);
        fileMenu.addSeparator();
        JMenuItem itemOpenSD0 = new JMenuItem(Messages.get("file.openSd0"));
        itemOpenSD0.setActionCommand(ACTIONCOMMAND_OPEN_SD0);
        itemOpenSD0.addActionListener(menuController);
        fileMenu.add(itemOpenSD0);
        JMenuItem itemOpenSD1 = new JMenuItem(Messages.get("file.openSd1"));
        itemOpenSD1.setActionCommand(ACTIONCOMMAND_OPEN_SD1);
        itemOpenSD1.addActionListener(menuController);
        fileMenu.add(itemOpenSD1);
        fileMenu.addSeparator();
        JMenu languageMenu = new JMenu(Messages.get("menu.language"));
        ButtonGroup languageGroup = new ButtonGroup();
        for (String[] language : new String[][] {{"en", "English"}, {"hu", "Magyar"}}) {
            JRadioButtonMenuItem itemLanguage = new JRadioButtonMenuItem(language[1]);
            itemLanguage.setSelected(language[0].equals(Messages.getLanguage()));
            itemLanguage.setActionCommand(ACTIONCOMMAND_LANGUAGE_PREFIX + language[0]);
            itemLanguage.addActionListener(menuController);
            languageGroup.add(itemLanguage);
            languageMenu.add(itemLanguage);
        }
        fileMenu.add(languageMenu);
        fileMenu.addSeparator();
        JMenuItem itemExit = new JMenuItem(Messages.get("file.exit"));
        itemExit.setActionCommand(ACTIONCOMMAND_EXIT);
        itemExit.addActionListener(menuController);
        fileMenu.add(itemExit);

        JMenu machineMenu = new JMenu(Messages.get("menu.machine"));
        JMenuItem itemColdReset = new JMenuItem(Messages.get("machine.coldReset"));
        itemColdReset.setActionCommand(ACTIONCOMMAND_RESET_COLD);
        itemColdReset.addActionListener(menuController);
        JMenuItem itemWarmReset = new JMenuItem(Messages.get("machine.warmReset"));
        itemWarmReset.setActionCommand(ACTIONCOMMAND_RESET_WARM);
        itemWarmReset.addActionListener(menuController);
        machineMenu.add(itemColdReset);
        machineMenu.add(itemWarmReset);
        machineMenu.addSeparator();
        ButtonGroup machineGroup = new ButtonGroup();
        for (FileIO.Machine machine : FileIO.Machine.values()) {
            JRadioButtonMenuItem itemMachine = new JRadioButtonMenuItem(machine.label);
            itemMachine.setSelected(FileIO.getMachine() == machine);
            itemMachine.setActionCommand(ACTIONCOMMAND_MACHINE_PREFIX + machine.name());
            itemMachine.addActionListener(menuController);
            machineGroup.add(itemMachine);
            machineMenu.add(itemMachine);
        }
        machineMenu.addSeparator();
        JCheckBoxMenuItem itemVtdos = new JCheckBoxMenuItem(Messages.get("machine.vtdos"));
        itemVtdos.setSelected(FileIO.isVtdosEnabled());
        itemVtdos.setActionCommand(ACTIONCOMMAND_VTDOS_CARTRIDGE);
        itemVtdos.addActionListener(menuController);
        machineMenu.add(itemVtdos);

        JMenu screenMenu = new JMenu(Messages.get("menu.screen"));
        JMenuItem itemScaleFast = new JMenuItem(Messages.get("screen.scaleFast"));
        itemScaleFast.setActionCommand(ACTIONCOMMAND_SCALE_FAST);
        itemScaleFast.addActionListener(menuController);
        JMenuItem itemScaleSmooth = new JMenuItem(Messages.get("screen.scaleSmooth"));
        itemScaleSmooth.setActionCommand(ACTIONCOMMAND_SCALE_SMOOTH);
        itemScaleSmooth.addActionListener(menuController);
        screenMenu.add(itemScaleFast);
        screenMenu.add(itemScaleSmooth);
        screenMenu.addSeparator();
        JCheckBoxMenuItem itemPhosphor = new JCheckBoxMenuItem(Messages.get("screen.phosphor"));
        itemPhosphor.setSelected(screen.isPhosphorEnabled());
        itemPhosphor.setActionCommand(ACTIONCOMMAND_PHOSPHOR);
        itemPhosphor.addActionListener(menuController);
        screenMenu.add(itemPhosphor);
        screenMenu.addSeparator();
        JMenuItem itemColorKillOn = new JMenuItem(Messages.get("screen.colorOff"));
        itemColorKillOn.setActionCommand(ACTIONCOMMAND_COLORKILL_ON);
        itemColorKillOn.addActionListener(menuController);
        JMenuItem itemColorKillOff = new JMenuItem(Messages.get("screen.colorOn"));
        itemColorKillOff.setActionCommand(ACTIONCOMMAND_COLORKILL_OFF);
        itemColorKillOff.addActionListener(menuController);
        screenMenu.add(itemColorKillOn);
        screenMenu.add(itemColorKillOff);
        screenMenu.addSeparator();
        JMenuItem itemSize05x = new JMenuItem(Messages.get("screen.size05"));
        itemSize05x.setActionCommand(ACTIONCOMMAND_SCREENSIZE_05X);
        itemSize05x.addActionListener(menuController);
        JMenuItem itemSize1x = new JMenuItem(Messages.get("screen.size1"));
        itemSize1x.setActionCommand(ACTIONCOMMAND_SCREENSIZE_1X);
        itemSize1x.addActionListener(menuController);
        JMenuItem itemSize2x = new JMenuItem(Messages.get("screen.size2"));
        itemSize2x.setActionCommand(ACTIONCOMMAND_SCREENSIZE_2X);
        itemSize2x.addActionListener(menuController);
        screenMenu.add(itemSize05x);
        screenMenu.add(itemSize1x);
        screenMenu.add(itemSize2x);
        screenMenu.addSeparator();
        JMenuItem itemFullScr = new JMenuItem(Messages.get("screen.fullScreen"));
        itemFullScr.setActionCommand(ACTIONCOMMAND_FULLSCREEN);
        itemFullScr.addActionListener(menuController);
        screenMenu.add(itemFullScr);

        JMenu soundMenu = new JMenu(Messages.get("menu.sound"));
        JMenuItem itemSoundSettings = new JMenuItem(Messages.get("sound.settingsMenu"));
        itemSoundSettings.setActionCommand(ACTIONCOMMAND_SOUND_SETTINGS);
        itemSoundSettings.addActionListener(menuController);
        soundMenu.add(itemSoundSettings);

        JMenu printerMenu = new JMenu(Messages.get("menu.printer"));
        JMenuItem itemPrinterOutput = new JMenuItem(Messages.get("printer.output"));
        itemPrinterOutput.setActionCommand(ACTIONCOMMAND_PRINTER_OUTPUT);
        itemPrinterOutput.addActionListener(menuController);
        printerMenu.add(itemPrinterOutput);
        JMenuItem itemPrinterDisconnect = new JMenuItem(Messages.get("printer.disconnect"));
        itemPrinterDisconnect.setActionCommand(ACTIONCOMMAND_PRINTER_DISCONNECT);
        itemPrinterDisconnect.addActionListener(menuController);
        printerMenu.add(itemPrinterDisconnect);

        JMenu traceMenu = new JMenu(Messages.get("menu.trace"));
        itemEnableButtons = new JMenuItem(Messages.get("trace.enable"));
        traceMenu.add(itemEnableButtons);
        itemEnableButtons.setActionCommand(ACTIONCOMMAND_TRACE_ENABLE);
        itemEnableButtons.addActionListener(menuController);

        JMenu helpMenu = new JMenu(Messages.get("menu.help"));
        JMenuItem itemAbout = new JMenuItem(Messages.get("help.about"));
        helpMenu.add(itemAbout);
        itemAbout.setActionCommand(ACTIONCOMMAND_ABOUT);
        itemAbout.addActionListener(menuController);

        menuBar.add(fileMenu);
        menuBar.add(screenMenu);
        menuBar.add(machineMenu);
        menuBar.add(soundMenu);
        menuBar.add(printerMenu);
        menuBar.add(traceMenu);
        menuBar.add(helpMenu);

        footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        tapeStatus = new JLabel(TAPE_STATUS_WIDEST);
        tapeStatus.setPreferredSize(tapeStatus.getPreferredSize());
        tapeStatus.setText("");
        footer.add(tapeStatus);
        recButton = new JButton(new TapeIcon(TapeIcon.Kind.REC));
        recButton.setToolTipText(Messages.get("button.rec"));
        recButton.setActionCommand(ACTIONCOMMAND_START_TAPE_RECORDING);
        recButton.addActionListener(menuController);
        footer.add(recButton);
        rewindButton = new JButton(new TapeIcon(TapeIcon.Kind.REWIND));
        rewindButton.setToolTipText(Messages.get("button.rew"));
        rewindButton.setActionCommand(ACTIONCOMMAND_REWIND_TAPE);
        rewindButton.addActionListener(menuController);
        footer.add(rewindButton);
        playButton = new JButton(new TapeIcon(TapeIcon.Kind.PLAY));
        playButton.setToolTipText(Messages.get("button.play"));
        playButton.setActionCommand(ACTIONCOMMAND_PLAY_TAPE);
        playButton.addActionListener(menuController);
        footer.add(playButton);
        stopTapeButton = new JButton(new TapeIcon(TapeIcon.Kind.STOP));
        stopTapeButton.setToolTipText(Messages.get("button.stop"));
        stopTapeButton.setActionCommand(ACTIONCOMMAND_STOP_TAPE);
        stopTapeButton.addActionListener(menuController);
        footer.add(stopTapeButton);
        forwardButton = new JButton(new TapeIcon(TapeIcon.Kind.FORWARD));
        forwardButton.setToolTipText(Messages.get("button.ff"));
        forwardButton.setActionCommand(ACTIONCOMMAND_FORWARD_TAPE);
        forwardButton.addActionListener(menuController);
        footer.add(forwardButton);
        loadEjectButton = new JButton(new TapeIcon(TapeIcon.Kind.LOAD));
        loadEjectButton.setToolTipText(Messages.get("button.load"));
        loadEjectButton.setActionCommand(ACTIONCOMMAND_INSERT_TAPE);
        loadEjectButton.addActionListener(menuController);
        footer.add(loadEjectButton);
        tapeStatusTimer = new Timer(250, e -> refreshTapeStatus());
        tapeStatusTimer.start();
        pauseButton = new JToggleButton(Messages.get("button.pause"));
        pauseButton.addItemListener(menuController);
        pauseButton.setActionCommand(ACTIONCOMMAND_PAUSE);
        footer.add(pauseButton);
        traceButton = new JToggleButton(Messages.get("button.trace"));
        traceButton.addItemListener(menuController);
        traceButton.setActionCommand(ACTIONCOMMAND_TRACE);
        footer.add(traceButton);
        // Disable buttons
        pauseButton.setEnabled(false);
        traceButton.setEnabled(false);

        // Frame
        mainFrame = new JFrame();
        layout = new BorderLayout();
        mainFrame.setJMenuBar(menuBar);
        mainFrame.setMinimumSize(new Dimension(320, 300));

        mainFrame.addComponentListener(tvc.getScreen());
        mainFrame.addWindowFocusListener(new WindowAdapter() {
            public void windowGainedFocus(WindowEvent e) {
                screen.requestFocusInWindow();
            }
        });


        mainFrame.setLayout(layout);
        mainFrame.setTitle(FRAME_TITLE);
        mainFrame.addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                System.exit(0);
            }
        });
        mainFrame.add(screen, BorderLayout.CENTER);
        screen.requestFocusInWindow();
        mainFrame.add(footer, BorderLayout.SOUTH);
        mainFrame.pack();
        mainFrame.setSize(mainFrame.getPreferredSize());
        mainFrame.setVisible(true);
        FullScreen = false;
    }

    /** Shows the tape loaded flag, motor states and the tape counter (MM:SS of play or record time). */
    private void refreshTapeStatus() {
        Port port = tvc.getPort();
        TapeInput tape = port.tape;
        TapeOutput recording = port.tapeOut;
        StringBuilder text = new StringBuilder();
        if (tape != null) {
            text.append("[T]");
        }
        long seconds = 0;
        if (port.cpu != null && recording != null) {
            seconds = recording.elapsedT(port.cpu.t) / TapeInput.CPU_HZ;
        } else if (tape != null && port.cpu != null) {
            seconds = tape.positionT(port.cpu.t) / TapeInput.CPU_HZ;
        }
        text.append(String.format("[C:%02d:%02d]", seconds / 60, seconds % 60));
        if (port.isMotor1On()) {
            text.append("[M1]");
        }
        if (port.isMotor2On()) {
            text.append("[M2]");
        }
        tapeStatus.setText(text.toString());
        refreshTapeButtons(tape != null, port.tapeOut != null);
    }

    /** Enables the tape deck buttons for the current state. Rec and Load/Eject toggle their state. */
    private void refreshTapeButtons(boolean inserted, boolean recording) {
        playButton.setEnabled(inserted);
        stopTapeButton.setEnabled(inserted);
        rewindButton.setEnabled(inserted);
        forwardButton.setEnabled(inserted);
        if (recording) {
            recButton.setToolTipText(Messages.get("button.stopRec"));
            recButton.setIcon(new TapeIcon(TapeIcon.Kind.STOP_REC));
            recButton.setActionCommand(ACTIONCOMMAND_STOP_TAPE_RECORDING);
        } else {
            recButton.setToolTipText(Messages.get("button.rec"));
            recButton.setIcon(new TapeIcon(TapeIcon.Kind.REC));
            recButton.setActionCommand(ACTIONCOMMAND_START_TAPE_RECORDING);
        }
        if (inserted) {
            loadEjectButton.setIcon(new TapeIcon(TapeIcon.Kind.EJECT));
            loadEjectButton.setActionCommand(ACTIONCOMMAND_EJECT_TAPE);
            File file = tvc.getTapeFile();
            String label = Messages.get("button.eject");
            loadEjectButton.setToolTipText(file == null ? label : label + ": " + file.getPath());
        } else {
            loadEjectButton.setToolTipText(Messages.get("button.load"));
            loadEjectButton.setIcon(new TapeIcon(TapeIcon.Kind.LOAD));
            loadEjectButton.setActionCommand(ACTIONCOMMAND_INSERT_TAPE);
            loadEjectButton.setToolTipText(null);
        }
    }

    public void TraceButtonsEnable() {
        boolean enable = !pauseButton.isEnabled();
        pauseButton.setEnabled(enable);
        traceButton.setEnabled(enable);
        itemEnableButtons.setText(enable ? Messages.get("trace.disable") : Messages.get("trace.enable"));
    }

    public void SwitchFullScreen() {
        GraphicsDevice device = GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()[0];

        if (!FullScreen) {
            if (!device.isFullScreenSupported()) {
                LOG.info("Full screen mode not supported");
            } else {
                mainFrame.setVisible(false);
                mainFrame.remove(screen);
                fullFrame = new JFrame();
                fullFrame.setUndecorated(true);
                fullFrame.add(screen, BorderLayout.CENTER);
                fullFrame.setTitle(FRAME_TITLE);
                device.setFullScreenWindow(fullFrame);
                HideMouseCursor(fullFrame);
                FullScreen = true;
            }
        } else {
            device.setFullScreenWindow(null);
            fullFrame.remove(screen);
            fullFrame.dispose();
            mainFrame.add(screen, BorderLayout.CENTER);
            mainFrame.setVisible(true);
            FullScreen = false;
        }
    }

    private void HideMouseCursor(JFrame frame) {
        // Transparent 1 x 1 pixel cursor image.
        BufferedImage cursorImg = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

        // Create a new blank cursor.
        Cursor blankCursor = Toolkit.getDefaultToolkit().createCustomCursor(
            cursorImg, new Point(0, 0), "blank cursor");

        // Set the blank cursor to the JFrame.
        frame.getContentPane().setCursor(blankCursor);
    }
}
