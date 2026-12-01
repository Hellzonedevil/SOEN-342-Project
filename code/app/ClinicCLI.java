package app;

import booking.Appointment;
import booking.AvailabilityException;
import booking.AvailabilitySlot;
import booking.BookingException;
import booking.HealthcareProfessional;
import booking.Patient;
import booking.PatientSearchCriteria;
import booking.RepetitionRule;
import booking.Specialty;
import booking.TimeInterval;
import consultation.Consultation;
import calendar.CalendarExportException;
import calendar.CalendarExportType;
import csv.CsvException;
import csv.ImportResult;
import persistence.PersistenceException;
import referral.Priority;
import referral.ReferrerRef;
import referral.Referral;
import referral.ReferralSummary;
import referral.ReferralStatus;
import resource.Resource;
import resource.ResourceAllocation;
import resource.ResourceRequirement;
import waitlist.CancellationResult;
import waitlist.OfferOutcome;
import waitlist.WaitlistCandidate;
import waitlist.WaitlistStatus;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;
import java.util.Set;

/** Command-line front end. It reads input, calls the services, and prints their results. */
public class ClinicCLI {
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final AppContext context;
    private final Scanner input;
    private final PrintStream out;

    public ClinicCLI(AppContext context, Scanner input, PrintStream out) {
        this.context = context;
        this.input = input;
        this.out = out;
    }

    public static void main(String[] args) {
        try (AppContext context = new AppContext(Paths.get("clinic.db"))) {
            context.seedDemoData();
            PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
            new ClinicCLI(context, new Scanner(System.in, StandardCharsets.UTF_8), out).run();
        } catch (PersistenceException exception) {
            System.err.println("ERROR: " + exception.getMessage());
        }
    }

    public void run() {
        out.println("=== Appointment Tracking System - Iteration III ===");
        while (true) {
            out.println();
            out.println("1. Make availability");
            out.println("2. Search availability");
            out.println("3. Book appointment");
            out.println("4. Import availability from CSV");
            out.println("5. Export availability to CSV");
            out.println("6. List professionals and services");
            out.println("7. Cancel appointment");
            out.println("8. Reschedule appointment");
            out.println("9. Export appointments to a calendar file (.ics)");
            out.println("10. List resources and allocations");
            out.println("11. Register patient arrival");
            out.println("12. List arrived appointments");
            out.println("13. Record consultation");
            out.println("14. Issue referral");
            out.println("15. Update referral status");
            out.println("16. Request waitlist placement");
            out.println("17. Change waitlist priority");
            out.println("18. View waitlist candidates");
            out.println("19. View eligible patients after cancellation");
            out.println("20. Record phone offer outcome");
            out.println("21. Remove declined waitlist entry");
            out.println("22. List patient referrals");
            out.println("0. Exit");
            String choice = ask("Choice: ");
            if (choice == null || choice.equals("0")) {
                out.println("Goodbye.");
                return;
            }
            try {
                switch (choice) {
                    case "1" -> makeAvailability();
                    case "2" -> searchAvailability();
                    case "3" -> bookAppointment();
                    case "4" -> importCsv();
                    case "5" -> exportCsv();
                    case "6" -> listReferenceData();
                    case "7" -> cancelAppointment();
                    case "8" -> rescheduleAppointment();
                    case "9" -> exportCalendar();
                    case "10" -> listResources();
                    case "11" -> registerArrival();
                    case "12" -> listArrivedAppointments();
                    case "13" -> recordConsultation();
                    case "14" -> issueReferral();
                    case "15" -> updateReferralStatus();
                    case "16" -> requestWaitlistPlacement();
                    case "17" -> changeWaitlistPriority();
                    case "18" -> viewWaitlist();
                    case "19" -> viewEligibleWaitlist();
                    case "20" -> recordPhoneOffer();
                    case "21" -> removeWaitlistEntry();
                    case "22" -> listReferrals();
                    default -> out.println("Please choose a number from the menu.");
                }
            } catch (BookingException e) {
                out.println("ERROR: " + e.getCode());
            } catch (AvailabilityException e) {
                out.println("ERROR: " + e.getCode());
            } catch (CsvException e) {
                out.println("ERROR: " + e.getCode());
            } catch (CalendarExportException e) {
                out.println("ERROR: " + e.getCode());
            } catch (DateTimeParseException e) {
                out.println("ERROR: INVALID_INPUT (dates are yyyy-MM-dd, times are HH:mm)");
            } catch (IllegalArgumentException e) {
                out.println("ERROR: INVALID_INPUT (" + e.getMessage() + ")");
            } catch (EndOfInput e) {
                out.println("Goodbye.");
                return;
            }
        }
    }

