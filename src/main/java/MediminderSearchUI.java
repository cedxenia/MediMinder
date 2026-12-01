import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.time.LocalTime;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.format.DateTimeFormatter;

public class MediminderSearchUI extends JFrame {
    private final JTextField searchField = new JTextField();
    private final JTextField locationField = new JTextField();
    private final JTextArea results = new JTextArea();
    private final JLabel currentTime = new JLabel(" ", SwingConstants.CENTER);
    private final Timer clockTimer = new Timer(1000, event -> updateClock());

    public MediminderSearchUI() {
        super("MediMinder - Medicine & Pharmacy Search");
        MediminderTheme.install();
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(900, 600);
        getContentPane().setBackground(MediminderTheme.BACKGROUND);
        setLayout(new BorderLayout(12, 12));

        // Header: back button + search box
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(20, 25, 0, 25));
        JButton back = new JButton("← Menu");
        back.addActionListener(event -> {
            new MediminderMainMenuUI().setVisible(true);
            dispose();
        });
        searchField.setToolTipText("Search your saved medicines by name or dosage");
        searchField.setPreferredSize(new Dimension(400, 36));
        JButton search = new JButton("Search");
        JPanel searchBox = new JPanel(new BorderLayout(8, 0));
        searchBox.setOpaque(false);
        searchBox.add(searchField, BorderLayout.CENTER);
        searchBox.add(search, BorderLayout.EAST);
        header.add(back, BorderLayout.WEST);
        header.add(searchBox, BorderLayout.CENTER);
        currentTime.setFont(new Font("SansSerif", Font.BOLD, 15));
        header.add(currentTime, BorderLayout.EAST);
        search.addActionListener(event -> refreshResults());
        searchField.addActionListener(event -> refreshResults());
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { refreshResults(); }
            @Override public void removeUpdate(DocumentEvent event) { refreshResults(); }
            @Override public void changedUpdate(DocumentEvent event) { refreshResults(); }
        });

        // Results area
        results.setEditable(false);
        results.setLineWrap(true);
        results.setWrapStyleWord(true);
        results.setFont(new Font("SansSerif", Font.PLAIN, 15));
        results.setBackground(new Color(236, 245, 250));
        results.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        JScrollPane resultScroll = new JScrollPane(results);
        resultScroll.setBorder(BorderFactory.createEmptyBorder(0, 25, 0, 25));

        // Pharmacy controls
        JPanel controls = new JPanel(new GridBagLayout());
        controls.setOpaque(false);
        controls.setBorder(BorderFactory.createEmptyBorder(0, 25, 16, 25));
        place(controls, new JLabel("City / neighborhood (location is entered manually):"), 0, 0, 0);
        place(controls, locationField, 1, 0, 1);
        place(controls, button("Find nearby pharmacies", this::openMapSearch), 2, 0, 0);

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(header, BorderLayout.NORTH);
        JLabel explanation = new JLabel("Search your medicines and find nearby pharmacies",
            SwingConstants.CENTER);
        explanation.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        north.add(explanation, BorderLayout.SOUTH);
        add(north, BorderLayout.NORTH);
        add(resultScroll, BorderLayout.CENTER);
        add(controls, BorderLayout.SOUTH);
        refreshResults();
        updateClock();
        clockTimer.start();
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) { clockTimer.stop(); }
        });
        setLocationRelativeTo(null);
    }

    private void updateClock() {
        currentTime.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
    }

    private static JButton button(String text, Runnable action) {
        JButton button = new JButton(text);
        button.addActionListener(event -> action.run());
        return button;
    }

    private static void place(JPanel panel, Component component, int x, int y, double weightX) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(3, 5, 3, 5);
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.gridx = x;
        constraints.gridy = y;
        constraints.weightx = weightX;
        panel.add(component, constraints);
    }

    private static boolean matches(String query, String... fields) {
        for (String field : fields) {
            if (field.toLowerCase().contains(query)) {
                return true;
            }
        }
        return false;
    }

    private void refreshResults() {
        String query = searchField.getText().trim().toLowerCase();
        StringBuilder text = new StringBuilder();
        MediminderStore.Medicine matched = null;
        for (MediminderStore.Medicine medicine : MediminderStore.getMedicines()) {
            if (!matches(query, medicine.name, medicine.dosage)) continue;
            if (matched == null) matched = medicine;
            text.append("MEDICINE: ").append(medicine.name)
                .append("\nDosage: ").append(medicine.dosage)
                .append("\nSchedule: ").append(medicine.times.stream()
                    .map(LocalTime::toString).collect(java.util.stream.Collectors.joining(", ")))
                .append("\nSupply: ").append(medicine.quantityRemaining)
                .append(" doses (~").append(MediminderStore.getSupplyDays(medicine))
                .append(" days remaining)")
                .append(medicine.hardToFind ? "\nHard-to-find alert: 14-day threshold" : "")
                .append("\n\n");
        }
        if (matched == null) {
            text.append(query.isEmpty() ? "No medicines have been added yet."
                : "No saved medicine matches that search.");
        } else {
            text.append("To find a pharmacy for ").append(matched.name)
                .append(", enter a city or neighborhood below and choose Find nearby pharmacies.");
        }
        results.setText(text.toString());
        results.setCaretPosition(0);
    }
    private void openMapSearch() {
        String medicine = searchField.getText().trim();
        if (medicine.isEmpty()) {
            showError("Enter a medicine name before searching for nearby pharmacies.");
            return;
        }
        String location = locationField.getText().trim();
        String query = "pharmacy " + medicine + (location.isEmpty() ? "" : " " + location);
        try {
            if (!Desktop.isDesktopSupported()
                    || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                throw new IOException("Opening web links is not supported on this computer.");
            }
            String encoded = URLEncoder.encode(query, "UTF-8").replace("+", "%20");
            Desktop.getDesktop().browse(URI.create(
                "https://www.openstreetmap.org/search?query=" + encoded));
        } catch (IOException | RuntimeException ex) {
            showError("Could not open the pharmacy map: " + ex.getMessage());
        }
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "MediMinder", JOptionPane.ERROR_MESSAGE);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MediminderSearchUI().setVisible(true));
    }
}
