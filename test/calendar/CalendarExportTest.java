package calendar;

import app.AppContext;
import app.ClinicCLI;
import booking.Appointment;
import booking.HealthcareProfessional;
import booking.RepetitionRule;
import booking.TimeInterval;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/** iCalendar export (Iteration III). Run: java -cp out calendar.CalendarExportTest */
public class CalendarExportTest {
    private static final ZoneId MONTREAL = ZoneId.of("America/Montreal");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 7); // a Monday, Eastern Standard Time (UTC-5)

    public static void main(String[] args) throws Exception {
        professionalCalendarHidesPatientNames();
        patientCalendarShowsOnlyNonConfidentialData();
        cancelledAndPastAppointmentsAreExcluded();
        referralTypeSelectsMatchingReferrals();
        invalidRequestsWriteNothing();
        icsTextIsEscapedAndFolded();
        cliExportsACalendar();
        System.out.println("CalendarExportTest passed!");
    }

    static void professionalCalendarHidesPatientNames() throws Exception {
        Fixture f = new Fixture();
        Path file = temp();
        int count = f.export(LocalDateTime.of(2026, 12, 1, 8, 0)).exportAppointments(
                CalendarExportType.PROFESSIONAL, f.marc, null, file);
        String ics = Files.readString(file, StandardCharsets.UTF_8);
        check(count == 2, "both of Marc's upcoming appointments are exported");
        check(ics.startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n") && ics.endsWith("END:VCALENDAR\r\n"), "calendar envelope");
        check(ics.contains("X-WR-CALNAME:Appointments - Dr. Marc Bouchard"), "calendar name");
        check(ics.contains("DTSTART:20261207T140000Z") && ics.contains("DTEND:20261207T150000Z"), "09:00 EST is 14:00 UTC");
        check(ics.contains("SUMMARY:Cardiology consultation") && ics.contains("DESCRIPTION:Appointment APT-1"), "event text");
        check(ics.indexOf("APT-1@soen342-clinic") < ics.indexOf("APT-2@soen342-clinic"), "events are sorted by start");
        for (String secret : List.of("Émilie", "Lavoie", "Olivier", "Côté", "LAVE99010101", "1999")) {
            check(!ics.contains(secret), "a professional's calendar does not contain " + secret);
        }
    }

    static void patientCalendarShowsOnlyNonConfidentialData() throws Exception {
        Fixture f = new Fixture();
        Path file = temp();
        int count = f.export(LocalDateTime.of(2026, 12, 1, 8, 0)).exportAppointments(
                CalendarExportType.PATIENT, "PAT-1", LocalDate.of(2026, 12, 1), file);
        String ics = Files.readString(file, StandardCharsets.UTF_8);
        check(count == 1, "only Émilie's appointment");
        check(ics.contains("SUMMARY:Cardiology consultation with Dr. Marc Bouchard"), "patient sees the professional");
        check(ics.contains("DESCRIPTION:Appointment APT-1 for Émilie Lavoie"), "patient sees her own name");
        for (String secret : List.of("LAVE99010101", "1999", "514-555", "Côté")) {
            check(!ics.contains(secret), "no confidential data: " + secret);
        }
    }

    static void cancelledAndPastAppointmentsAreExcluded() throws Exception {
        Fixture f = new Fixture();
        f.ctx.getBookingService().cancelAppointment("APT-2");
        Path file = temp();
        check(f.export(LocalDateTime.of(2026, 12, 7, 18, 0))
                .exportAppointments(CalendarExportType.PROFESSIONAL, f.marc, null, file) == 1,
                "today's appointments count from the start of today; the cancelled one is excluded");
        check(f.export(LocalDateTime.of(2026, 12, 8, 8, 0))
                .exportAppointments(CalendarExportType.PROFESSIONAL, f.marc, null, file) == 0,
                "without a start date, earlier days are not exported");
        check(f.export(LocalDateTime.of(2026, 12, 20, 8, 0))
                .exportAppointments(CalendarExportType.PROFESSIONAL, f.marc, DAY, file) == 1,
                "a start date overrides today");
        check(Files.readString(file).contains("BEGIN:VEVENT"), "file rewritten with the last export");
    }

    static void referralTypeSelectsMatchingReferrals() throws Exception {
        Fixture f = new Fixture();
        f.ctx.getAppointments().create(f.ctx.getPatients().findById("PAT-3"), f.marc, "SRV-1",
                new TimeInterval(DAY.atTime(15, 0), DAY.atTime(15, 30)), "REF-7");
        Map<String, String> referrals = Map.of("REF-7", "Cardiology");
        CalendarExportService export = new CalendarExportService(f.ctx.getAppointments(), f.ctx.getPatients(),
                f.ctx.getProfessionals(), f.ctx.getCatalog(), referrals::get,
                new IcsCalendarGateway(MONTREAL, clock(LocalDateTime.of(2026, 12, 1, 8, 0))),
                clock(LocalDateTime.of(2026, 12, 1, 8, 0)));
        Path file = temp();
        check(export.exportAppointments(CalendarExportType.REFERRAL_TYPE, "cardiology", null, file) == 1,
                "only the appointment that came from a cardiology referral");
        check(Files.readString(file).contains("Fatima Benali"), "referral calendars keep the patient name");
        check(export.exportAppointments(CalendarExportType.REFERRAL_TYPE, "Dermatology", null, file) == 0, "no match");
    }

    static void invalidRequestsWriteNothing() throws Exception {
        Fixture f = new Fixture();
        CalendarExportService export = f.export(LocalDateTime.of(2026, 12, 1, 8, 0));
        Path missingFolder = Files.createTempDirectory("ics").resolve("no-such-folder").resolve("out.ics");
        expectCode("PROFESSIONAL_NOT_FOUND", () -> export.exportAppointments(CalendarExportType.PROFESSIONAL, "PRO-99", null, missingFolder));
        expectCode("PATIENT_NOT_FOUND", () -> export.exportAppointments(CalendarExportType.PATIENT, "PAT-99", null, missingFolder));
        expectCode("INVALID_EXPORT_CRITERIA", () -> export.exportAppointments(CalendarExportType.REFERRAL_TYPE, " ", null, missingFolder));
        expectCode("INVALID_EXPORT_CRITERIA", () -> export.exportAppointments(null, "PRO-1", null, missingFolder));
        expectCode("CANNOT_WRITE_FILE", () -> export.exportAppointments(CalendarExportType.PROFESSIONAL, f.marc, null, missingFolder));
        check(!Files.exists(missingFolder), "no file is written");
    }

    static void icsTextIsEscapedAndFolded() throws Exception {
        Path file = temp();
        String longText = "Follow-up, cardiology; room 2\\B " + "é".repeat(60);
        new IcsCalendarGateway(MONTREAL, clock(LocalDateTime.of(2026, 12, 1, 8, 0))).writeCalendar("Test",
                List.of(new CalendarEvent("X-1", DAY.atTime(9, 0), DAY.atTime(9, 30), longText, "line one\nline two")), file);
        String ics = Files.readString(file, StandardCharsets.UTF_8);
        check(ics.contains("SUMMARY:Follow-up\\, cardiology\\; room 2\\\\B "), "comma, semicolon and backslash are escaped");
        check(ics.contains("DESCRIPTION:line one\\nline two"), "new lines are escaped");
        check(ics.contains("DTSTAMP:20261201T130000Z"), "DTSTAMP is the export time in UTC");
        for (String physical : ics.split("\r\n")) {
            check(physical.getBytes(StandardCharsets.UTF_8).length <= 75, "line longer than 75 octets: " + physical);
        }
        check(ics.replace("\r\n ", "").contains("é".repeat(60)), "unfolding restores the text without splitting a character");
        check(!ics.replace("\r\n", "").contains("\n"), "only CRLF line endings");
    }

    static void cliExportsACalendar() throws Exception {
        Fixture f = new Fixture();
        Path file = temp();
        String script = String.join("\n", "9", "1", f.marc, "2026-12-01", file.toString(),
                "9", "2", "Lavoie", "", "", file.toString(), "10", "0") + "\n";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        new ClinicCLI(f.ctx, new Scanner(script), new PrintStream(bytes, true, StandardCharsets.UTF_8)).run();
        String output = bytes.toString(StandardCharsets.UTF_8);
        check(output.contains("EXPORTED: 2 appointment(s) written to " + file), "professional export message: " + output);
        check(output.contains("Nurse (HUMAN_ROLE, capacity 2)"), "resource list");
        check(output.contains("SRV-2  Cardiology consultation: ECG machine x1, Nurse x1"), "service requirements");
        check(output.contains("APT-1  CONFIRMED  2026-12-07 09:00-10:00  ECG machine x1, Nurse x1"), "allocations");
    }

    // ------------------------------------------------------------------ helpers

    /** Marc (cardiology) has APT-1 for Émilie Lavoie at 09:00 and APT-2 for Olivier Côté at 10:00 on DAY. */
    static class Fixture {
        final AppContext ctx = new AppContext();
        final String marc;

        Fixture() {
            ctx.seedDemoData();
            HealthcareProfessional p = ctx.getProfessionals().findOrCreate("Marc", "Bouchard", "Dr.");
            marc = p.getProfessionalId();
            ctx.getAvailabilityService().createAvailability(marc, DAY, DAY,
                    RepetitionRule.weekly(EnumSet.of(DayOfWeek.MONDAY)), LocalTime.of(8, 0), LocalTime.of(17, 0));
            Appointment first = ctx.getBookingService().bookAppointment("PAT-1", marc, "SRV-2", DAY.atTime(9, 0), null);
            Appointment second = ctx.getBookingService().bookAppointment("PAT-2", marc, "SRV-2", DAY.atTime(10, 0), null);
            check(first.getAppointmentId().equals("APT-1") && second.getAppointmentId().equals("APT-2"), "fixture ids");
        }

        CalendarExportService export(LocalDateTime now) {
            Clock clock = clock(now);
            return new CalendarExportService(ctx.getAppointments(), ctx.getPatients(), ctx.getProfessionals(),
                    ctx.getCatalog(), referralId -> null, new IcsCalendarGateway(MONTREAL, clock), clock);
        }
    }

    static Clock clock(LocalDateTime localNow) {
        return Clock.fixed(localNow.atZone(MONTREAL).toInstant(), MONTREAL);
    }

    static Path temp() throws Exception {
        return Files.createTempFile("export", ".ics");
    }

    static void expectCode(String code, Runnable action) {
        try {
            action.run();
        } catch (CalendarExportException e) {
            check(code.equals(e.getCode()), "expected " + code + " but got " + e.getCode());
            return;
        }
        throw new AssertionError("expected CalendarExportException " + code);
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