    /** Make availability: professional + date range + repeat pattern + start/end time (SSD A1). */
    void makeAvailability() {
        HealthcareProfessional professional = chooseProfessional(true);
        if (professional == null) {
            return;
        }
        LocalDate startDate = LocalDate.parse(require("Start date (yyyy-MM-dd): "));
        LocalDate endDate = LocalDate.parse(require("End date (yyyy-MM-dd): "));
        RepetitionRule rule = askRepetitionRule();
        LocalTime startTime = LocalTime.parse(require("Start time (HH:mm): "));
        LocalTime endTime = LocalTime.parse(require("End time (HH:mm): "));
        List<AvailabilitySlot> created = context.getAvailabilityService()
                .createAvailability(professional.getProfessionalId(), startDate, endDate, rule, startTime, endTime);
        out.println("CREATED: " + created.size() + " availability slot(s) for " + describe(professional));
        for (AvailabilitySlot slot : created) {
            out.println("  " + slot.getSlotId() + "  " + format(slot.getInterval()));
        }
    }

    /** Search availability: professional + service + date range; booked times are not offered (SSD A3). */
    void searchAvailability() {
        HealthcareProfessional professional = chooseProfessional(false);
        if (professional == null) {
            return;
        }
        Service service = chooseService();
        if (service == null) {
            return;
        }
        LocalDate from = LocalDate.parse(require("From date (yyyy-MM-dd): "));
        LocalDate to = LocalDate.parse(require("To date (yyyy-MM-dd): "));
        TimeInterval period = new TimeInterval(from.atStartOfDay(), to.plusDays(1).atStartOfDay());
        List<TimeInterval> slots = context.getBookingService()
                .findAvailableSlots(professional.getProfessionalId(), service.getServiceId(), period);
        if (slots.isEmpty()) {
            out.println("No available times for " + describe(professional) + " in that period.");
            return;
        }
        out.println(slots.size() + " available time(s) for " + service.getName() + " with " + describe(professional) + ":");
        for (TimeInterval slot : slots) {
            out.println("  " + format(slot));
        }
    }

    /** Book appointment: search the patient (C1 searchPatients), then bookAppointment without endsAt. */
    void bookAppointment() {
        Patient patient = choosePatient();
        if (patient == null) {
            return;
        }
        HealthcareProfessional professional = chooseProfessional(false);
        if (professional == null) {
            return;
        }
        Service service = chooseService();
        if (service == null) {
            return;
        }
        LocalDateTime startsAt = LocalDateTime.parse(require("Start (yyyy-MM-dd HH:mm): "), DATE_TIME);
        String referralId = ask("Referral ID (leave blank if none): ");
        Appointment appointment = context.getBookingService().bookAppointment(patient.getPatientId(),
                professional.getProfessionalId(), service.getServiceId(), startsAt,
                referralId == null || referralId.isBlank() ? null : referralId);
        out.println("CONFIRMED: " + appointment.getAppointmentId() + "  " + patient.getFirstName() + " "
                + patient.getLastName() + " with " + describe(professional) + ", " + service.getName() + ", "
                + format(appointment.getInterval()));
        List<ResourceAllocation> allocated = context.getResourceService().getAllocations(appointment.getAppointmentId());
        if (!allocated.isEmpty()) {
            out.println("  resources allocated: " + joined(allocated));
        }
    }

