import javax.swing.JOptionPane;
import javax.swing.Timer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;
import java.awt.Toolkit;

public final class MediminderReminderService {
    private static final Set<String> ALERTED_SLOTS = new HashSet<String>();
    private static final Map<String, SnoozedDose> SNOOZED_DOSES = new HashMap<String, SnoozedDose>();
    private static LocalDate alertedDate = LocalDate.now();
    private static Timer timer;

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
                        Toolkit.getDefaultToolkit().beep();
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
                    Toolkit.getDefaultToolkit().beep();
                    showReminder(medicine, scheduledAt);
                    return;
                }
            }
        }
    }

    private static void showReminder(MediminderStore.Medicine medicine,
            LocalDateTime scheduledAt) {
        int choice = JOptionPane.showOptionDialog(null,
            medicine.name + " (" + medicine.dosage + ") is scheduled now.",
            "MediMinder reminder", JOptionPane.DEFAULT_OPTION,
            JOptionPane.INFORMATION_MESSAGE, null,
            new String[] {"Mark taken", "Skip", "Snooze 3 minutes"}, "Mark taken");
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
                JOptionPane.showMessageDialog(null, ex.getMessage(),
                    "MediMinder", JOptionPane.ERROR_MESSAGE);
            }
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
