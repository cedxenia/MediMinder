import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Supplier;

public class MediminderMainMenuUI extends JFrame {
    private static final Color BACKGROUND = MediminderTheme.BACKGROUND;
    private final Timer doseClock;

    public MediminderMainMenuUI() {
        super("MediMinder");
        MediminderTheme.install();
        MediminderReminderService.start();
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(900, 580);
        getContentPane().setBackground(BACKGROUND);
        setLayout(new BorderLayout(0, 8));

        String userName = MediminderStore.getUserName();
        JLabel title = new JLabel(userName.isEmpty() ? "MediMinder" : "Welcome, " + userName,
            SwingConstants.CENTER);
        title.setFont(new Font("SansSerif", Font.BOLD, 30));
        title.setForeground(new Color(31, 55, 68));
        title.setBorder(BorderFactory.createEmptyBorder(22, 0, 0, 0));
        JLabel nextDose = new JLabel(" ", SwingConstants.CENTER);
        nextDose.setFont(new Font("SansSerif", Font.PLAIN, 14));
        nextDose.setForeground(new Color(77, 103, 117));
        nextDose.setBorder(new EmptyBorder(2, 12, 8, 12));
        JLabel currentTime = new JLabel(" ", SwingConstants.CENTER);
        currentTime.setFont(new Font("SansSerif", Font.PLAIN, 14));
        currentTime.setForeground(new Color(77, 103, 117));
        JPanel header = new JPanel(new GridLayout(3, 1, 0, 3));
        header.setOpaque(false);
        header.add(title);
        header.add(currentTime);
        header.add(nextDose);
        add(header, BorderLayout.NORTH);

        JPanel choices = new JPanel(new GridLayout(3, 1, 0, 14));
        choices.setOpaque(false);
        choices.setPreferredSize(new Dimension(500, 220));
        addPillButton(choices, "Medicines & reminders", MediminderReminderUI::new);
        addPillButton(choices, "Notes & doctor summary", MediminderNotesUI::new);
        addPillButton(choices, "Medicine & pharmacy search", MediminderSearchUI::new);
        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        center.add(choices);
        add(center, BorderLayout.CENTER);

        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setBorder(BorderFactory.createEmptyBorder(0, 0, 18, 0));
        JButton lowSupply = new JButton("Check refills");
        styleSecondaryButton(lowSupply);
        lowSupply.addActionListener(event -> showLowSupply());
        JButton changeName = new JButton("Change name");
        styleSecondaryButton(changeName);
        changeName.addActionListener(event -> open(new MediMinderLogin()));
        bottom.add(lowSupply);
        bottom.add(changeName);
        add(bottom, BorderLayout.SOUTH);

        doseClock = new Timer(1000, event -> {
            currentTime.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
            updateNextDose(nextDose);
        });
        doseClock.start();
        updateNextDose(nextDose);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) { doseClock.stop(); }
        });
        setLocationRelativeTo(null);
    }

    private void updateNextDose(JLabel label) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime closest = null;
        String medicineName = "";
        for (MediminderStore.Medicine medicine : MediminderStore.getMedicines()) {
            for (int day = 0; day <= 1; day++) {
                LocalDate date = now.toLocalDate().plusDays(day);
                for (LocalTime time : MediminderStore.getScheduledTimes(medicine, date)) {
                    LocalDateTime candidate = LocalDateTime.of(date, time);
                    if (!candidate.isBefore(now) && (closest == null || candidate.isBefore(closest))) {
                        closest = candidate;
                        medicineName = medicine.name;
                    }
                }
            }
        }
        if (closest == null) {
            label.setText("No upcoming reminders");
            return;
        }
        long seconds = Math.max(0, Duration.between(now, closest).getSeconds());
        String countdown = String.format("%02d:%02d:%02d", seconds / 3600,
            (seconds % 3600) / 60, seconds % 60);
        label.setText("Next dose: " + medicineName + " at "
            + closest.format(DateTimeFormatter.ofPattern("EEE HH:mm"))
            + "     •     " + countdown + " remaining");
    }

    private void open(JFrame window) {
        window.setVisible(true);
        dispose();
    }

    private void showLowSupply() {
        StringBuilder message = new StringBuilder();
        for (MediminderStore.Medicine medicine : MediminderStore.getMedicines()) {
            int days = MediminderStore.getSupplyDays(medicine);
            int threshold = MediminderStore.getLowSupplyThreshold(medicine);
            if (days <= threshold) {
                message.append(medicine.name).append(": ")
                    .append(medicine.quantityRemaining).append(" doses left (~")
                    .append(days).append(" days). Refill threshold: ")
                    .append(threshold).append(" days.\n");
            }
        }
        if (message.length() == 0) message.append("No saved medicines are currently below their refill threshold.");
        JOptionPane.showMessageDialog(this, message.toString(),
            "Low supply overview", JOptionPane.INFORMATION_MESSAGE);
    }

    private void addPillButton(JPanel panel, String text, Supplier<JFrame> window) {
        JButton button = new JButton(text) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int arc = getHeight();
                g.setColor(getModel().isPressed() ? new Color(207, 230, 239)
                    : getModel().isRollover() ? new Color(235, 246, 250) : Color.WHITE);
                g.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, arc, arc);
                g.setColor(getModel().isRollover() ? new Color(75, 143, 166)
                    : new Color(205, 220, 227));
                g.setStroke(new BasicStroke(getModel().isRollover() ? 1.8f : 1f));
                g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, arc, arc);
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        button.setRolloverEnabled(true);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
        button.setFont(new Font("SansSerif", Font.BOLD, 15));
        button.setForeground(new Color(35, 67, 81));
        button.setPreferredSize(new Dimension(490, 60));
        button.setMaximumSize(new Dimension(490, 60));
        button.addActionListener(event -> open(window.get()));
        panel.add(button);
    }

    private static void styleSecondaryButton(JButton button) {
        button.setFont(new Font("SansSerif", Font.PLAIN, 13));
        button.setForeground(new Color(66, 94, 107));
        button.setBackground(new Color(242, 247, 249));
        button.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        button.setFocusPainted(false);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MediminderMainMenuUI().setVisible(true));
    }
}
