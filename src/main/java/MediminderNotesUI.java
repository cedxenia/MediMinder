import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.LocalTime;

public class MediminderNotesUI extends JFrame {
    private static final DateTimeFormatter DATE_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private final DefaultTableModel notesModel = new DefaultTableModel(
        new Object[] {"Date", "Medicine", "Category", "Feeling", "Note", "Record"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    private final JTable notesTable = new JTable(notesModel);
    private final JComboBox<Integer> period = new JComboBox<Integer>(
        new Integer[] {14, 30, 90});
    private final JTextField search = new JTextField(12);
    private final JComboBox<String> categoryFilter = new JComboBox<String>();
    private final JComboBox<String> medicineFilter = new JComboBox<String>();
    private final JLabel currentTime = new JLabel(" ", SwingConstants.CENTER);
    private final Timer clockTimer = new Timer(1000, event -> updateClock());

    public MediminderNotesUI() {
        super("MediMinder - Health Notes & Summary");
        MediminderTheme.install();
        MediminderReminderService.start();
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(950, 620);
        getContentPane().setBackground(MediminderTheme.BACKGROUND);
        setLayout(new BorderLayout(12, 12));

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(20, 25, 0, 25));
        JButton back = new JButton("← Menu");
        back.addActionListener(event -> {
            new MediminderMainMenuUI().setVisible(true);
            dispose();
        });
        JLabel title = new JLabel("HEALTH NOTES & DOCTOR SUMMARY", SwingConstants.CENTER);
        title.setFont(new Font("SansSerif", Font.BOLD, 25));
        currentTime.setFont(new Font("SansSerif", Font.BOLD, 15));
        header.add(back, BorderLayout.WEST);
        header.add(title, BorderLayout.CENTER);
        header.add(currentTime, BorderLayout.EAST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        actions.setOpaque(false);
        JButton addNote = new JButton("Add health note");
        JButton profile = new JButton("Allergies & conditions");
        JButton report = new JButton("Generate summary");
        JButton refresh = new JButton("Refresh notes");
        JButton editNote = new JButton("Edit selected note");
        JButton deleteNote = new JButton("Delete selected note");
        JButton deleteAllNotes = new JButton("Delete all notes");
        JButton calendar = new JButton("Calendar");
        JButton exportNotesButton = new JButton("Export notes CSV");
        JButton exportSummaryButton = new JButton("Export summary TXT");
        period.setSelectedItem(14);
        // Three short rows so every control is visible at the default window size
        actions.setLayout(new GridLayout(0, 1));
        actions.add(row(new JLabel("Period:"), period, new JLabel("Search:"), search,
            new JLabel("Category:"), categoryFilter, new JLabel("Medicine:"), medicineFilter));
        actions.add(row(addNote, editNote, deleteNote, deleteAllNotes, profile));
        actions.add(row(report, calendar, exportNotesButton, exportSummaryButton, refresh));
        period.addActionListener(event -> refreshNotes());
        categoryFilter.addActionListener(event -> refreshNotes());
        medicineFilter.addActionListener(event -> refreshNotes());
        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent event) { refreshNotes(); }
            public void removeUpdate(javax.swing.event.DocumentEvent event) { refreshNotes(); }
            public void changedUpdate(javax.swing.event.DocumentEvent event) { refreshNotes(); }
        });
        addNote.addActionListener(event -> showAddNoteDialog());
        profile.addActionListener(event -> showHealthProfileDialog());
        report.addActionListener(event -> showReport());
        refresh.addActionListener(event -> refreshNotes());
        deleteNote.addActionListener(event -> deleteSelectedNote());
        editNote.addActionListener(event -> editSelectedNote());
        deleteAllNotes.addActionListener(event -> deleteAllNotes());
        calendar.addActionListener(event -> showCalendar());
        exportNotesButton.addActionListener(event -> exportNotes());
        exportSummaryButton.addActionListener(event -> exportSummary());
        refreshFilters();

