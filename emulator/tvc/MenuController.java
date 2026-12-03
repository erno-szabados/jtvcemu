/**
 *
 */
package emulator.tvc;

import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ItemEvent;
import java.awt.event.ItemListener;
import java.awt.Dimension;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JTextPane;
import javax.swing.JToggleButton;
import javax.swing.filechooser.FileFilter;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.MaskFormatter;
import java.util.logging.Logger;

/**
 *
 * @author szabados
 */
public class MenuController implements ActionListener, ItemListener {

    public static final String MEMSAVE_DEFAULT = "save.jtvc";
    // Preferences keys for File IO
    public static final String CAS_DIR_KEY = "cas_file_path";
    public static final String TAPE_DIR_KEY = "tape_file_path";
    /** Distance moved by one Rewind or Forward press. */
    public static final int TAPE_SKIP_SECONDS = 10;
    public static final String MEM_DIR_KEY = "mem_file_path";
    /** Preferences key for the printer output file. */
    public static final String PRINTER_FILE_KEY = "printer_file_path";
    private Preferences prefs;
    private GUI gui;
    private static final Logger LOG = Logger.getLogger(MenuController.class.getName());

    public MenuController(GUI gui) {
        this.gui = gui;
        prefs = Preferences.userRoot();
        restorePrinterOutput();
    }

