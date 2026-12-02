# SOEN-342-Project
Team Members: 
1) Sarvesh Sai Rajesh - 40231819 (Team Lead)
2) Alex Khoury - 40299086
3) Nicholas Nguyen - 40317237


## How to compile and run (Java 17 or newer)

Run the commands from the repository root. The CLI stores its data in `clinic.db` in the current directory. Maven downloads the SQLite JDBC driver declared in `pom.xml`.

**macOS / Linux / Git Bash**
```sh
mvn dependency:copy-dependencies
javac -encoding UTF-8 -cp "target/dependency/*" -d out $(find code test -name "*.java")
java -cp "out:target/dependency/*" app.ClinicCLI
```

**Windows PowerShell**
```powershell
mvn dependency:copy-dependencies
javac -encoding UTF-8 -cp "target/dependency/*" -d out (Get-ChildItem -Recurse code,test -Filter *.java).FullName
java -cp "out;target/dependency/*" app.ClinicCLI
```

For an in-memory setup, instantiate `new AppContext()` as the existing examples do.

**Existing test programs** (run after compiling):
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

**Quick demo** (menu numbers in brackets): import `data/availability_sample.csv` [4] -> list professionals and services [6] ->
search availability for `PRO-1`, `SRV-1`, 2026-11-02 [2] -> book patient "Lavoie" at `2026-11-02 09:00` [3] ->
cancel [7] or reschedule [8] an appointment -> export availability to a file [5].
`data/availability_with_errors.csv` shows how bad rows are rejected by line number.

Here's my module (as member 1 from our task division) with the 3 C1 entry points in BookingService:
1. `searchPatients(criteria)` - filters by the identifying criteria that we documented in Iteration 1
2. `findAvailableSlots(professionalId, serviceId, interval)` - delegates to Member 2's availability module and excludes already booked appointments
3. `bookAppointment(patientId, professionalId, serviceId, startsAt, referralId)` - (no `endsAt`: the end time is `startsAt` + the service duration, per the Iteration 1 feedback) validates the references, rechecks the selected interval, checks required referrals, creates a `CONFIRMED` appointment and records a minimal booking audit event.

The same service supports cancellation and rescheduling; rescheduling rechecks the current schedule and overlapping bookings.


The CLI's `AppContext` uses SQLite to persist patients, professionals, specialties, services, availability schedules, and appointments. The no-argument `AppContext` remains in-memory for the existing examples and tests.

The availability module is implemented by `AvailabilityService`, `AvailabilityRule`,
`RepetitionRule`, `AvailabilitySlot`, and `AvailabilityRepository`. Recurring weekly and monthly
rules create professional schedule intervals. The CLI persists these schedules in SQLite. The service uses a `ServiceDurationProvider`
adapter to obtain appointment lengths from the shared service catalog while the integrated booking service
continues to filter candidates that conflict with existing appointments.

When it comes to member 3 (CSV import/export, CLI and integration):
- `csv` package: `AvailabilityCsvImporter.importAvailability(path)` and `AvailabilityCsvExporter.exportAvailability(path)`.
  The columns are the ones from the sample in the Iteration 2 instructions:
  `First Name,Last Name,Title,Specialty,Date,Start,End` (dates `yyyy-MM-dd`, times `HH:mm`).
  A missing file (`FILE_NOT_FOUND`) or wrong header (`INVALID_CSV_HEADER`) imports nothing; a bad row is skipped and
  reported by line number while the valid rows are imported. Exported files use the same columns, so they import back
  unchanged. Files are read as UTF-8 (accented names such as Amélie or Côté), with a Windows-1252 fallback for Excel files.
- `app` package: `ClinicCLI` (menu), `AppContext` (creates and wires every object), `InMemoryBookingCatalog`
  (implements `BookingCatalog`, which now also provides service durations as a `ServiceDurationProvider`),
  `ServiceCatalog` and `Service`.
- The system starts with no availability (load it with the CSV import or "Make availability"). A few demo patients and
  services are added at start-up because patient registration and service management are not part of this PoC.
- Small integration changes in `booking`: `bookAppointment` no longer takes `endsAt`, `BookingCatalog` lost
  `locationExists` and extends `ServiceDurationProvider`, and `HealthcareProfessional` has an optional `Specialty`
  so the CSV specialty column survives an import/export round trip.

## Iteration III – resource allocation and iCalendar export (Member 3)

