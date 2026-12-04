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
        MediminderReminderService.start();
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
        place(controls, button("My pharmacies", this::showMyPharmacies), 2, 1, 0);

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
    /** Add or remove saved pharmacies and record their stock for each medicine. */
    private void showMyPharmacies() {
        JDialog dialog = new JDialog(this, "My Pharmacies", true);
        JComboBox<MediminderStore.Medicine> medicine = new JComboBox<MediminderStore.Medicine>(
            MediminderStore.getMedicines().toArray(new MediminderStore.Medicine[0]));
        DefaultListModel<String> rows = new DefaultListModel<String>();
        JList<String> list = new JList<String>(rows);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        Runnable refresh = () -> {
            int selected = list.getSelectedIndex();
            MediminderStore.Medicine current = (MediminderStore.Medicine) medicine.getSelectedItem();
            rows.clear();
            for (MediminderStore.Pharmacy pharmacy : MediminderStore.getPharmacies()) {
                rows.addElement(pharmacy + (current == null ? ""
                    : " - " + MediminderStore.getPharmacyStock(pharmacy, current.id)));
            }
            if (selected < rows.size()) list.setSelectedIndex(selected);
        };
        medicine.addActionListener(event -> refresh.run());

        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.add(new JLabel("Stock status for medicine:"), BorderLayout.WEST);
        top.add(medicine, BorderLayout.CENTER);

        JPanel manage = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        manage.add(button("Add pharmacy", () -> addPharmacy(dialog, refresh)));
        manage.add(button("Remove selected", () -> {
            int index = list.getSelectedIndex();
            if (index < 0) {
                showError("Select a pharmacy first.");
            } else if (JOptionPane.showConfirmDialog(dialog, "Remove the selected pharmacy?",
                    "Remove pharmacy", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                attempt(() -> MediminderStore.removePharmacy(
                    MediminderStore.getPharmacies().get(index).id));
                refresh.run();
            }
        }));

        JPanel stock = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        String[][] choices = {{"Mark in stock", "IN_STOCK"},
            {"Mark out of stock", "OUT_OF_STOCK"}, {"Mark not checked", "UNKNOWN"}};
        for (String[] choice : choices) {
            stock.add(button(choice[0], () -> {
                int index = list.getSelectedIndex();
                MediminderStore.Medicine current =
                    (MediminderStore.Medicine) medicine.getSelectedItem();
                if (current == null) {
                    showError("Add a medicine before recording stock.");
                } else if (index < 0) {
                    showError("Select a pharmacy first.");
                } else {
                    attempt(() -> MediminderStore.setPharmacyStock(
                        MediminderStore.getPharmacies().get(index).id, current.id, choice[1]));
                    refresh.run();
                }
            }));
        }

        JPanel bottom = new JPanel(new GridLayout(0, 1, 0, 8));
        bottom.add(manage);
        bottom.add(stock);

        JPanel content = new JPanel(new BorderLayout(8, 8));
        content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        content.add(top, BorderLayout.NORTH);
        content.add(new JScrollPane(list), BorderLayout.CENTER);
        content.add(bottom, BorderLayout.SOUTH);
        refresh.run();
        dialog.setContentPane(content);
        dialog.setSize(580, 360);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void addPharmacy(JDialog owner, Runnable refresh) {
        JTextField name = new JTextField(20);
        JTextField location = new JTextField(20);
        JPanel fields = new JPanel(new GridLayout(0, 1, 6, 6));
        fields.add(new JLabel("Pharmacy name:"));
        fields.add(name);
        fields.add(new JLabel("City / neighborhood:"));
        fields.add(location);
        if (JOptionPane.showConfirmDialog(owner, fields, "Add pharmacy",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            attempt(() -> MediminderStore.addPharmacy(name.getText(), location.getText()));
            refresh.run();
        }
    }

    private void attempt(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            showError(ex.getMessage());
        }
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