    /** iCalendar export (Iteration III): by professional, patient or referral type, from today or a start date. */
    void exportCalendar() {
        String kind = require("Export by 1) professional, 2) patient or 3) referral type: ");
        CalendarExportType type;
        String value;
        switch (kind) {
            case "1" -> {
                HealthcareProfessional professional = chooseProfessional(false);
                if (professional == null) {
                    return;
                }
                type = CalendarExportType.PROFESSIONAL;
                value = professional.getProfessionalId();
            }
            case "2" -> {
                Patient patient = choosePatient();
                if (patient == null) {
                    return;
                }
                type = CalendarExportType.PATIENT;
                value = patient.getPatientId();
            }
            case "3" -> {
                type = CalendarExportType.REFERRAL_TYPE;
                value = require("Referral type (requested specialty, e.g. Cardiology): ");
            }
            default -> throw new IllegalArgumentException("choose 1, 2 or 3");
        }
        String start = ask("Start date (yyyy-MM-dd, leave blank for today): ");
        LocalDate startDate = start == null || start.isBlank() ? null : LocalDate.parse(start);
        Path path = Paths.get(require("Calendar file to write (.ics): "));
        int count = context.getCalendarExport().exportAppointments(type, value, startDate, path);
        out.println("EXPORTED: " + count + " appointment(s) written to " + path);
    }

    void listResources() {
        out.println("Resources:");
        for (Resource r : context.getResourceService().getResources()) {
            out.println("  " + r.getResourceId() + "  " + r.getName() + " (" + r.getType() + ", capacity "
                    + r.getCapacity() + ")");
        }
        out.println("Service requirements:");
        for (Service s : context.getServices().getAllServices()) {
            List<ResourceRequirement> needs = context.getResourceService().getRequirements(s.getServiceId());
            out.println("  " + s.getServiceId() + "  " + s.getName() + ": " + (needs.isEmpty() ? "none" : joined(needs)));
        }
        out.println("Allocations:");
        for (Appointment a : context.getAppointments().getAll()) {
            List<ResourceAllocation> allocated = context.getResourceService().getAllocations(a.getAppointmentId());
            if (!allocated.isEmpty()) {
                out.println("  " + a.getAppointmentId() + "  " + a.getStatus() + "  " + format(a.getInterval()) + "  "
                        + joined(allocated));
            }
        }
    }

    private static String joined(List<?> items) {
        StringBuilder text = new StringBuilder();
        for (Object item : items) {
            text.append(text.length() == 0 ? "" : ", ").append(item);
        }
        return text.toString();
    }

    void importCsv() {
        Path path = Paths.get(require("CSV file to import: "));
        ImportResult result = context.getImporter().importAvailability(path);
        out.println("IMPORTED: " + result.getImportedCount() + " slot(s) added, "
                + result.getRejectedLines().size() + " row(s) rejected");
        for (String reason : result.getRejectionReasons()) {
            out.println("  rejected " + reason);
        }
    }

    void exportCsv() {
        Path path = Paths.get(require("CSV file to write: "));
        int count = context.getExporter().exportAvailability(path);
        out.println("EXPORTED: " + count + " slot(s) written to " + path);
    }

    void cancelAppointment() {
        Appointment appointment = chooseAppointment();
        if (appointment == null) {
            return;
        }
        String reason = ask("Cancellation reason (optional): ");
        CancellationResult result = context.getCancellationService()
                .cancelAppointment(appointment.getAppointmentId(), reason);
        out.println("CANCELLED: " + result.getAppointment().getAppointmentId());
        if (result.getReason() != null) {
            out.println("  reason: " + result.getReason());
        }
        printCandidates(result.getCandidates());
    }

    void registerArrival() {
        Appointment appointment = chooseAppointment();
        if (appointment == null) {
            return;
        }
        Appointment arrived = context.getBookingService().registerArrival(appointment.getAppointmentId());
        out.println("ARRIVED: " + arrived.getAppointmentId());
    }

    void listArrivedAppointments() {
        HealthcareProfessional professional = chooseProfessional(false);
        if (professional == null) {
            return;
        }
        LocalDate date = LocalDate.parse(require("Date (yyyy-MM-dd): "));
        List<Appointment> arrived = context.getConsultationService()
                .listArrivedAppointments(professional.getProfessionalId(), date);
        if (arrived.isEmpty()) {
            out.println("No arrived appointments for that professional and date.");
            return;
        }
        for (Appointment appointment : arrived) {
            out.println("  " + appointment.getAppointmentId() + "  "
                    + appointment.getPatient().getFirstName() + " " + appointment.getPatient().getLastName()
                    + "  " + format(appointment.getInterval()));
        }
    }

