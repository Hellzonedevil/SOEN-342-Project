# SOEN 342 – Appointment Tracking System

A command-line clinic appointment system written in Java 17, with data stored in SQLite. Staff can load and manage professionals' availability, book, reschedule and cancel appointments (with room, equipment and nurse allocation), run waiting lists, record consultations, issue referrals, and export appointments to iCalendar (.ics) files.

## Team

| Member | Student ID | Main areas |
|---|---|---|
| Sarvesh Sai Rajesh (team lead) | 40231819 | CSV import/export, CLI and integration, resource allocation, iCalendar export, final class, package and data model diagrams |
| Alex Khoury | 40299086 | C1 booking (search patients, find slots, book), SQLite persistence, cancel and reschedule, OCL 1–2 |
| Nicholas Nguyen | 40317237 | Availability (make and search), C2 consultation, C3 referrals, waiting lists, domain model, use case diagram, OCL 3–4 |

## Demo video

**[Watch or download the demo video (6–7 min)]https://drive.google.com/file/d/1mjBKp81cRxW-Wqjcedup_qBUGzBn4J9M/view?usp=sharing**. The link opens without signing in.

## Repository layout

| Folder | Contents |
|---|---|
| `artifacts_final/` | **Final, up-to-date versions of all artifacts** (graded): use cases and use case diagram, domain model, SSDs, operation contracts, interaction diagrams, class diagram, package diagram, system data model, OCL constraints |
| `code/` | Java source, one package per module (see below) |
| `test/` | Test programs (plain `main` methods, no framework needed) |
| `data/` | Sample CSV files for the availability import |
| `archives/` | Earlier iteration deliverables (Iterations 1–3) and older working copies of diagrams, kept for reference only |

## Requirements

- Java 17 or newer (`java -version`)
- The SQLite JDBC driver declared in `pom.xml`. Download it with Maven (`mvn dependency:copy-dependencies`), or without Maven:
  - Windows: `curl.exe -L --create-dirs -o target\dependency\sqlite-jdbc-3.49.1.0.jar https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.49.1.0/sqlite-jdbc-3.49.1.0.jar`
  - macOS / Linux: `curl -L --create-dirs -o target/dependency/sqlite-jdbc-3.49.1.0.jar https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.49.1.0/sqlite-jdbc-3.49.1.0.jar`

## Build and run

Run every command from the repository root. The app creates `clinic.db` in the current folder. Delete that file to start from an empty system.

**Windows PowerShell**
```powershell
mvn dependency:copy-dependencies
javac -encoding UTF-8 -cp "target/dependency/*" -d out (Get-ChildItem -Recurse code,test -Filter *.java).FullName
java -cp "out;target/dependency/*" app.ClinicCLI
```
If accented names (Émilie, Côté) look garbled, run this once in the same window before starting the app:
```powershell
$OutputEncoding = [Console]::InputEncoding = [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding
```

**macOS / Linux / Git Bash**
```sh
mvn dependency:copy-dependencies
javac -encoding UTF-8 -cp "target/dependency/*" -d out $(find code test -name "*.java")
java -cp "out:target/dependency/*" app.ClinicCLI
```

## Tests

After compiling, run each test program (on Windows use `;` instead of `:` in the classpath). Each one prints `... passed!`.
```sh
java -cp "out:target/dependency/*" booking.AvailabilityServiceTest
java -cp "out:target/dependency/*" csv.CsvImportExportTest
java -cp "out:target/dependency/*" app.ClinicCLITest
java -cp "out:target/dependency/*" resource.ResourceAllocationTest
java -cp "out:target/dependency/*" calendar.CalendarExportTest
java -cp "out:target/dependency/*" app.ConsultationServiceTest
java -cp "out:target/dependency/*" app.ReferralServiceTest
java -cp "out:target/dependency/*" app.WaitlistServiceTest
java -cp "out:target/dependency/*" app.PersistenceTest
```

## Features (menu options)

