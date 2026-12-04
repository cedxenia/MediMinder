import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;
import javazoom.jl.player.Player;

public final class MediminderReminderService {
    private static final Set<String> ALERTED_SLOTS = new HashSet<String>();
    private static final Map<String, SnoozedDose> SNOOZED_DOSES = new HashMap<String, SnoozedDose>();
    private static LocalDate alertedDate = LocalDate.now();
    private static Timer timer;
    private static volatile boolean audioPlaying;
    private static Player audioPlayer;

    private MediminderReminderService() {
    }

    public static void start() {
        if (timer == null) {
            timer = new Timer(5000, event -> checkDueDoses());
            timer.start();
            checkDueDoses();
        }
    }

    private static void checkDueDoses() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        if (!today.equals(alertedDate)) {
            ALERTED_SLOTS.clear();
            alertedDate = today;
        }
        for (MediminderStore.Medicine medicine : MediminderStore.getMedicines()) {
            for (SnoozedDose snoozed : new java.util.ArrayList<SnoozedDose>(SNOOZED_DOSES.values())) {
                if (snoozed.medicineId.equals(medicine.id) && !now.isBefore(snoozed.remindAt)) {
                    SNOOZED_DOSES.remove(snoozed.key);
                    MediminderStore.Medicine current = MediminderStore.findMedicine(snoozed.medicineId);
                    if (current != null && MediminderStore.getDoseStatus(current.id, snoozed.scheduledAt).isEmpty()) {
                        showReminder(current, snoozed.scheduledAt);
                        return;
                    }
                }
            }
            for (LocalTime time : MediminderStore.getScheduledTimes(medicine, today)) {
                LocalDateTime scheduledAt = LocalDateTime.of(today, time);
                if (!now.isBefore(scheduledAt) && now.isBefore(scheduledAt.plusMinutes(2))
                        && MediminderStore.getDoseStatus(medicine.id, scheduledAt).isEmpty()
                        && ALERTED_SLOTS.add(medicine.id + scheduledAt)) {
                    showReminder(medicine, scheduledAt);
                    return;
                }
            }
        }
    }

    private static void showReminder(MediminderStore.Medicine medicine,
            LocalDateTime scheduledAt) {
        startAlarmSound();
        final int[] selected = {-1};
        JDialog dialog = new JDialog((java.awt.Frame) null, "MediMinder reminder", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.setLayout(new BorderLayout(12, 12));
        JLabel message = new JLabel(medicine.name + " (" + medicine.dosage + ") is scheduled now.", SwingConstants.CENTER);
        message.setBorder(javax.swing.BorderFactory.createEmptyBorder(20, 22, 8, 22));
        dialog.add(message, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 12));
        String[] labels = {"Mark taken", "Skip", "Snooze 3 minutes"};
        for (int i = 0; i < labels.length; i++) {
            final int choice = i;
            JButton button = new JButton(labels[i]);
            button.addActionListener(event -> { selected[0] = choice; dialog.dispose(); });
            buttons.add(button);
        }
        dialog.add(buttons, BorderLayout.SOUTH);
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);
        stopAlarmSound();
        int choice = selected[0];
        if (choice == 2) {
            String key = medicine.id + scheduledAt;
            SNOOZED_DOSES.put(key, new SnoozedDose(key, medicine.id, scheduledAt,
                LocalDateTime.now().plusMinutes(3)));
        } else if (choice == 0 || choice == 1) {
            SNOOZED_DOSES.remove(medicine.id + scheduledAt);
            try {
                MediminderStore.markDose(medicine.id, scheduledAt,
                    choice == 0 ? "TAKEN" : "SKIPPED");
            } catch (IllegalArgumentException | IllegalStateException ex) {
                javax.swing.JOptionPane.showMessageDialog(null, ex.getMessage(),
                    "MediMinder", javax.swing.JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static synchronized void startAlarmSound() {
        if (audioPlaying) return;
        audioPlaying = true;
        Thread playback = new Thread(() -> {
            while (audioPlaying) {
                try (InputStream stream = MediminderReminderService.class.getResourceAsStream("/alarm_sound.mp3")) {
                    if (stream == null) {
                        System.err.println("Missing alarm_sound.mp3 on the application classpath.");
                        break;
                    }
                    Player player = new Player(stream);
                    synchronized (MediminderReminderService.class) { audioPlayer = player; }
                    player.play();
                } catch (Exception ex) {
                    System.err.println("Unable to play reminder audio: " + ex.getMessage());
                    break;
                }
            }
            synchronized (MediminderReminderService.class) { audioPlaying = false; audioPlayer = null; }
        }, "MediMinder alarm audio");
        playback.setDaemon(true);
        playback.start();
    }

    private static synchronized void stopAlarmSound() {
        audioPlaying = false;
        if (audioPlayer != null) {
            audioPlayer.close();
            audioPlayer = null;
        }
    }

    private static final class SnoozedDose {
        private final String key;
        private final String medicineId;
        private final LocalDateTime scheduledAt;
        private final LocalDateTime remindAt;

        private SnoozedDose(String key, String medicineId, LocalDateTime scheduledAt,
                LocalDateTime remindAt) {
            this.key = key;
            this.medicineId = medicineId;
            this.scheduledAt = scheduledAt;
            this.remindAt = remindAt;
        }
    }
}