    void recordConsultation() {
        HealthcareProfessional professional = chooseProfessional(false);
        if (professional == null) {
            return;
        }
        String appointmentId = require("Arrived appointment ID: ");
        String observations = require("Observations: ");
        String diagnosis = ask("Diagnosis (optional): ");
        String treatment = ask("Treatment recommendations (optional): ");
        boolean followUp = parseBoolean(require("Follow-up required (Y/N): "));
        String notes = ask("Additional notes (optional): ");
        Consultation consultation = context.getConsultationService().recordConsultation(appointmentId,
                professional.getProfessionalId(), observations, diagnosis, treatment, followUp, notes);
        out.println("COMPLETED: " + appointmentId + "  consultation " + consultation.getConsultationId());
    }

    void issueReferral() {
        String patientId = require("Patient ID: ");
        String kind = require("Referrer 1) clinic professional, 2) external physician: ");
        ReferrerRef referrer;
        if ("1".equals(kind)) {
            HealthcareProfessional professional = chooseProfessional(false);
            if (professional == null) {
                return;
            }
            referrer = ReferrerRef.internal(professional.getProfessionalId());
        } else if ("2".equals(kind)) {
            String name = require("External physician name: ");
            String licence = require("Licence number: ");
            String organization = ask("Organization (optional): ");
            referrer = ReferrerRef.external(name, licence, organization);
        } else {
            throw new IllegalArgumentException("choose 1 or 2");
        }
        String specialtyId = ask("Requested specialty ID (optional): ");
        String professionalId = ask("Requested professional ID (optional): ");
        String reason = require("Clinical reason: ");
        Priority priority = parseEnum(Priority.class, require("Priority (ROUTINE, URGENT, EMERGENT): "));
        Referral referral = context.getReferralService().issueReferral(patientId, referrer, specialtyId,
                professionalId, reason, priority);
        out.println("ISSUED: " + referral.getReferralId());
    }

    void updateReferralStatus() {
        String referralId = require("Referral ID: ");
        ReferralStatus status = parseEnum(ReferralStatus.class,
                require("New status (COMPLETED or CANCELLED): "));
        String reason = ask("Status reason (required when cancelling): ");
        Referral referral = context.getReferralService().updateReferralStatus(referralId, status, reason);
        out.println("UPDATED: " + referral.getReferralId() + "  " + referral.getStatus());
    }

    void listReferrals() {
        String patientId = require("Patient ID: ");
        String statusText = blankToNull(ask("Referral status filter (ISSUED, COMPLETED, CANCELLED; optional): "));
        ReferralStatus status = statusText == null ? null : parseEnum(ReferralStatus.class, statusText);
        List<ReferralSummary> referrals = context.getReferralService().findReferrals(patientId, status);
        if (referrals.isEmpty()) {
            out.println("No matching referrals.");
            return;
        }
        for (ReferralSummary referral : referrals) {
            String destination = referral.getRequestedSpecialty() != null
                    ? referral.getRequestedSpecialty() : referral.getRequestedProfessional();
            out.println("  " + referral.getReferralId() + "  " + referral.getStatus() + "  "
                    + referral.getPriority() + "  " + destination + "  " + referral.getIssuedAt());
        }
    }

    void requestWaitlistPlacement() {
        String patientId = require("Patient ID: ");
        String serviceId = require("Service ID: ");
        Priority priority = parseEnum(Priority.class, require("Priority (ROUTINE, URGENT, EMERGENT): "));
        String professionalId = ask("Preferred professional ID (optional): ");
        String specialtyId = ask("Preferred specialty ID (optional): ");
        String start = ask("Preferred start date (yyyy-MM-dd, optional): ");
        String end = ask("Preferred end date (yyyy-MM-dd, optional): ");
        var entry = context.getWaitlistService().requestWaitlistPlacement(patientId, serviceId, priority,
                blankToNull(professionalId), blankToNull(specialtyId), parseOptionalDate(start), parseOptionalDate(end));
        out.println("WAITLISTED: " + entry.getWaitlistEntryId());
    }

    void changeWaitlistPriority() {
        String entryId = require("Waitlist entry ID: ");
        Priority priority = parseEnum(Priority.class, require("New priority: "));
        context.getWaitlistService().changeWaitlistPriority(entryId, priority);
        out.println("UPDATED: " + entryId + "  " + priority);
    }