        notesTable.setRowHeight(26);
        notesTable.setFillsViewportHeight(true);
        notesTable.getColumnModel().removeColumn(notesTable.getColumnModel().getColumn(5));
        JScrollPane notesScroll = new JScrollPane(notesTable);
        notesScroll.setBorder(BorderFactory.createEmptyBorder(0, 20, 0, 20));
        JLabel hint = new JLabel("Personal notes only; this journal is not medical advice.",
            SwingConstants.CENTER);
        hint.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(header, BorderLayout.NORTH);
        north.add(actions, BorderLayout.SOUTH);
        add(north, BorderLayout.NORTH);
        add(notesScroll, BorderLayout.CENTER);
        add(hint, BorderLayout.SOUTH);
        refreshNotes();
        updateClock();
        clockTimer.start();
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) { clockTimer.stop(); }
        });
        setLocationRelativeTo(null);
    }

    private static JPanel row(JComponent... items) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        panel.setOpaque(false);
        for (JComponent item : items) panel.add(item);
        return panel;
    }

    private void updateClock() {
        currentTime.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
    }

    private void refreshNotes() {
        notesModel.setRowCount(0);
        Integer days = (Integer) period.getSelectedItem();
        LocalDate cutoff = LocalDate.now().minusDays(days == null ? 90 : days - 1);
        String query = search.getText().trim().toLowerCase();
        String selectedCategory = (String) categoryFilter.getSelectedItem();
        String selectedMedicine = (String) medicineFilter.getSelectedItem();
        for (MediminderStore.HealthNote note : MediminderStore.getNotes()) {
            if (note.createdAt.toLocalDate().isBefore(cutoff)) {
                continue;
            }
            MediminderStore.Medicine medicine = MediminderStore.findMedicine(note.medicineId);
            String medicineName = note.medicineId == null ? "General"
                : medicine == null ? "Medicine removed" : medicine.name;
            String category = note.category == null ? "General" : note.category;
            if (selectedCategory != null && !"All categories".equals(selectedCategory)
                    && !selectedCategory.equals(category)) continue;
            if (selectedMedicine != null && !"All medicines".equals(selectedMedicine)
                    && !selectedMedicine.equals(medicineName)) continue;
            String searchable = (medicineName + " " + category + " " + note.feeling + " "
                + note.details + " " + note.createdAt.format(DATE_FORMAT)).toLowerCase();
            if (!searchable.contains(query)) continue;
            notesModel.addRow(new Object[] {
                note.createdAt.format(DATE_FORMAT),
                medicineName,
                category,
                note.feeling,
                note.details,
                note
            });
        }
    }

    private void deleteSelectedNote() {
        int row = notesTable.getSelectedRow();
        if (row < 0) {
            showError("Select a note to delete.");
            return;
        }
        int modelRow = notesTable.convertRowIndexToModel(row);
        MediminderStore.HealthNote note =
            (MediminderStore.HealthNote) notesModel.getValueAt(modelRow, 5);
        int result = JOptionPane.showConfirmDialog(this,
            "Delete this note permanently?", "Delete note", JOptionPane.YES_NO_OPTION);
        if (result == JOptionPane.YES_OPTION) {
            try {
                MediminderStore.deleteNote(note);
                refreshFilters();
                refreshNotes();
            } catch (IllegalArgumentException ex) {
                showError(ex.getMessage());
            } catch (IllegalStateException ex) {
                showError(ex.getMessage());
            }
        }
    }

    private MediminderStore.HealthNote selectedNote() {
        int row = notesTable.getSelectedRow();
        if (row < 0) {
            showError("Select a note first.");
            return null;
        }
        int modelRow = notesTable.convertRowIndexToModel(row);
        return (MediminderStore.HealthNote) notesModel.getValueAt(modelRow, 5);
    }

    private void editSelectedNote() {
        MediminderStore.HealthNote note = selectedNote();
        if (note == null) return;
        JComboBox<String> feeling = new JComboBox<String>(
            new String[] {"Fine", "Dizzy", "Nauseous", "Headache", "Other"});
        feeling.setEditable(true);
        feeling.setSelectedItem(note.feeling);
        JComboBox<String> category = new JComboBox<String>(
            MediminderStore.getNoteCategories().toArray(new String[0]));
        category.setEditable(true);
        category.setSelectedItem(note.category == null ? "General" : note.category);
        JTextArea details = new JTextArea(note.details, 5, 28);
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
        fields.add(new JLabel("Category:"));
        fields.add(category);
        fields.add(new JLabel("How did you feel?"));
        fields.add(feeling);
        fields.add(new JLabel("Details:"));
        fields.add(new JScrollPane(details));
        int result = JOptionPane.showConfirmDialog(this, fields, "Edit health note",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result == JOptionPane.OK_OPTION) {
            try {
                MediminderStore.updateNote(note, String.valueOf(feeling.getEditor().getItem()),
                    details.getText(), String.valueOf(category.getEditor().getItem()));
                refreshFilters();
                refreshNotes();
            } catch (IllegalArgumentException ex) {
                showError(ex.getMessage());
            } catch (IllegalStateException ex) {
                showError(ex.getMessage());
            }
        }
    }

    private void refreshFilters() {
        String oldCategory = (String) categoryFilter.getSelectedItem();
        String oldMedicine = (String) medicineFilter.getSelectedItem();
        categoryFilter.removeAllItems();
        categoryFilter.addItem("All categories");
        for (String category : MediminderStore.getNoteCategories()) categoryFilter.addItem(category);
        if (oldCategory != null) categoryFilter.setSelectedItem(oldCategory);
        java.util.Set<String> medicines = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (MediminderStore.HealthNote note : MediminderStore.getNotes()) {
            MediminderStore.Medicine medicine = MediminderStore.findMedicine(note.medicineId);
            medicines.add(note.medicineId == null ? "General"
                : medicine == null ? "Medicine removed" : medicine.name);
        }
        medicineFilter.removeAllItems();
        medicineFilter.addItem("All medicines");
        for (String medicine : medicines) medicineFilter.addItem(medicine);
        if (oldMedicine != null) medicineFilter.setSelectedItem(oldMedicine);
    }

    private void showCalendar() {
        JDialog dialog = new JDialog(this, "Notes calendar", true);
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        JPanel monthControls = new JPanel(new BorderLayout());
        JButton previous = new JButton("<");
        JButton next = new JButton(">");
        JLabel monthLabel = new JLabel("", SwingConstants.CENTER);
        monthControls.add(previous, BorderLayout.WEST);
        monthControls.add(monthLabel, BorderLayout.CENTER);
        monthControls.add(next, BorderLayout.EAST);
        JPanel days = new JPanel(new GridLayout(0, 7, 4, 4));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(monthControls, BorderLayout.NORTH);
        panel.add(days, BorderLayout.CENTER);
        final YearMonth[] month = {YearMonth.now()};
        Runnable render = () -> {
            monthLabel.setText(month[0].getMonth().toString() + " " + month[0].getYear());
            days.removeAll();
            for (String day : new String[] {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"}) {
                days.add(new JLabel(day, SwingConstants.CENTER));
            }
            int offset = month[0].atDay(1).getDayOfWeek().getValue() - 1;
            for (int i = 0; i < offset; i++) days.add(new JLabel(""));
            for (int d = 1; d <= month[0].lengthOfMonth(); d++) {
                final LocalDate date = month[0].atDay(d);
                int count = 0;
                for (MediminderStore.HealthNote n : MediminderStore.getNotes())
                    if (n.createdAt.toLocalDate().equals(date)) count++;
                JButton dateButton = new JButton(count == 0 ? String.valueOf(d) : d + " (" + count + ")");
                dateButton.addActionListener(event -> {
                    StringBuilder text = new StringBuilder();
                    for (MediminderStore.HealthNote n : MediminderStore.getNotes()) {
                        if (n.createdAt.toLocalDate().equals(date)) {
                            text.append(n.createdAt.format(DATE_FORMAT)).append("  [")
                                .append(n.category == null ? "General" : n.category).append("] ")
                                .append(n.feeling).append(" — ").append(n.details).append('\n');
                        }
                    }
                    JOptionPane.showMessageDialog(dialog,
                        text.length() == 0 ? "No notes for this day." : text.toString(),
                        date.toString(), JOptionPane.INFORMATION_MESSAGE);
                });
                days.add(dateButton);
            }
            days.revalidate();
            days.repaint();
        };
        previous.addActionListener(event -> { month[0] = month[0].minusMonths(1); render.run(); });
        next.addActionListener(event -> { month[0] = month[0].plusMonths(1); render.run(); });
        render.run();
        dialog.setContentPane(panel);
        dialog.setSize(560, 420);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void exportNotes() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new java.io.File("mediminder-notes.csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        StringBuilder csv = new StringBuilder("Date,Medicine,Category,Feeling,Details\n");
        for (MediminderStore.HealthNote note : MediminderStore.getNotes()) {
            MediminderStore.Medicine medicine = MediminderStore.findMedicine(note.medicineId);
            appendCsv(csv, note.createdAt.format(DATE_FORMAT));
            appendCsv(csv, note.medicineId == null ? "General" : medicine == null ? "Medicine removed" : medicine.name);
            appendCsv(csv, note.category == null ? "General" : note.category);
            appendCsv(csv, note.feeling);
            appendCsv(csv, note.details);
            csv.append('\n');
        }
        writeExport(chooser.getSelectedFile().toPath(), csv.toString());
    }

    private void appendCsv(StringBuilder output, String value) {
        if (output.charAt(output.length() - 1) != '\n') output.append(',');
        output.append('"').append(value == null ? "" : value.replace("\"", "\"\"")).append('"');
    }

    private void exportSummary() {
        int days = (Integer) period.getSelectedItem();
        try {
            String report = MediminderStore.buildReport(days);
            JFileChooser chooser = new JFileChooser();
            chooser.setSelectedFile(new java.io.File("mediminder-summary.txt"));
            if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION)
                writeExport(chooser.getSelectedFile().toPath(), report);
        } catch (IllegalArgumentException ex) {
            showError(ex.getMessage());
        }
    }

    private void writeExport(Path path, String content) {
        try {
            Files.write(path, content.getBytes(StandardCharsets.UTF_8));
            JOptionPane.showMessageDialog(this, "Export saved to " + path.toAbsolutePath());
        } catch (java.io.IOException ex) {
            showError("Could not write the export file: " + ex.getMessage());
        }
    }

    private void deleteAllNotes() {
        int result = JOptionPane.showConfirmDialog(this,
            "Delete all saved health notes permanently?",
            "Delete all notes", JOptionPane.YES_NO_OPTION);
        if (result == JOptionPane.YES_OPTION) {
            try {
                MediminderStore.deleteAllNotes();
                refreshFilters();
                refreshNotes();
            } catch (IllegalStateException ex) {
                showError(ex.getMessage());
            }
        }
    }

    private void showAddNoteDialog() {
        java.util.List<MediminderStore.Medicine> medicines =
            new java.util.ArrayList<MediminderStore.Medicine>();
        java.util.List<MediminderStore.Dose> takenDoses = MediminderStore.getDoses();
        for (MediminderStore.Medicine candidate : MediminderStore.getMedicines()) {
            for (MediminderStore.Dose dose : takenDoses) {
                if (dose.medicineId.equals(candidate.id) && "TAKEN".equals(dose.status)) {
                    medicines.add(candidate);
                    break;
                }
            }
        }
        medicines.add(0, null);
        JComboBox<MediminderStore.Medicine> medicine = new JComboBox<MediminderStore.Medicine>(
            medicines.toArray(new MediminderStore.Medicine[medicines.size()]));
        medicine.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focused) {
                super.getListCellRendererComponent(list,
                    value == null ? "General (no medicine)" : value.toString(),
                    index, selected, focused);
                return this;
            }
        });
        JComboBox<DoseChoice> dose = new JComboBox<DoseChoice>();
        refreshDoseChoices(dose, (MediminderStore.Medicine) medicine.getSelectedItem());
        medicine.addActionListener(event -> refreshDoseChoices(
            dose, (MediminderStore.Medicine) medicine.getSelectedItem()));
        JComboBox<String> feeling = new JComboBox<String>(
            new String[] {"Fine", "Dizzy", "Nauseous", "Headache", "Other"});
        feeling.setEditable(true);
        JComboBox<String> category = new JComboBox<String>(
            MediminderStore.getNoteCategories().toArray(new String[0]));
        category.setEditable(true);
        JTextArea details = new JTextArea(5, 28);
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
        fields.add(new JLabel("Medicine:"));
        fields.add(medicine);
        fields.add(new JLabel("Category:"));
        fields.add(category);
        fields.add(new JLabel("Taken dose:"));
        fields.add(dose);
        fields.add(new JLabel("How did you feel?"));
        fields.add(feeling);
        fields.add(new JLabel("Optional details:"));
        fields.add(new JScrollPane(details));

        int result = JOptionPane.showConfirmDialog(this, fields, "Add health note",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return;
        }
        MediminderStore.Medicine selectedMedicine =
            (MediminderStore.Medicine) medicine.getSelectedItem();
        DoseChoice selectedDose = (DoseChoice) dose.getSelectedItem();
        Object selectedFeeling = feeling.getEditor().getItem();
        try {
            if (selectedMedicine != null && selectedDose == null) {
                throw new IllegalArgumentException("Select a taken dose.");
            }
            MediminderStore.addNote(selectedMedicine == null ? null : selectedMedicine.id,
                selectedDose == null ? null : selectedDose.scheduledAt,
                selectedFeeling == null ? "" : selectedFeeling.toString(), details.getText(),
                String.valueOf(category.getEditor().getItem()));
            refreshNotes();
            refreshFilters();
        } catch (IllegalArgumentException ex) {
            showError(ex.getMessage());
        } catch (IllegalStateException ex) {
            showError(ex.getMessage());
        }
    }

    private void refreshDoseChoices(JComboBox<DoseChoice> choices,
            MediminderStore.Medicine medicine) {
        choices.removeAllItems();
        if (medicine == null) {
            return;
        }
        java.util.List<MediminderStore.Dose> doses =
            new java.util.ArrayList<MediminderStore.Dose>(MediminderStore.getDoses());
        java.util.Collections.sort(doses, (first, second) ->
            second.scheduledAt.compareTo(first.scheduledAt));
        for (MediminderStore.Dose dose : doses) {
            if (dose.medicineId.equals(medicine.id) && "TAKEN".equals(dose.status)) {
                choices.addItem(new DoseChoice(medicine.name, dose.scheduledAt));
            }
        }
    }

    private static final class DoseChoice {
        private final String medicineName;
        private final LocalDateTime scheduledAt;

        private DoseChoice(String medicineName, LocalDateTime scheduledAt) {
            this.medicineName = medicineName;
            this.scheduledAt = scheduledAt;
        }

        @Override
        public String toString() {
            return medicineName + " — " + scheduledAt.format(DATE_FORMAT);
        }
    }

    private void showHealthProfileDialog() {
        JTextArea allergies = new JTextArea(MediminderStore.getAllergies(), 4, 30);
        JTextArea conditions = new JTextArea(MediminderStore.getConditions(), 4, 30);
        JPanel fields = new JPanel(new GridLayout(0, 1, 6, 6));
        fields.add(new JLabel("Allergies (optional):"));
        fields.add(new JScrollPane(allergies));
        fields.add(new JLabel("Conditions (optional):"));
        fields.add(new JScrollPane(conditions));
        int result = JOptionPane.showConfirmDialog(this, fields,
            "Allergies & conditions", JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE);
        if (result == JOptionPane.OK_OPTION) {
            try {
                MediminderStore.setHealthProfile(allergies.getText(), conditions.getText());
            } catch (IllegalStateException ex) {
                showError(ex.getMessage());
            }
        }
    }

    private void showReport() {
        int days = (Integer) period.getSelectedItem();
        String report;
        try {
            report = MediminderStore.buildReport(days);
        } catch (IllegalArgumentException ex) {
            showError(ex.getMessage());
            return;
        }
        JTextArea reportText = new JTextArea(report, 22, 65);
        reportText.setEditable(false);
        reportText.setCaretPosition(0);
        JScrollPane scroll = new JScrollPane(reportText);
        JButton copy = new JButton("Copy report");
        copy.addActionListener(event -> {
            try {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(reportText.getText()), null);
                JOptionPane.showMessageDialog(this, "Summary copied to clipboard.");
            } catch (HeadlessException ex) {
                showError("Clipboard access is unavailable in this environment.");
            } catch (SecurityException ex) {
                showError("Permission to access the clipboard was denied.");
            }
        });
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.add(scroll, BorderLayout.CENTER);
        panel.add(copy, BorderLayout.SOUTH);
        JOptionPane.showMessageDialog(this, panel,
            "Doctor visit summary (" + days + " days)", JOptionPane.INFORMATION_MESSAGE);
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "MediMinder", JOptionPane.ERROR_MESSAGE);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MediminderNotesUI().setVisible(true));
    }
}