    public void actionPerformed(ActionEvent e) {
        LOG.info(e.getActionCommand());
        if (GUI.ACTIONCOMMAND_EXIT.equals(e.getActionCommand())) {
            gui.tvc.shutdown();
        } else if (GUI.ACTIONCOMMAND_SCALE_FAST.equals(e.getActionCommand())) {
            gui.screen.setScalingQuality(RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        } else if (GUI.ACTIONCOMMAND_SCALE_SMOOTH.equals(e.getActionCommand())) {
            gui.screen.setScalingQuality(RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        } else if (GUI.ACTIONCOMMAND_PHOSPHOR.equals(e.getActionCommand())) {
            gui.screen.setPhosphorEnabled(((JCheckBoxMenuItem) e.getSource()).isSelected());
        } else if (GUI.ACTIONCOMMAND_COLORKILL_ON.equals(e.getActionCommand())) {
            gui.screen.setColorKillEnable(0);
        } else if (GUI.ACTIONCOMMAND_COLORKILL_OFF.equals(e.getActionCommand())) {
            gui.screen.setColorKillEnable(1);
        } else if (GUI.ACTIONCOMMAND_SCREENSIZE_05X.equals(e.getActionCommand())) {
            Dimension dim = new Dimension(gui.screen.IMG_XRES /  2, gui.screen.IMG_YRES / 2);
            gui.screen.setPreferredSize(dim);
            gui.mainFrame.pack();
        } else if (GUI.ACTIONCOMMAND_SCREENSIZE_1X.equals(e.getActionCommand())) {
            Dimension dim = new Dimension(gui.screen.IMG_XRES, gui.screen.IMG_YRES);
            gui.screen.setPreferredSize(dim);
            gui.mainFrame.pack();
        } else if (GUI.ACTIONCOMMAND_SCREENSIZE_2X.equals(e.getActionCommand())) {
            Dimension dim = new Dimension(2 * gui.screen.IMG_XRES, 2 * gui.screen.IMG_YRES);
            gui.screen.setPreferredSize(dim);
            gui.mainFrame.pack();
        } else if (GUI.ACTIONCOMMAND_FULLSCREEN.equals(e.getActionCommand())) {
            gui.SwitchFullScreen();
        } else if (GUI.ACTIONCOMMAND_SAVE_BIN.equals(e.getActionCommand())) {
            actionCommandSaveBinary();
        } else if (GUI.ACTIONCOMMAND_LOAD_BIN.equals(e.getActionCommand())) {
            actionCommandLoadBinary();
        } else if (GUI.ACTIONCOMMAND_LOAD_CAS.equals(e.getActionCommand())) {
            actionCommandLoadCas();
        } else if (GUI.ACTIONCOMMAND_INSERT_TAPE.equals(e.getActionCommand())) {
            actionCommandInsertTape();
        } else if (GUI.ACTIONCOMMAND_EJECT_TAPE.equals(e.getActionCommand())) {
            gui.tvc.ejectTape();
            LOG.info("Tape ejected");
        } else if (GUI.ACTIONCOMMAND_START_TAPE_RECORDING.equals(e.getActionCommand())) {
            gui.tvc.startTapeRecording();
            LOG.info("Tape recording started");
        } else if (GUI.ACTIONCOMMAND_STOP_TAPE_RECORDING.equals(e.getActionCommand())) {
            actionCommandStopTapeRecording();
        } else if (GUI.ACTIONCOMMAND_PLAY_TAPE.equals(e.getActionCommand())) {
            gui.tvc.playTape();
            LOG.info("Tape playing");
        } else if (GUI.ACTIONCOMMAND_STOP_TAPE.equals(e.getActionCommand())) {
            gui.tvc.stopTape();
            LOG.info("Tape stopped");
        } else if (GUI.ACTIONCOMMAND_REWIND_TAPE.equals(e.getActionCommand())) {
            gui.tvc.skipTape(-TAPE_SKIP_SECONDS);
        } else if (GUI.ACTIONCOMMAND_FORWARD_TAPE.equals(e.getActionCommand())) {
            gui.tvc.skipTape(TAPE_SKIP_SECONDS);
        } else if (GUI.ACTIONCOMMAND_OPEN_SD0.equals(e.getActionCommand())) {
            actionCommandOpenSD(0);
        } else if (GUI.ACTIONCOMMAND_OPEN_SD1.equals(e.getActionCommand())) {
            actionCommandOpenSD(1);
        } else if (e.getActionCommand().startsWith(GUI.ACTIONCOMMAND_LANGUAGE_PREFIX)) {
            String language = e.getActionCommand().substring(GUI.ACTIONCOMMAND_LANGUAGE_PREFIX.length());
            if (Messages.setLanguage(language)) {
                JOptionPane.showMessageDialog(gui.mainFrame, Messages.get("language.restart"),
                        Messages.get("language.title"), JOptionPane.INFORMATION_MESSAGE);
            }
        } else if (e.getActionCommand().startsWith(GUI.ACTIONCOMMAND_MACHINE_PREFIX)) {
            FileIO.Machine machine = FileIO.Machine.valueOf(
                    e.getActionCommand().substring(GUI.ACTIONCOMMAND_MACHINE_PREFIX.length()));
            if (gui.tvc.getFileIO().setMachine(machine)) {
                LOG.info("Machine set to " + machine.label + "; cold reset to apply");
                gui.tvc.requestColdReset();
            }
        } else if (GUI.ACTIONCOMMAND_VTDOS_CARTRIDGE.equals(e.getActionCommand())) {
            JCheckBoxMenuItem item = (JCheckBoxMenuItem) e.getSource();
            if (gui.tvc.getFileIO().setVtdosEnabled(item.isSelected())) {
                LOG.info("VTDOS cartridge " + (item.isSelected() ? "enabled" : "disabled") + "; takes effect on reset");
            }
        } else if (GUI.ACTIONCOMMAND_RESET_COLD.equals(e.getActionCommand())) {
            gui.tvc.requestColdReset();
        } else if (GUI.ACTIONCOMMAND_RESET_WARM.equals(e.getActionCommand())) {
            gui.tvc.requestWarmReset();
        } else if (GUI.ACTIONCOMMAND_TRACE_ENABLE.equals(e.getActionCommand())) {
            gui.TraceButtonsEnable();
        } else if (GUI.ACTIONCOMMAND_ABOUT.equals(e.getActionCommand())) {
            actionCommandAbout();
        } else if (GUI.ACTIONCOMMAND_SOUND_SETTINGS.equals(e.getActionCommand())) {
            actionCommandSoundSettings();
        } else if (GUI.ACTIONCOMMAND_PRINTER_OUTPUT.equals(e.getActionCommand())) {
            actionCommandPrinterOutput();
        } else if (GUI.ACTIONCOMMAND_PRINTER_DISCONNECT.equals(e.getActionCommand())) {
            gui.tvc.getPort().printer.disconnect();
            prefs.remove(PRINTER_FILE_KEY);
            LOG.info("Printer disconnected");
        }
    }

    /** Opens the printer output file saved in the preferences, if there is one. */
    private void restorePrinterOutput() {
        String path = prefs.get(PRINTER_FILE_KEY, null);
        if (path == null) {
            return;
        }
        try {
            gui.tvc.getPort().printer.setOutputFile(new File(path));
        } catch (IOException ioe) {
            LOG.warning("Cannot open printer output " + path + ": " + ioe.getMessage());
        }
    }

    /** Chooses the file that receives printer output. Characters are appended to it. */
    private void actionCommandPrinterOutput() {
        String last = prefs.get(PRINTER_FILE_KEY, null);
        File lastDir = last == null ? null : new File(last).getParentFile();
        File dir = lastDir != null ? lastDir : new File(System.getProperty("user.home"));
        final JFileChooser fc = new JFileChooser(dir);
        fc.setDialogTitle(Messages.get("printer.outputTitle"));
        fc.setFileSelectionMode(JFileChooser.FILES_ONLY);
        if (fc.showSaveDialog(gui.mainFrame) == JFileChooser.APPROVE_OPTION) {
            File file = fc.getSelectedFile();
            try {
                gui.tvc.getPort().printer.setOutputFile(file);
                prefs.put(PRINTER_FILE_KEY, file.getAbsolutePath());
                LOG.info("Printer output: " + file.getAbsolutePath());
            } catch (IOException ioe) {
                JOptionPane.showMessageDialog(gui.mainFrame, Messages.get("printer.outputError"),
                        ioe.getLocalizedMessage(), JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == value) {
                return i;
            }
        }
        return 0;
    }

    /**
     * Creates a dialog to select the audio output device, sampling rate and buffer length.
     */
    private void actionCommandSoundSettings() {
        final String defaultDevice = Messages.get("sound.javaDefault");
        Sound sound = gui.tvc.getSound();
        String current = sound.getMixerName();

        List<String> deviceItems = new ArrayList<String>();
        deviceItems.add(defaultDevice);
        deviceItems.addAll(Sound.listOutputMixers());
        // Keep a configured device that is currently not present, so the choice is not lost
        if (current != null && !deviceItems.contains(current)) {
            deviceItems.add(current);
        }
        JComboBox<String> deviceBox = new JComboBox<String>(deviceItems.toArray(new String[0]));
        deviceBox.setSelectedItem(current == null ? defaultDevice : current);

        String[] rateLabels = new String[Sound.RATE_OPTIONS.length];
        for (int i = 0; i < rateLabels.length; i++) {
            rateLabels[i] = Sound.RATE_OPTIONS[i] + " Hz";
        }
        JComboBox<String> rateBox = new JComboBox<String>(rateLabels);
        rateBox.setSelectedIndex(indexOf(Sound.RATE_OPTIONS, sound.getSamplingRate()));

        String[] bufferLabels = new String[Sound.BUFFER_MS_OPTIONS.length];
        for (int i = 0; i < bufferLabels.length; i++) {
            bufferLabels[i] = Sound.BUFFER_MS_OPTIONS[i] + " ms";
        }
        JComboBox<String> bufferBox = new JComboBox<String>(bufferLabels);
        bufferBox.setSelectedIndex(indexOf(Sound.BUFFER_MS_OPTIONS, sound.getBufferMs()));

        final JComponent[] inputs = {
            new JLabel(Messages.get("sound.device")),
            deviceBox,
            new JLabel(Messages.get("sound.rate")),
            rateBox,
            new JLabel(Messages.get("sound.buffer")),
            bufferBox
        };
        int choice = JOptionPane.showConfirmDialog(gui.mainFrame, inputs, Messages.get("sound.dialogTitle"),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice == JOptionPane.OK_OPTION) {
            String device = (String) deviceBox.getSelectedItem();
            String mixer = defaultDevice.equals(device) ? null : device;
            int rate = Sound.RATE_OPTIONS[rateBox.getSelectedIndex()];
            int bufferMs = Sound.BUFFER_MS_OPTIONS[bufferBox.getSelectedIndex()];
            sound.applySettings(mixer, rate, bufferMs);
            LOG.info("Sound settings: device=" + device + " rate=" + rate + " buffer=" + bufferMs + "ms");
        }
    }

    private void actionCommandAbout() {
        JTextPane aboutPane = new JTextPane();
        aboutPane.setContentType("text/html");
        aboutPane.setText(Messages.format("about.text", "0.3.0"));
        JOptionPane.showMessageDialog(gui.mainFrame, aboutPane, Messages.get("about.title"), JOptionPane.INFORMATION_MESSAGE);
    }

    /**
     * Creates a dialog to gather page:offset:size data and saves data to file.
     */
    private void actionCommandSaveBinary() {

        LOG.info("actionCommandSaveBinary");
        try {
            MaskFormatter df = new MaskFormatter("HHHH");

            JFormattedTextField offsetField = new JFormattedTextField(df);
            offsetField.setColumns(5);
            offsetField.setValue("0000");
            JFormattedTextField sizeField = new JFormattedTextField(df);
            sizeField.setColumns(5);
            sizeField.setValue("4000");
            String pageList[] = {"U0", "U1", "U2", "U3", "VID"};
            JComboBox pageComboBox = new JComboBox(pageList);

            final JComponent[] inputs = {
                new JLabel(Messages.get("bin.memoryPage")),
                pageComboBox,
                new JLabel(Messages.get("bin.offset")),
                offsetField,
                new JLabel(Messages.get("bin.size")),
                sizeField
            };

            int choice = JOptionPane.showOptionDialog(null, inputs,
                    Messages.get("bin.saveTitle"),
                    JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE,
                    null, null, null);
            LOG.info("C:" + choice);
            if (choice == 0) {
                String memPath = prefs.get(MEM_DIR_KEY, System.getProperty("user.home"));
                LOG.info("Save binary:" + memPath);
                final JFileChooser fc = new JFileChooser(new File(memPath));
                fc.setApproveButtonText(Messages.get("dialog.save"));
                fc.setDialogTitle(Messages.get("bin.saveChooserTitle"));
                fc.setFileSelectionMode(JFileChooser.FILES_ONLY);
                int ret = fc.showOpenDialog(gui.mainFrame);
                if (ret == JFileChooser.APPROVE_OPTION) {
                    int size = Integer.parseInt(sizeField.getText(), 16);
                    int offset = Integer.parseInt(offsetField.getText(), 16);
                    String pageName = (String) pageComboBox.getSelectedObjects()[0];
                    Memory.Page page = gui.tvc.getMemory().getPageByName(pageName);

                    File file = fc.getSelectedFile();
                    gui.tvc.runOnEmulator(() -> gui.tvc.getFileIO().saveBinary(file.getAbsolutePath(), page, offset, size));
                    memPath = file.getParent();
                    prefs.put(MEM_DIR_KEY, memPath);
                    prefs.flush();
                }
            }
        } catch (ParseException pe) {
            // format is const
        } catch (IOException ioe) {
            JOptionPane.showMessageDialog(gui.screen, Messages.get("dialog.saveFailed"), ioe.getLocalizedMessage(), JOptionPane.ERROR_MESSAGE);
        } catch (BackingStoreException bse) {
            LOG.info(bse.getMessage());
        } finally {
            gui.screen.requestFocusInWindow();
        }
    }

    /**
     * Creates a dialog to gather page:offset data and loads data from file.
     */
    private void actionCommandLoadBinary() {
        LOG.info("actionCommandLoadBinary");
        try {
            String memPath = prefs.get(MEM_DIR_KEY, System.getProperty("user.home"));
            LOG.info("Load Binary:" + memPath);
            final JFileChooser fc = new JFileChooser(new File(memPath));
            fc.setApproveButtonText(Messages.get("dialog.load"));
            fc.setDialogTitle(Messages.get("bin.loadChooserTitle"));
            fc.setFileSelectionMode(JFileChooser.FILES_ONLY);
            int ret = fc.showOpenDialog(gui.mainFrame);
            if (ret == JFileChooser.APPROVE_OPTION) {

                MaskFormatter df = new MaskFormatter("HHHH");

                JFormattedTextField offsetField = new JFormattedTextField(df);
                offsetField.setColumns(5);
                offsetField.setValue("0000");
                String pageList[] = {"U0", "U1", "U2", "U3", "VID"};
                JComboBox pageComboBox = new JComboBox(pageList);

                final JComponent[] inputs = {
                    new JLabel(Messages.get("bin.page")),
                    pageComboBox,
                    new JLabel(Messages.get("bin.offset")),
                    offsetField
                };

                int choice = JOptionPane.showOptionDialog(null, inputs,
                        Messages.get("bin.loadTitle"),
                        JOptionPane.OK_CANCEL_OPTION,
                        JOptionPane.PLAIN_MESSAGE,
                        null, null, null);
                LOG.info("C:" + choice);
                if (choice == 0) {
                    int offset = Integer.parseInt(offsetField.getText(), 16);
                    String pageName = (String) pageComboBox.getSelectedObjects()[0];
                    Memory.Page page = gui.tvc.getMemory().getPageByName(pageName);

                    File file = fc.getSelectedFile();
                    gui.tvc.runOnEmulator(() -> gui.tvc.getFileIO().loadBinary(file.getAbsolutePath(), page, offset));
                    // Save the last used path
                    memPath = file.getParent();
                    prefs.put(MEM_DIR_KEY, memPath);
                    prefs.flush();
                }
            }
        } catch (ParseException pe) {
            // format is const, not thrown
        } catch (IOException ioe) {
            JOptionPane.showMessageDialog(gui.screen, Messages.get("dialog.loadError"), ioe.getLocalizedMessage(), JOptionPane.ERROR_MESSAGE);
        } catch (BackingStoreException bse) {
            LOG.info(bse.getMessage());
        } finally {
            gui.screen.requestFocusInWindow();
        }
    }

    private void actionCommandLoadCas() {
        try {
            String casPath = prefs.get(CAS_DIR_KEY, System.getProperty("user.home"));
            LOG.info("Load CAS:" + casPath);
            final JFileChooser fc = new JFileChooser(new File(casPath));
            fc.setFileSelectionMode(JFileChooser.FILES_ONLY);
            fc.setDialogTitle(Messages.get("cas.chooserTitle"));
            fc.setApproveButtonText(Messages.get("dialog.load"));
            FileFilter filter = new FileNameExtensionFilter(Messages.get("cas.filter"), "CAS", "cas");
            fc.addChoosableFileFilter(filter);
            fc.setFileFilter(filter);
            int ret = fc.showOpenDialog(gui.mainFrame);
            if (ret == JFileChooser.APPROVE_OPTION) {
                File file = fc.getSelectedFile();
                gui.tvc.runOnEmulator(() -> gui.tvc.getFileIO().loadCAS(file.getCanonicalPath()));
                casPath = file.getParent();
                prefs.put(CAS_DIR_KEY, casPath);
                prefs.flush();
                //log.write("Saving path:" + casPath + ":" + prefs.absolutePath());
            }
        } catch (IOException ioe) {
            LOG.info("Could not load CAS file: " + ioe.getMessage());
        } catch (BackingStoreException bse) {
            LOG.info("Could not save last used path: " + bse.getMessage());
        } finally {
            //log.write("Saving path:" + casPath + ":" + prefs.absolutePath());
            gui.screen.requestFocusInWindow();
        }
    }

    private void actionCommandStopTapeRecording() {
        try {
            byte[] wav = gui.tvc.stopTapeRecording();
            if (wav == null) {
                LOG.info("No tape recording in progress");
                return;
            }
            String tapePath = prefs.get(TAPE_DIR_KEY, System.getProperty("user.home"));
            final JFileChooser fc = new JFileChooser(new File(tapePath));
            fc.setFileSelectionMode(JFileChooser.FILES_ONLY);
            fc.setDialogTitle(Messages.get("tape.saveChooserTitle"));
            fc.setApproveButtonText(Messages.get("dialog.save"));
            FileFilter filter = new FileNameExtensionFilter(Messages.get("tape.wavFilter"), "WAV", "wav");
            fc.addChoosableFileFilter(filter);
            fc.setFileFilter(filter);
            int ret = fc.showSaveDialog(gui.mainFrame);
            if (ret == JFileChooser.APPROVE_OPTION) {
                File file = fc.getSelectedFile();
                if (!file.getName().toLowerCase().endsWith(".wav")) {
                    file = new File(file.getParentFile(), file.getName() + ".wav");
                }
                Files.write(file.toPath(), wav);
                LOG.info("Tape recording saved: " + file.getCanonicalPath());
                prefs.put(TAPE_DIR_KEY, file.getParent());
                prefs.flush();
            } else {
                LOG.info("Tape recording discarded");
            }
        } catch (IOException ioe) {
            LOG.info("Could not save tape recording: " + ioe.getMessage());
        } catch (BackingStoreException bse) {
            LOG.info("Could not save last used path: " + bse.getMessage());
        } finally {
            gui.screen.requestFocusInWindow();
        }
    }

    private void actionCommandInsertTape() {
        try {
            String tapePath = prefs.get(TAPE_DIR_KEY, System.getProperty("user.home"));
            final JFileChooser fc = new JFileChooser(new File(tapePath));
            fc.setFileSelectionMode(JFileChooser.FILES_ONLY);
            fc.setDialogTitle(Messages.get("tape.insertChooserTitle"));
            fc.setApproveButtonText(Messages.get("dialog.insert"));
            FileFilter filter = new FileNameExtensionFilter(Messages.get("tape.wavFilter"), "WAV", "wav");
            fc.addChoosableFileFilter(filter);
            fc.setFileFilter(filter);
            int ret = fc.showOpenDialog(gui.mainFrame);
            if (ret == JFileChooser.APPROVE_OPTION) {
                File file = fc.getSelectedFile();
                gui.tvc.insertTape(file);
                LOG.info("Tape inserted: " + file.getCanonicalPath());
                prefs.put(TAPE_DIR_KEY, file.getParent());
                prefs.flush();
            }
        } catch (IOException ioe) {
            LOG.info("Could not insert tape: " + ioe.getMessage());
        } catch (BackingStoreException bse) {
            LOG.info("Could not save last used path: " + bse.getMessage());
        } finally {
            gui.screen.requestFocusInWindow();
        }
    }

    private String getExtension(String filename) {
        if (filename == null) {
            return null;
        }
        int extensionPos = filename.lastIndexOf(".");
        int lastUnixPos = filename.lastIndexOf("/");
        int lastWindowsPos = filename.lastIndexOf("\\");
        int lastSeparator = Math.max(lastUnixPos, lastWindowsPos);

        return ((lastSeparator > extensionPos) ? "" : filename.substring(extensionPos + 1));
    }

    private void actionCommandOpenSD(int con) {
        try {
            String imgPath = prefs.get(CAS_DIR_KEY, System.getProperty("user.home"));
            LOG.info("Open SD image:" + imgPath);
            final JFileChooser fc = new JFileChooser(new File(imgPath));
            fc.setFileSelectionMode(JFileChooser.FILES_ONLY);
            fc.setDialogTitle(Messages.format("sd.chooserTitle", con));
            fc.setApproveButtonText(Messages.get("dialog.open"));
            FileFilter filter = new FileNameExtensionFilter(Messages.get("sd.imageFilter"), "DSK", "dsk", "IMG", "img");
            fc.addChoosableFileFilter(filter);
            fc.setFileFilter(filter);
            filter = new FileNameExtensionFilter(Messages.get("sd.binFilter"), "BIN", "bin");
            fc.addChoosableFileFilter(filter);
            int ret = fc.showOpenDialog(gui.mainFrame);
            if (ret == JFileChooser.APPROVE_OPTION) {
                File file = fc.getSelectedFile();
                String fname = file.getCanonicalPath();
                String extension = getExtension(file.getName());
                int state = (extension.equals("dsk") || extension.equals("DSK"))?
                             SDcard.SD_STATE_IMG_NONSTD :
                             SDcard.SD_STATE_INSERTED;
                SDcartridge SDcart = (SDcartridge)gui.tvc.getMemory().CART;
                gui.tvc.runOnEmulator(() -> SDcart.OpenDiskImage(fname, state, con));
                imgPath = file.getParent();
                prefs.put(CAS_DIR_KEY, imgPath);
                prefs.flush();
            }
        } catch (IOException ioe) {
            LOG.info("Could not open image file: " + ioe.getMessage());
        } catch (BackingStoreException bse) {
            LOG.info("Could not save last used path: " + bse.getMessage());
        } finally {
            gui.screen.requestFocusInWindow();
        }
    }

    public void itemStateChanged(ItemEvent e) {
        JToggleButton toggleButton = (JToggleButton) e.getSource();
        if (GUI.ACTIONCOMMAND_PAUSE.equals(toggleButton.getActionCommand())) {
            gui.tvc.setPaused(toggleButton.isSelected());
        } else if (GUI.ACTIONCOMMAND_TRACE.equals(toggleButton.getActionCommand())) {
            if (toggleButton.isSelected()) {
                gui.z80.traceCPU = 10;
            } else {
                gui.z80.traceCPU = 0;
            }


        }
    }
}
