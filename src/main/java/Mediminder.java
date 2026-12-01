import javax.swing.SwingUtilities;

public class Mediminder {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            MediminderTheme.install();
            new MediminderWelcomeUI().setVisible(true);
            MediminderReminderService.start();
        });
    }
}