    void viewWaitlist() {
        String serviceId = blankToNull(ask("Service ID filter (optional): "));
        String professionalId = blankToNull(ask("Professional ID filter (optional): "));
        String statusText = blankToNull(ask("Status filter (ACTIVE, FULFILLED, REMOVED; optional): "));
        WaitlistStatus status = statusText == null ? null : parseEnum(WaitlistStatus.class, statusText);
        printCandidates(context.getWaitlistService().viewWaitlist(serviceId, professionalId, status));
    }

    void viewEligibleWaitlist() {
        String appointmentId = require("Cancelled appointment ID: ");
        printCandidates(context.getWaitlistService().viewEligibleWaitlistedPatients(appointmentId));
    }

    void recordPhoneOffer() {
        String entryId = require("Waitlist entry ID: ");
        String appointmentId = require("Cancelled appointment ID offered: ");
        OfferOutcome outcome = parseEnum(OfferOutcome.class,
                require("Outcome (ACCEPTED, DECLINED, NO_ANSWER): "));
        context.getWaitlistService().recordPhoneOffer(entryId, appointmentId, outcome);
        out.println("RECORDED: " + outcome);
    }

    void removeWaitlistEntry() {
        String entryId = require("Declined waitlist entry ID: ");
        context.getWaitlistService().removeWaitlistEntry(entryId);
        out.println("REMOVED: " + entryId);
    }

    private void printCandidates(List<WaitlistCandidate> candidates) {
        if (candidates.isEmpty()) {
            out.println("No matching waitlist candidates.");
            return;
        }
        for (WaitlistCandidate candidate : candidates) {
            out.println("  " + candidate.getWaitlistEntryId() + "  " + candidate.getPatientName() + "  "
                    + candidate.getPhoneNumber() + "  " + candidate.getPriority());
        }
    }

