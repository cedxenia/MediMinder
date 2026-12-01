import java.io.Serializable;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

public final class MediminderStore {
    private static final Path DATA_FILE = Paths.get(
        System.getProperty("user.home"), ".mediminder", "mediminder-data.json");
    private static final Path LEGACY_DATA_FILE = Paths.get(
        System.getProperty("user.home"), ".mediminder", "mediminder-data.bin");
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting()
        .registerTypeAdapter(LocalTime.class, new LocalTimeAdapter())
        .registerTypeAdapter(LocalDate.class, new DateAdapter())
        .registerTypeAdapter(LocalDateTime.class, new DateTimeAdapter()).create();
    private static final DateTimeFormatter DATE_TIME_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static Data data = load();

    private MediminderStore() {
    }

    public static synchronized List<Medicine> getMedicines() {
        return Collections.unmodifiableList(new ArrayList<Medicine>(data.medicines));
    }

    public static synchronized String getUserName() {
        return data.userName == null ? "" : data.userName;
    }

    public static synchronized void setUserName(String userName) {
        if (userName == null || userName.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter your name.");
        }
        data.userName = userName.trim();
        save();
    }

    public static synchronized Medicine findMedicine(String id) {
        for (Medicine medicine : data.medicines) {
            if (medicine.id.equals(id)) {
                return medicine;
            }
        }
        return null;
    }

    public static synchronized Medicine addMedicine(String name, String dosage,
            List<LocalTime> times, int quantity, boolean hardToFind) {
        return addMedicine(name, dosage, times, quantity, hardToFind, 0);
    }

    public static synchronized Medicine addMedicine(String name, String dosage,
            List<LocalTime> times, int quantity, boolean hardToFind, int intervalHours) {
        return addMedicineWithInterval(name, dosage, times, quantity, hardToFind,
            intervalHours * 60);
    }

    public static synchronized Medicine addMedicineWithInterval(String name, String dosage,
            List<LocalTime> times, int quantity, boolean hardToFind, int intervalMinutes) {
        return addMedicineWithIntervalSeconds(name, dosage, times, quantity, hardToFind,
            intervalMinutes * 60);
    }

