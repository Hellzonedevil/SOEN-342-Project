# Use case: Export Appointments to Calendar (Iteration III)

**Scope:** Appointment Tracking System
**Level:** user goal
**Primary actor:** Administrative staff
**Stakeholders and interests:**
- *Patients and professionals* want to see their appointments in Google Calendar, Apple Calendar or Outlook without a direct online integration.
- *The clinic* wants confidential data (RAMQ and insurance numbers, diagnoses, other medical information) never to leave the system. A professional's calendar must not show patient names.

**Preconditions:** The administrative staff member is identified and authorized.
**Success guarantee:** An `.ics` file is written. It holds the matching, non-cancelled appointments from the chosen start date (today by default), with no confidential data.

**Main success scenario**
1. The administrative staff member chooses to export appointments to a calendar file.
2. The staff member selects a professional, a patient or a referral type (the requested specialty), optionally gives a start date, and gives the file to write.
3. The system selects the booked, non-cancelled appointments that match the selection and start on or after the start date (today when none is given).
4. The system writes them to the file in iCalendar format, leaving out confidential data. Patient names are also left out of a professional's calendar.
5. The system reports how many appointments were exported.

**Extensions**
- 2a. The professional or patient does not exist: the system reports `PROFESSIONAL_NOT_FOUND` or `PATIENT_NOT_FOUND` and writes no file.
- 2b. The selection value is blank: the system reports `INVALID_EXPORT_CRITERIA`.
- 3a. No appointment matches: the system writes an empty calendar and reports 0 appointments.
- 4a. The file cannot be written (for example, the folder does not exist): the system reports `CANNOT_WRITE_FILE`.

**Technology and data variations:** iCalendar (RFC 5545) text file with the `.ics` extension. Times are written in UTC.