| Option | Feature | Use case |
|---|---|---|
| 1 | Make availability (weekly or monthly repetition) | N3 |
| 2 | Search availability for a professional and service | N16 |
| 3 | Book appointment (patient search, slot recheck, referral check, resource allocation) | C1, N2, R1 |
| 4 | Import availability from CSV (bad rows rejected by line number) | N17 |
| 5 | Export availability to CSV | N18 |
| 6 | List professionals and services | – |
| 7 | Cancel appointment (frees resources, lists eligible waitlisted patients) | N7, W3 |
| 8 | Reschedule appointment (rechecks schedule, bookings and resources) | N6 |
| 9 | Export appointments to an .ics calendar file, by professional, patient or referral type | N19 |
| 10 | List resources, service requirements and allocations | R1 |
| 11 | Register patient arrival | N5 |
| 12 | List arrived appointments | C2 |
| 13 | Record consultation | C2 |
| 14 | Issue referral (clinic professional or external physician) | C3 |
| 15 | Update referral status | N14 |
| 16 | Request waitlist placement | W1 |
| 17 | Change waitlist priority | W2 |
| 18 | View waitlist candidates | W7 |
| 19 | View eligible patients after a cancellation | W3 |
| 20 | Record phone offer outcome | W4, W5 |
| 21 | Remove a declined waitlist entry | W6 |
| 22 | List a patient's referrals | N15 |

**Quick try:** import `data/availability_sample.csv` [4], then book patient "Lavoie" with `PRO-2`, `SRV-2` at `2026-11-02 10:00` [3]. The confirmation lists the ECG machine and nurse it allocated. Then export Lavoie's calendar from `2026-11-01` [9, then 2].

## Demo data

Loaded at start-up because patient registration and service management are outside this project's scope. Professionals come from the CSV import or option 1.

| Patients | Services | Resources |
|---|---|---|
| PAT-1 Émilie Lavoie (514-555-0101) | SRV-1 General consultation, 30 min | RES-1 Examination room 1 (room) |
| PAT-2 Olivier Côté (514-555-0102) | SRV-2 Cardiology consultation, 60 min: ECG machine + 1 nurse | RES-2 Procedure room (room) |
| PAT-3 Fatima Benali (438-555-0103) | SRV-3 Orthopedic assessment, 45 min: X-ray unit | RES-3 ECG machine (equipment, 1) |
| | SRV-4 Specialist consultation, 30 min, referral required | RES-4 Portable X-ray unit (equipment, 1) |
| | SRV-5 Minor procedure, 45 min: procedure room + 2 nurses | RES-5 Nurse (staff role, 2 at a time) |

## Design notes

- **Packages:** `app` (CLI and wiring), `booking`, `csv`, `resource`, `calendar`, `consultation`, `referral`, `waitlist`, `persistence`. See the package diagram in `artifacts_final/Package diagram`.
- **Controllers (GRASP):** `BookingService`, `AvailabilityService`, `ConsultationService`, `ReferralService`, `WaitlistService` and `CalendarExportService` receive the system operations from the CLI.
- **Separated Interface:** `BookingService` reaches the resource module only through `ResourcePort`, implemented by `ResourceAllocationService`.
- **Gateway:** `IcsCalendarGateway`, behind the `CalendarGateway` interface, is the only class that knows the iCalendar (RFC 5545) format.
- **Persistence:** SQLite through JDBC. Room, Equipment and HumanResourceRole share one `resource` table (Single Table Inheritance). Saving a consultation and finalizing its appointment happen in one transaction.
- **OCL:** no double booking of a professional or a resource, using half-open intervals (09:00–09:30 and 09:30–10:00 don't overlap). See `artifacts_final/OCL`.
- **Confidentiality:** calendar exports never include insurance numbers, dates of birth, phone numbers or clinical details, and a professional's calendar leaves out patient names.

## Error codes shown by the CLI

`SLOT_UNAVAILABLE`, `RESOURCE_UNAVAILABLE`, `APPOINTMENT_NOT_FOUND`, `PATIENT_NOT_FOUND`, `PROFESSIONAL_NOT_FOUND`, `INVALID_BOOKING_DATA`, `FILE_NOT_FOUND`, `INVALID_CSV_HEADER`, `INVALID_EXPORT_CRITERIA`, `CANNOT_WRITE_FILE`, `INVALID_WAITLIST_DATA`, `WAITLIST_ENTRY_NOT_DECLINED`, `INVALID_REFERRAL_DATA`, `REFERRAL_NOT_FOUND`, `REFERRAL_NOT_UPDATABLE`, and `INVALID_INPUT` for badly formatted dates or times.

## Out of scope

Payments, invoicing, prescription tracking and external electronic data transfer.