    public static synchronized Medicine addMedicineWithIntervalSeconds(String name, String dosage,
            List<LocalTime> times, int quantity, boolean hardToFind, int intervalSeconds) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter a medicine name.");
        }
        if (dosage == null || dosage.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter a dosage.");
        }
        if (times == null || times.isEmpty()) {
            throw new IllegalArgumentException("Enter at least one reminder time.");
        }
        if (quantity < 1) {
            throw new IllegalArgumentException("Quantity must be greater than zero.");
        }
        if (intervalSeconds < 0 || intervalSeconds >= 24 * 60 * 60) {
            throw new IllegalArgumentException("Repeat interval must be from 1 second to 23 hours 59 minutes 59 seconds.");
        }

        List<LocalTime> schedule = new ArrayList<LocalTime>(times);
        LocalTime firstDoseTime = schedule.get(0);
        Collections.sort(schedule);
        Medicine medicine = new Medicine(UUID.randomUUID().toString(),
            name.trim(), dosage.trim(), schedule, quantity, LocalDate.now(), hardToFind,
            intervalSeconds, firstDoseTime);
        data.medicines.add(medicine);
        save();
        return medicine;
    }

    public static synchronized List<LocalTime> getScheduledTimes(Medicine medicine, LocalDate date) {
        long interval = medicine.intervalSeconds > 0 ? medicine.intervalSeconds
            : medicine.intervalMinutes * 60L;
        if (interval <= 0) return medicine.times;
        LocalDateTime anchor = LocalDateTime.of(medicine.startDate,
            medicine.firstDoseTime == null ? medicine.times.get(0) : medicine.firstDoseTime);
        LocalDateTime midnight = date.atStartOfDay();
        long delta = java.time.Duration.between(anchor, midnight).getSeconds();
        long offset = delta <= 0 ? 0 : ((delta + interval - 1) / interval) * interval;
        LocalDateTime candidate = anchor.plusSeconds(offset);
        while (candidate.toLocalDate().isBefore(date)) candidate = candidate.plusSeconds(interval);
        List<LocalTime> times = new ArrayList<LocalTime>();
        while (candidate.toLocalDate().equals(date)) {
            times.add(candidate.toLocalTime());
            candidate = candidate.plusSeconds(interval);
        }
        return times;
    }

    public static synchronized void updateSupply(String medicineId, int quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("Quantity cannot be negative.");
        }
        Medicine medicine = requireMedicine(medicineId);
        medicine.quantityRemaining = quantity;
        save();
    }

    public static synchronized void setHardToFind(String medicineId, boolean value) {
        requireMedicine(medicineId).hardToFind = value;
        save();
    }

    public static synchronized void removeMedicine(String medicineId) {
        requireMedicine(medicineId);
        data.medicines.removeIf(medicine -> medicine.id.equals(medicineId));
        data.doses.removeIf(dose -> dose.medicineId.equals(medicineId));
        data.notes.removeIf(note -> note.medicineId.equals(medicineId));
        for (Pharmacy pharmacy : data.pharmacies) {
            pharmacy.stockByMedicine.remove(medicineId);
        }
        save();
    }

    public static synchronized void clearDoseRecord(String medicineId,
            LocalDateTime scheduledAt) {
        Medicine medicine = requireMedicine(medicineId);
        Dose dose = findDose(medicineId, scheduledAt);
        if (dose == null) {
            throw new IllegalArgumentException("There is no saved status for this dose.");
        }
        if ("TAKEN".equals(dose.status)) {
            medicine.quantityRemaining++;
        }
        data.doses.remove(dose);
        data.notes.removeIf(note -> note.medicineId.equals(medicineId)
            && note.scheduledAt.equals(scheduledAt));
        save();
    }

    public static synchronized int getSupplyDays(Medicine medicine) {
        if (medicine.times.isEmpty()) {
            return 0;
        }
        return medicine.quantityRemaining / medicine.times.size();
    }

    public static synchronized int getLowSupplyThreshold(Medicine medicine) {
        return medicine.hardToFind ? 14 : 3;
    }

    public static synchronized void markDose(String medicineId, LocalDateTime scheduledAt,
            String status) {
        if (!"TAKEN".equals(status) && !"SKIPPED".equals(status)) {
            throw new IllegalArgumentException("Dose status must be TAKEN or SKIPPED.");
        }
        Medicine medicine = requireMedicine(medicineId);
        Dose dose = findDose(medicineId, scheduledAt);
        String oldStatus = dose == null ? "" : dose.status;
        if (status.equals(oldStatus)) {
            return;
        }
        if ("TAKEN".equals(status) && !"TAKEN".equals(oldStatus)) {
            if (medicine.quantityRemaining < 1) {
                throw new IllegalArgumentException("No doses remain in the recorded supply.");
            }
            medicine.quantityRemaining--;
        } else if ("TAKEN".equals(oldStatus)) {
            medicine.quantityRemaining++;
        }
        if (dose == null) {
            dose = new Dose(medicineId, scheduledAt);
            data.doses.add(dose);
        }
        dose.status = status;
        save();
    }

    public static synchronized String getDoseStatus(String medicineId, LocalDateTime scheduledAt) {
        Dose dose = findDose(medicineId, scheduledAt);
        return dose == null ? "" : dose.status;
    }

    public static synchronized List<Dose> getDoses() {
        return Collections.unmodifiableList(new ArrayList<Dose>(data.doses));
    }

    public static synchronized void addNote(String medicineId, LocalDateTime scheduledAt,
            String feeling, String details) {
        addNote(medicineId, scheduledAt, feeling, details, "General");
    }

    public static synchronized void addNote(String medicineId, LocalDateTime scheduledAt,
            String feeling, String details, String category) {
        if (feeling == null || feeling.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter how you felt.");
        }
        if (category == null || category.trim().isEmpty()) {
            throw new IllegalArgumentException("Choose or enter a note category.");
        }
        if (medicineId != null) {
            requireMedicine(medicineId);
            if (scheduledAt == null || !"TAKEN".equals(getDoseStatus(medicineId, scheduledAt))) {
                throw new IllegalArgumentException("Mark this dose as taken before adding a health note.");
            }
        } else {
            scheduledAt = null;
        }
        data.notes.add(new HealthNote(medicineId, LocalDateTime.now(),
            scheduledAt, feeling.trim(), details == null ? "" : details.trim(), category.trim()));
        save();
    }

    public static synchronized void updateNote(HealthNote note, String feeling,
            String details, String category) {
        if (note == null || !data.notes.contains(note)) {
            throw new IllegalArgumentException("The selected note no longer exists.");
        }
        if (feeling == null || feeling.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter how you felt.");
        }
        if (category == null || category.trim().isEmpty()) {
            throw new IllegalArgumentException("Choose or enter a note category.");
        }
        note.feeling = feeling.trim();
        note.details = details == null ? "" : details.trim();
        note.category = category.trim();
        save();
    }

    public static synchronized List<String> getNoteCategories() {
        Set<String> categories = new HashSet<String>();
        categories.add("General");
        categories.add("Symptom");
        categories.add("Appointment");
        categories.add("Question");
        for (HealthNote note : data.notes) {
            if (note.category != null && !note.category.trim().isEmpty()) {
                categories.add(note.category);
            }
        }
        List<String> result = new ArrayList<String>(categories);
        Collections.sort(result, String.CASE_INSENSITIVE_ORDER);
        return result;
    }

    public static synchronized List<HealthNote> getNotes() {
        return Collections.unmodifiableList(new ArrayList<HealthNote>(data.notes));
    }

    public static synchronized void deleteNote(HealthNote note) {
        if (note == null || !data.notes.remove(note)) {
            throw new IllegalArgumentException("The selected note no longer exists.");
        }
        save();
    }

    public static synchronized void deleteAllNotes() {
        data.notes.clear();
        save();
    }

    public static synchronized void setHealthProfile(String allergies, String conditions) {
        data.allergies = allergies == null ? "" : allergies.trim();
        data.conditions = conditions == null ? "" : conditions.trim();
        save();
    }

    public static synchronized String getAllergies() {
        return data.allergies;
    }

    public static synchronized String getConditions() {
        return data.conditions;
    }

    public static synchronized Pharmacy addPharmacy(String name, String location) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter a pharmacy name.");
        }
        if (location == null || location.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter a city or neighborhood.");
        }
        Pharmacy pharmacy = new Pharmacy(UUID.randomUUID().toString(),
            name.trim(), location.trim());
        data.pharmacies.add(pharmacy);
        save();
        return pharmacy;
    }

    public static synchronized List<Pharmacy> getPharmacies() {
        return Collections.unmodifiableList(new ArrayList<Pharmacy>(data.pharmacies));
    }

    public static synchronized void removePharmacy(String pharmacyId) {
        boolean removed = data.pharmacies.removeIf(pharmacy -> pharmacy.id.equals(pharmacyId));
        if (!removed) {
            throw new IllegalArgumentException("The selected pharmacy no longer exists.");
        }
        save();
    }

    public static synchronized void setPharmacyStock(String pharmacyId, String medicineId,
            String status) {
        if (!"IN_STOCK".equals(status) && !"OUT_OF_STOCK".equals(status)
                && !"UNKNOWN".equals(status)) {
            throw new IllegalArgumentException("Choose a valid stock status.");
        }
        requireMedicine(medicineId);
        for (Pharmacy pharmacy : data.pharmacies) {
            if (pharmacy.id.equals(pharmacyId)) {
                pharmacy.stockByMedicine.put(medicineId, status);
                save();
                return;
            }
        }
        throw new IllegalArgumentException("The selected pharmacy no longer exists.");
    }

    public static synchronized List<Pharmacy> getRankedPharmacies(String medicineId) {
        requireMedicine(medicineId);
        List<Pharmacy> result = new ArrayList<Pharmacy>(data.pharmacies);
        Collections.sort(result, new Comparator<Pharmacy>() {
            @Override
            public int compare(Pharmacy first, Pharmacy second) {
                return stockRank(first.stockByMedicine.get(medicineId))
                    - stockRank(second.stockByMedicine.get(medicineId));
            }
        });
        return Collections.unmodifiableList(result);
    }

    public static synchronized String getPharmacyStock(Pharmacy pharmacy, String medicineId) {
        String status = pharmacy.stockByMedicine.get(medicineId);
        if ("IN_STOCK".equals(status)) {
            return "In stock";
        }
        if ("OUT_OF_STOCK".equals(status)) {
            return "Out of stock";
        }
        return "Not checked";
    }

    public static synchronized String buildReport(int days) {
        if (days != 14 && days != 30 && days != 90) {
            throw new IllegalArgumentException("Choose a 14, 30, or 90 day report.");
        }

        LocalDate today = LocalDate.now();
        LocalDate windowStart = today.minusDays(days - 1);
        LocalDateTime now = LocalDateTime.now();
        StringBuilder report = new StringBuilder();
        report.append("MEDIMINDER DOCTOR VISIT SUMMARY\n")
            .append(windowStart).append(" to ").append(today)
            .append(" (").append(days).append(" days)\n\n");

        int totalScheduled = 0;
        int totalTaken = 0;
        int totalSkipped = 0;
        Map<String, Integer> takenByMedicine = new HashMap<String, Integer>();

        for (Medicine medicine : data.medicines) {
            int scheduled = 0;
            int taken = 0;
            int skipped = 0;
            LocalDate firstDay = medicine.startDate.isAfter(windowStart)
                ? medicine.startDate : windowStart;
            for (LocalDate day = firstDay; !day.isAfter(today); day = day.plusDays(1)) {
                for (LocalTime time : getScheduledTimes(medicine, day)) {
                    LocalDateTime scheduledAt = LocalDateTime.of(day, time);
                    if (scheduledAt.isAfter(now)) {
                        continue;
                    }
                    scheduled++;
                    String status = getDoseStatus(medicine.id, scheduledAt);
                    if ("TAKEN".equals(status)) {
                        taken++;
                    } else if ("SKIPPED".equals(status)) {
                        skipped++;
                    }
                }
            }
            totalScheduled += scheduled;
            totalTaken += taken;
            totalSkipped += skipped;
            takenByMedicine.put(medicine.id, taken);
            int percentage = scheduled == 0 ? 0 : (int) Math.round(taken * 100.0 / scheduled);
            report.append(medicine.name).append(": Taken ").append(taken)
                .append(" of ").append(scheduled).append(" (")
                .append(percentage).append("%), skipped ").append(skipped)
                .append(". Supply: ").append(medicine.quantityRemaining)
                .append(" doses (~").append(getSupplyDays(medicine)).append(" days left).");
            if (medicine.quantityRemaining / (double) medicine.times.size()
                    <= getLowSupplyThreshold(medicine)) {
                report.append(" LOW SUPPLY");
            }
            report.append('\n');
        }

        int overallPercent = totalScheduled == 0 ? 0
            : (int) Math.round(totalTaken * 100.0 / totalScheduled);
        report.append("\nOverall adherence: Taken ").append(totalTaken)
            .append(" of ").append(totalScheduled).append(" (")
            .append(overallPercent).append("%); skipped ").append(totalSkipped).append(".\n");

        report.append("\nRECURRING FEELINGS\n");
        boolean hasPattern = false;
        for (Medicine medicine : data.medicines) {
            int takenDoses = takenByMedicine.get(medicine.id);
            if (takenDoses == 0) {
                continue;
            }
            Map<String, Set<LocalDateTime>> feelingDoses =
                new HashMap<String, Set<LocalDateTime>>();
            for (HealthNote note : data.notes) {
                if (medicine.id.equals(note.medicineId)
                        && !note.createdAt.toLocalDate().isBefore(windowStart)
                        && !note.createdAt.toLocalDate().isAfter(today)
                        && "TAKEN".equals(getDoseStatus(note.medicineId, note.scheduledAt))) {
                    String key = note.feeling.toLowerCase();
                    Set<LocalDateTime> doses = feelingDoses.get(key);
                    if (doses == null) {
                        doses = new HashSet<LocalDateTime>();
                        feelingDoses.put(key, doses);
                    }
                    doses.add(note.scheduledAt);
                }
            }
            for (Map.Entry<String, Set<LocalDateTime>> entry : feelingDoses.entrySet()) {
                int occurrences = entry.getValue().size();
                if (occurrences >= 2 && occurrences / (double) takenDoses >= 0.4) {
                    report.append(medicine.name).append(": ")
                        .append(entry.getKey()).append(" after ")
                        .append(occurrences).append(" of ")
                        .append(takenDoses).append(" taken doses.\n");
                    hasPattern = true;
                }
            }
        }
        if (!hasPattern) {
            report.append("No recurring feeling met the reporting threshold.\n");
        }

        report.append("\nHOW I FELT\n");
        boolean hasNotes = false;
        for (HealthNote note : data.notes) {
            if (!note.createdAt.toLocalDate().isBefore(windowStart)
                    && !note.createdAt.toLocalDate().isAfter(today)) {
                Medicine medicine = findMedicine(note.medicineId);
                report.append(note.createdAt.format(DATE_TIME_FORMAT)).append(" - ")
                    .append(note.medicineId == null ? "General"
                        : medicine == null ? "Medicine removed" : medicine.name)
                    .append(" [").append(note.category == null ? "General" : note.category)
                    .append("]: ").append(note.feeling);
                if (!note.details.isEmpty()) {
                    report.append(" — ").append(note.details);
                }
                report.append('\n');
                hasNotes = true;
            }
        }
        if (!hasNotes) {
            report.append("No notes recorded in this period.\n");
        }
        report.append("\nAllergies: ").append(emptyAsNone(data.allergies))
            .append("\nConditions: ").append(emptyAsNone(data.conditions));
        return report.toString();
    }

    private static String emptyAsNone(String value) {
        return value == null || value.trim().isEmpty() ? "None recorded" : value;
    }

    private static int stockRank(String status) {
        if ("IN_STOCK".equals(status)) {
            return 0;
        }
        if (status == null || "UNKNOWN".equals(status)) {
            return 1;
        }
        return 2;
    }

    private static Medicine requireMedicine(String id) {
        Medicine medicine = findMedicine(id);
        if (medicine == null) {
            throw new IllegalArgumentException("The selected medicine no longer exists.");
        }
        return medicine;
    }

    private static Dose findDose(String medicineId, LocalDateTime scheduledAt) {
        for (Dose dose : data.doses) {
            if (dose.medicineId.equals(medicineId) && dose.scheduledAt.equals(scheduledAt)) {
                return dose;
            }
        }
        return null;
    }

    private static Data load() {
        if (!Files.exists(DATA_FILE) && !Files.exists(LEGACY_DATA_FILE)) {
            return new Data();
        }
        if (Files.exists(DATA_FILE)) {
            try (Reader reader = Files.newBufferedReader(DATA_FILE, java.nio.charset.StandardCharsets.UTF_8)) {
                Data stored = JSON.fromJson(reader, Data.class);
                return stored == null ? new Data() : stored;
            } catch (IOException | RuntimeException ex) {
                throw new IllegalStateException("Could not read MediMinder JSON data from " + DATA_FILE + ".", ex);
            }
        }
        try (ObjectInputStream input = new ObjectInputStream(Files.newInputStream(LEGACY_DATA_FILE))) {
            Object stored = input.readObject();
            if (!(stored instanceof Data)) {
                throw new IllegalStateException("The MediMinder data file has an invalid format.");
            }
            Data migrated = (Data) stored;
            writeJson(migrated);
            return migrated;
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read MediMinder data from "
                + DATA_FILE + ".", ex);
        } catch (ClassNotFoundException ex) {
            throw new IllegalStateException("The saved MediMinder data is incompatible.", ex);
        }
    }

    private static void save() {
        Path parent = DATA_FILE.getParent();
        Path temporary = null;
        try {
            Files.createDirectories(parent);
            temporary = Files.createTempFile(parent, "mediminder-", ".tmp");
            try (Writer output = Files.newBufferedWriter(temporary, java.nio.charset.StandardCharsets.UTF_8)) {
                JSON.toJson(data, output);
            }
            try {
                Files.move(temporary, DATA_FILE, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                Files.move(temporary, DATA_FILE, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not save MediMinder data to "
                + DATA_FILE + ".", ex);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ex) {
                    System.err.println("Could not remove temporary data file " + temporary
                        + ": " + ex.getMessage());
                }
            }
        }
    }

    private static void writeJson(Data value) throws IOException {
        Files.createDirectories(DATA_FILE.getParent());
        try (Writer writer = Files.newBufferedWriter(DATA_FILE, java.nio.charset.StandardCharsets.UTF_8)) {
            JSON.toJson(value, writer);
        }
    }

    private static final class Data implements Serializable {
        private static final long serialVersionUID = 1L;
        private final List<Medicine> medicines = new ArrayList<Medicine>();
        private final List<Dose> doses = new ArrayList<Dose>();
        private final List<HealthNote> notes = new ArrayList<HealthNote>();
        private final List<Pharmacy> pharmacies = new ArrayList<Pharmacy>();
        private String userName = "";
        private String allergies = "";
        private String conditions = "";
    }

    private static final class LocalTimeAdapter implements
            com.google.gson.JsonSerializer<LocalTime>, com.google.gson.JsonDeserializer<LocalTime> {
        @Override public com.google.gson.JsonElement serialize(LocalTime value,
                java.lang.reflect.Type type, com.google.gson.JsonSerializationContext context) {
            return new com.google.gson.JsonPrimitive(value.toString());
        }
        @Override public LocalTime deserialize(com.google.gson.JsonElement value,
                java.lang.reflect.Type type, com.google.gson.JsonDeserializationContext context) {
            return LocalTime.parse(value.getAsString());
        }
    }

    private static final class DateAdapter implements
            com.google.gson.JsonSerializer<LocalDate>, com.google.gson.JsonDeserializer<LocalDate> {
        @Override public com.google.gson.JsonElement serialize(LocalDate value,
                java.lang.reflect.Type type, com.google.gson.JsonSerializationContext context) {
            return new com.google.gson.JsonPrimitive(value.toString());
        }
        @Override public LocalDate deserialize(com.google.gson.JsonElement value,
                java.lang.reflect.Type type, com.google.gson.JsonDeserializationContext context) {
            return LocalDate.parse(value.getAsString());
        }
    }

    private static final class DateTimeAdapter implements
            com.google.gson.JsonSerializer<LocalDateTime>, com.google.gson.JsonDeserializer<LocalDateTime> {
        @Override public com.google.gson.JsonElement serialize(LocalDateTime value,
                java.lang.reflect.Type type, com.google.gson.JsonSerializationContext context) {
            return new com.google.gson.JsonPrimitive(value.toString());
        }
        @Override public LocalDateTime deserialize(com.google.gson.JsonElement value,
                java.lang.reflect.Type type, com.google.gson.JsonDeserializationContext context) {
            return LocalDateTime.parse(value.getAsString());
        }
    }

    public static final class Medicine implements Serializable {
        private static final long serialVersionUID = 1L;
        public final String id;
        public final String name;
        public final String dosage;
        public final List<LocalTime> times;
        public final LocalDate startDate;
        public int quantityRemaining;
        public boolean hardToFind;
        public int intervalHours;
        public int intervalMinutes;
        public int intervalSeconds;
        public LocalTime firstDoseTime;

        private Medicine(String id, String name, String dosage, List<LocalTime> times,
                int quantityRemaining, LocalDate startDate, boolean hardToFind, int intervalSeconds,
                LocalTime firstDoseTime) {
            this.id = id;
            this.name = name;
            this.dosage = dosage;
            this.times = times;
            this.quantityRemaining = quantityRemaining;
            this.startDate = startDate;
            this.hardToFind = hardToFind;
            this.intervalSeconds = intervalSeconds;
            this.intervalMinutes = intervalSeconds / 60;
            this.intervalHours = intervalSeconds / 3600;
            this.firstDoseTime = firstDoseTime;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public static final class Dose implements Serializable {
        private static final long serialVersionUID = 1L;
        public final String medicineId;
        public final LocalDateTime scheduledAt;
        public String status;

        private Dose(String medicineId, LocalDateTime scheduledAt) {
            this.medicineId = medicineId;
            this.scheduledAt = scheduledAt;
            this.status = "";
        }
    }

    public static final class HealthNote implements Serializable {
        private static final long serialVersionUID = 1L;
        public final String medicineId;
        public final LocalDateTime createdAt;
        public final LocalDateTime scheduledAt;
        public String feeling;
        public String details;
        public String category;

        private HealthNote(String medicineId, LocalDateTime createdAt, LocalDateTime scheduledAt,
                String feeling, String details, String category) {
            this.medicineId = medicineId;
            this.createdAt = createdAt;
            this.scheduledAt = scheduledAt;
            this.feeling = feeling;
            this.details = details;
            this.category = category;
        }
    }

    public static final class Pharmacy implements Serializable {
        private static final long serialVersionUID = 1L;
        public final String id;
        public final String name;
        public final String location;
        private final Map<String, String> stockByMedicine =
            new HashMap<String, String>();

        private Pharmacy(String id, String name, String location) {
            this.id = id;
            this.name = name;
            this.location = location;
        }

        @Override
        public String toString() {
            return name + " (" + location + ")";
        }
    }
}