**Resource allocation (`resource` package).** The clinic uses a predefined list of resources, seeded by `AppContext.seedDemoData()`:

| Resource | Type | Capacity |
|---|---|---|
| RES-1 Examination room 1 | Room | 1 |
| RES-2 Procedure room | Room | 1 |
| RES-3 ECG machine | Equipment | 1 |
| RES-4 Portable X-ray unit | Equipment | 1 |
| RES-5 Nurse | Human resource role (not a named person) | 2 at the same time |

Some services require resources:
- `SRV-2` Cardiology consultation needs the ECG machine x1 and a Nurse x1.
- `SRV-3` Orthopedic assessment needs the X-ray unit x1.
- `SRV-5` Minor procedure (45 min) needs the Procedure room x1 and a Nurse x2.

How it works:
- `BookingService` asks the `ResourcePort` interface (implemented by `ResourceAllocationService`) whether every required resource is free. It does this after the schedule and the professional's own bookings are checked. A busy resource gives `RESOURCE_UNAVAILABLE` and nothing is created. Otherwise the resources are allocated to the new appointment.
- Rescheduling re-checks the resources and ignores the appointment's own allocations. Cancelling frees them; the allocation rows are kept as history.
- Searching for available times (`findAvailableSlots`) leaves out times when a required resource is full.
- Intervals are half-open, so 09:00-09:30 and 09:30-10:00 do not overlap (OCL constraints 5 and 6 in `artifacts/OCL`).
- Persistence uses three SQLite tables, created in `SqliteDatabase`:
  - `resource`: Single Table Inheritance for Room, Equipment and HumanResourceRole
  - `resource_requirement`
  - `resource_allocation`

**iCalendar export (`calendar` package).** Menu option 9 exports booked appointments to an `.ics` file that Google Calendar, Apple Calendar or Outlook can import.
- Selection: by professional, by patient, or by referral type (the specialty the referral requests).
- Dates: appointments from today, or from a start date you give.
- Cancelled appointments are never exported.
- Confidentiality: no RAMQ or insurance numbers, dates of birth, phone numbers, clinical reasons or diagnoses. A professional's calendar also leaves out patient names.
- Gateway pattern: `CalendarExportService` builds `CalendarEvent` value objects and hands them to the `CalendarGateway` interface. `IcsCalendarGateway` is the only class that knows the iCalendar (RFC 5545) format. It writes UTC times, escapes text and folds lines at 75 octets. No extra library is needed; switching to iCal4j would only replace this class.
- Errors: `INVALID_EXPORT_CRITERIA`, `PROFESSIONAL_NOT_FOUND`, `PATIENT_NOT_FOUND`, `CANNOT_WRITE_FILE`.

## Iteration III – consultations, referrals and waiting lists (Member 2)

- Menu options 11-13 register arrivals, list arrived appointments, and record a consultation. Recording checks the assigned professional and arrival status, saves clinical details, stores optional additional notes, and finalizes the appointment.
- Menu options 14-15 issue referrals from an internal or external physician and update issued referral status; option 22 lists a patient's referrals. A referral must identify a referring professional and request a specialty or professional. `ReferralRepository.findById()` and `Referral.getRequestedSpecialty()` also support referral-type calendar exports.
- Menu options 16-21 place and prioritize waitlist entries, list candidates, identify eligible patients after cancellation, record phone-offer outcomes, and remove an entry after a decline. Candidates are ordered by EMERGENT, URGENT, then ROUTINE priority, with earlier requests first within a priority.
- SQLite stores clinical records and consultations, referrals, waitlist entries, and phone offers alongside appointments. Finalizing an appointment and saving its consultation use one SQLite transaction. Existing appointment databases are migrated for the arrived/completed states and additional-notes field.
- Payment, invoicing, prescription tracking, and external electronic data transfer remain out of scope; use additional notes for other closing details.

**Quick demo** (menu numbers in brackets):
1. Import `data/availability_sample.csv` [4].
2. Book "Lavoie" with `PRO-2` (Dr. Marc Bouchard), `SRV-2`, `2026-11-02 10:00` [3]. The confirmation lists the allocated ECG machine and Nurse.
3. List resources and allocations [10].
4. Export `PRO-2`'s calendar from `2026-11-01` to `marc.ics` [9, then 1]. Then export Lavoie's own calendar [9, then 2] and compare: only the patient's calendar shows her name.