    private static boolean parseBoolean(String value) {
        if ("Y".equalsIgnoreCase(value) || "YES".equalsIgnoreCase(value)) {
            return true;
        }
        if ("N".equalsIgnoreCase(value) || "NO".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalArgumentException("enter Y or N");
    }

    private static LocalDate parseOptionalDate(String value) {
        return value == null || value.isBlank() ? null : LocalDate.parse(value);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static <T extends Enum<T>> T parseEnum(Class<T> type, String value) {
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("invalid " + type.getSimpleName() + ": " + value);
        }
    }

    void rescheduleAppointment() {
        Appointment appointment = chooseAppointment();
        if (appointment == null) {
            return;
        }
        LocalDateTime newStartsAt = LocalDateTime.parse(require("New start (yyyy-MM-dd HH:mm): "), DATE_TIME);
        Appointment rescheduled = context.getBookingService().rescheduleAppointment(appointment.getAppointmentId(), newStartsAt);
        out.println("RESCHEDULED: " + rescheduled.getAppointmentId() + "  " + format(rescheduled.getInterval()));
    }

    private Appointment chooseAppointment() {
        List<Appointment> appointments = context.getAppointments().getAll();
        if (appointments.isEmpty()) {
            out.println("No appointments have been booked.");
            return null;
        }
        for (Appointment appointment : appointments) {
            out.println("  " + appointment.getAppointmentId() + "  " + appointment.getStatus() + "  " + format(appointment.getInterval()));
        }
        String id = require("Appointment ID: ");
        for (Appointment appointment : appointments) {
            if (appointment.getAppointmentId().equalsIgnoreCase(id)) {
                return appointment;
            }
        }
        throw new BookingException("APPOINTMENT_NOT_FOUND");
    }

    void listReferenceData() {
        out.println("Professionals:");
        if (context.getProfessionals().getAll().isEmpty()) {
            out.println("  (none yet - import a CSV file or make availability)");
        }
        for (HealthcareProfessional p : context.getProfessionals().getAll()) {
            out.println("  " + p.getProfessionalId() + "  " + describe(p));
        }
        out.println("Services:");
        for (Service s : context.getServices().getAllServices()) {
            out.println("  " + s.getServiceId() + "  " + s.getName() + " (" + s.getDurationMinutes() + " min"
                    + (s.isRequiresReferral() ? ", referral required" : "") + ")");
        }
    }

    // ---------------------------------------------------------------- helpers

    private HealthcareProfessional chooseProfessional(boolean allowNew) {
        List<HealthcareProfessional> all = context.getProfessionals().getAll();
        for (HealthcareProfessional p : all) {
            out.println("  " + p.getProfessionalId() + "  " + describe(p));
        }
        String prompt = allowNew ? "Professional ID (or N for a new professional): " : "Professional ID: ";
        if (all.isEmpty() && !allowNew) {
            out.println("No professionals yet - import a CSV file or make availability first.");
            return null;
        }
        String id = require(prompt);
        if (allowNew && id.equalsIgnoreCase("N")) {
            String first = require("First name: ");
            String last = require("Last name: ");
            String title = require("Title (e.g. Dr.): ");
            Specialty specialty = context.getServices().findOrCreateSpecialty(require("Specialty: "));
            return context.getProfessionals().findOrCreate(first, last, title, specialty);
        }
        HealthcareProfessional p = context.getProfessionals().findById(id);
        if (p == null) {
            out.println("ERROR: PROFESSIONAL_NOT_FOUND");
        }
        return p;
    }

    private Service chooseService() {
        for (Service s : context.getServices().getAllServices()) {
            out.println("  " + s.getServiceId() + "  " + s.getName() + " (" + s.getDurationMinutes() + " min)");
        }
        Service s = context.getServices().findService(require("Service ID: "));
        if (s == null) {
            out.println("ERROR: INVALID_BOOKING_DATA (unknown service)");
        }
        return s;
    }

    private Patient choosePatient() {
        String last = ask("Patient last name (part is fine): ");
        String phone = ask("or telephone (leave blank to skip): ");
        List<Patient> found = context.getBookingService()
                .searchPatients(new PatientSearchCriteria(null, null, phone, null, last));
        if (found.isEmpty()) {
            out.println("No matching patient.");
            return null;
        }
        for (Patient p : found) {
            out.println("  " + p.getPatientId() + "  " + p.getFirstName() + " " + p.getLastName() + "  " + p.getPhoneNumber());
        }
        if (found.size() == 1) {
            return found.get(0);
        }
        String id = require("Patient ID: ");
        for (Patient p : found) {
            if (p.getPatientId().equalsIgnoreCase(id)) {
                return p;
            }
        }
        out.println("ERROR: PATIENT_NOT_FOUND");
        return null;
    }

    private RepetitionRule askRepetitionRule() {
        String type = require("Repeat WEEKLY or MONTHLY: ").toUpperCase(Locale.ROOT);
        if (type.startsWith("W")) {
            Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
            for (String d : require("Weekdays (e.g. MON,WED,FRI): ").split(",")) {
                days.add(parseDay(d.trim()));
            }
            return RepetitionRule.weekly(days);
        }
        if (type.startsWith("M")) {
            return RepetitionRule.monthly(Integer.parseInt(require("Day of month (1-31): ")));
        }
        throw new IllegalArgumentException("repeat pattern must be WEEKLY or MONTHLY");
    }

    private static DayOfWeek parseDay(String text) {
        String t = text.toUpperCase(Locale.ROOT);
        for (DayOfWeek d : DayOfWeek.values()) {
            if (t.length() >= 3 && d.name().startsWith(t.substring(0, 3))) {
                return d;
            }
        }
        throw new IllegalArgumentException("unknown weekday " + text);
    }

    private static String describe(HealthcareProfessional p) {
        String specialty = p.getSpecialty() == null ? "" : " (" + p.getSpecialty().getName() + ")";
        return p.getTitle() + " " + p.getFirstName() + " " + p.getLastName() + specialty;
    }

    private static String format(TimeInterval i) {
        return i.getStartsAt().format(DATE_TIME) + "-" + i.getEndsAt().format(TIME);
    }

    /** Returns the next trimmed line, or null when input has ended. */
    private String ask(String prompt) {
        out.print(prompt);
        if (!input.hasNextLine()) {
            return null;
        }
        return input.nextLine().trim();
    }

    /** Like ask, but the answer may not be blank. */
    private String require(String prompt) {
        String answer = ask(prompt);
        if (answer == null) {
            throw new EndOfInput();
        }
        if (answer.isEmpty()) {
            throw new IllegalArgumentException("a value is required");
        }
        return answer;
    }

    private static class EndOfInput extends RuntimeException { }
}
