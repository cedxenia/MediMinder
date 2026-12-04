# MediMinder

## Table of Contents

1. [Project Description](#1-project-description)
2. [Problem Being Addressed](#2-problem-being-addressed)
3. [Project Objectives](#3-project-objectives)
4. [Target Users](#4-target-users)
5. [Main Features](#5-main-features)
6. [Technologies Used](#6-technologies-used)
7. [Team Members and Roles](#7-team-members-and-roles)
8. [OOP Concepts Demonstrated](#8-oop-concepts-demonstrated)
9. [Instructions for Running the Program](#9-instructions-for-running-the-program)
10. [Sample Screenshots](#10-sample-screenshots)
11. [Known Limitations](#11-known-limitations)
12. [Future Improvements](#12-future-improvements)
13. [Project Contributors](#13-project-contributors)

---

## 1. Project Description

MediMinder is a medication companion app that helps users manage one or more medicines, each with its own schedule. It warns users before their supply runs out, lets them keep a quick personal log of how they feel after taking medication, and produces a summary report they can bring to a doctor visit. The app is designed for people managing chronic conditions who need to keep track of several medicines at once.

---

## 2. Problem Being Addressed

Chronic patients who take multiple medications often:

- Forget doses, especially when schedules differ between medicines.
- Run out of supply unexpectedly, which leads to gaps in treatment.
- Lose track of how their body reacts to a treatment, making it hard to give their doctor useful information.

These issues can result in missed doses and gaps in care. MediMinder addresses them by centralizing medication schedules, supply tracking, and personal health notes in one place.

---

## 3. Project Objectives

### General Objective

To develop MediMinder, a medication companion app that helps chronic patients stay on schedule with their medicines, avoid unexpected supply gaps, and keep organized records to share with their healthcare providers.

### Specific Objectives

- Allow users to add and manage multiple medications, each with its own name, dosage, and schedule.
- Track remaining supply and alert users when doses are running low, including days of supply left and the projected run-out date.
- Provide an optional notes log where users can record how they feel after taking a medication, and flag recurring patterns.
- Support prescription scanning so medicine details can be captured from a photo and then reviewed and edited by the user before saving.
- Generate a doctor visit summary covering adherence, supply status, patterns, skipped doses, notes, allergies, and conditions.
- Help users locate pharmacies that carry their medicines, ranked by previously recorded stock status.

---

## 4. Target Users

- **Chronic patients** managing one or more daily medications (for example, blood pressure and diabetes medicines).
- **Caregivers or family members** who help organize a patient's medication schedule.
- **Patients preparing for doctor visits** who want a clear summary of their adherence and how they have been feeling.

---

## 5. Main Features

### 5.1 Multiple Medication Support
Add several medications, each with its own name, dosage, and dose times.

### 5.2 Low Supply Alert
Enter the number of pills or doses left. The app shows days of supply remaining and the projected run-out date based on daily doses, and warns the user when 3 days or less remain, even if the dose threshold has not been reached (for example, "Only 3 doses left, consider refilling soon").

### 5.3 Simple Health Notes
An optional field for quick feelings or notes after taking medication (for example, "dizzy," "fine," "nauseous"). If the same feeling appears after the same medicine at least twice and in 40% or more of its doses, it is flagged in the journal (for example, "Dizzy" after 3 of 5 doses of one medicine). This is a personal log, not medical tracking.

### 5.4 Prescription Scanning (Meds Tab)
Take a photo of a prescription, medical certificate, or medicine label. The app reads and fills in each medicine's name, dosage, doses per day, and quantity dispensed. The user reviews and edits all fields before saving. If a photo is unreadable, the app says so rather than guessing.

### 5.5 Scan to Pharmacy (Experimental)
After a scan, each medicine in the review step includes a "Where to get it" section listing saved pharmacies, ranked as follows:

1. Pharmacies where the medicine was previously marked In stock.
2. Pharmacies not yet checked for that medicine.
3. Pharmacies where the medicine was previously marked Out of stock.

### 5.6 Doctor Visit Summary
One tap generates a report for the last 14, 30, or 90 days that can be copied. It includes:

- **Adherence:** doses marked Taken versus doses scheduled, per medication, with a percentage (for example, "Taken 52 of 60 (87%)"). Days before a medicine was added are not counted, and only doses whose times have already passed are included.
- **Supply:** doses left and approximately how many days they will last.
- **Patterns:** recurring feelings linked to specific medicines, as described in 5.3.
- **How I Felt:** a dated list of quick feelings and notes, with the medicine each one followed.
- **Skipped Doses:** a record of missed doses.
- **Allergies and Conditions:** included if the user has entered them.

### 5.7 Find Nearby Pharmacies
Opens a map search for pharmacies carrying a given medicine. Adding a city or neighborhood under "My Pharmacies" improves search results.

### 5.8 "Hard to Find" Switch
For medicines that are often out of stock, this option raises the low-supply warning to 14 days in advance.

---

## 6. Technologies Used

| Technology | Purpose |
|---|---|
| Java Swing | Desktop user interface |
| JSON | Local persistence in the user's `.mediminder` folder |
| OpenStreetMap | Opens an external map search using a manually entered city or neighborhood |
| OCR | Not configured; prescription images can be selected, but details must be reviewed and entered manually |

---

## 7. Team Members and Roles

| Team Member | Role |
|---|---|
| Keenan Cedric Marana | Backend |
| Kelvin Alastair Rocafort | Programming Leader |
| Elric Timothy Gulay | Frontend |

---

## 8. OOP Concepts Demonstrated

| Concept | Meaning | Example in MediMinder |
|---|---|---|
| Encapsulation | Data is kept private and changed through controlled methods. | `MediminderStore` keeps its saved data private; `setUserName` validates the name before saving. |
| Inheritance | A class reuses the behaviour of a parent class. | The screen classes, such as `MediminderReminderUI`, extend `JFrame`. `ReadableCellRenderer` extends `DefaultTableCellRenderer`. |
| Polymorphism | One method name behaves differently. | `Medicine` and `Pharmacy` override `toString()`; `addNote` is overloaded with and without a category. |
| Abstraction | Details are hidden behind a simple call. | A screen calls `MediminderStore.buildReport(days)` without knowing how the report is built. |

---

## 9. Instructions for Running the Program

1. Install Java 8 or later and Maven.
2. Double-click `Mediminder.bat`. It builds the project and starts the app. Alternatively, run:

   ```bash
   mvn package
   java -jar target/mediminder-1.0-SNAPSHOT.jar
   ```

3. Enter your name the first time. No password or account is created.
4. Delete notes, dose records, medicines, or pharmacies from their respective screens. The app saves data under the current user's home directory in `.mediminder`.

> [!NOTE]
> The database SQL file is not connected to this desktop application; the current app uses local JSON file storage. Existing serialized data is imported into JSON on first launch after upgrading.

---

## 10. Sample Screenshots

The screenshots are provided in the "Sample Screenshots" Folder.

---

## 11. Known Limitations

> [!IMPORTANT]
> - Prescription images are selected for manual review; no OCR engine is included, so the app does not extract text from images.
> - Pharmacy map searches open OpenStreetMap in the browser and use a manually entered location; the app does not access device GPS or verify live stock.
> - Dose reminders appear while the application is running. Local data is not encrypted and is stored on the current computer.

---

## 12. Future Improvements

- Add text recognition (OCR) so prescription details can be filled in from a photo, with user review before saving.
- Offer device location and a way to confirm current pharmacy stock.
- Deliver dose reminders even when the application is closed.
- Encrypt the locally stored health data.

---

## 13. Project Contributors

- Keenan Cedric Marana
- Kelvin Alastair Rocafort
- Elric Timothy Gulay
