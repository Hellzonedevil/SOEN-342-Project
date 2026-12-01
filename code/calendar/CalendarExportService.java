package calendar;

import booking.Appointment;
import booking.AppointmentRepository;
import booking.BookingCatalog;
import booking.HealthcareProfessional;
import booking.Patient;
import booking.PatientRepository;
import booking.ProfessionalRepository;

import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * GRASP Controller for the iCalendar export (Iteration III). It selects the booked appointments of a professional,
 * a patient or a referral type, applies the confidentiality rules, and hands CalendarEvents to the CalendarGateway.
 */
public class CalendarExportService {
    private final AppointmentRepository appointments;
    private final PatientRepository patients;
    private final ProfessionalRepository professionals;
    private final BookingCatalog catalog;
    private final ReferralTypeLookup referralTypes;
    private final CalendarGateway gateway;
    private final Clock clock;

    public CalendarExportService(AppointmentRepository appointments, PatientRepository patients,
            ProfessionalRepository professionals, BookingCatalog catalog, ReferralTypeLookup referralTypes,
            CalendarGateway gateway, Clock clock) {
        this.appointments = appointments;
        this.patients = patients;
        this.professionals = professionals;
        this.catalog = catalog;
        this.referralTypes = referralTypes;
        this.gateway = gateway;
        this.clock = clock;
    }

    /**
     * Exports the matching appointments that are not cancelled and start on or after startDate
     * (today when startDate is null). Returns the number of appointments written.
     */
    public int exportAppointments(CalendarExportType type, String value, LocalDate startDate, Path file) {
        if (type == null || value == null || value.isBlank() || file == null) {
            throw new CalendarExportException("INVALID_EXPORT_CRITERIA");
        }
        String target = value.trim();
        String calendarName;
        switch (type) {
            case PROFESSIONAL -> {
                HealthcareProfessional professional = professionals.findById(target);
                if (professional == null) {
                    throw new CalendarExportException("PROFESSIONAL_NOT_FOUND");
                }
                calendarName = "Appointments - " + nameOf(professional);
            }
            case PATIENT -> {
                Patient patient = patients.findById(target);
                if (patient == null) {
                    throw new CalendarExportException("PATIENT_NOT_FOUND");
                }
                calendarName = "Appointments - " + nameOf(patient);
            }
            default -> calendarName = "Appointments - " + target + " referrals";
        }
        LocalDateTime from = (startDate != null ? startDate : LocalDate.now(clock)).atStartOfDay();

        List<CalendarEvent> events = new ArrayList<>();
        for (Appointment appointment : appointments.getAll()) {
            boolean cancelled = "CANCELLED".equals(appointment.getStatus());
            if (!cancelled && !appointment.getInterval().getStartsAt().isBefore(from)
                    && matches(appointment, type, target)) {
                events.add(toEvent(appointment, type));
            }
        }
        events.sort(Comparator.comparing(CalendarEvent::getStartsAt));
        gateway.writeCalendar(calendarName, events, file);
        return events.size();
    }

    private boolean matches(Appointment appointment, CalendarExportType type, String target) {
        return switch (type) {
            case PROFESSIONAL -> target.equalsIgnoreCase(appointment.getProfessionalId());
            case PATIENT -> target.equalsIgnoreCase(appointment.getPatient().getPatientId());
            case REFERRAL_TYPE -> {
                String referralId = appointment.getReferralId();
                String referralType = referralId == null ? null : referralTypes.referralTypeOf(referralId);
                yield referralType != null && referralType.equalsIgnoreCase(target);
            }
        };
    }

    /** Confidentiality: only the service, the professional and (outside a professional's calendar) the patient name. */
    private CalendarEvent toEvent(Appointment appointment, CalendarExportType type) {
        String serviceName = catalog.getServiceName(appointment.getServiceId());
        String summary;
        String description;
        if (type == CalendarExportType.PROFESSIONAL) {
            summary = serviceName;
            description = "Appointment " + appointment.getAppointmentId();
        } else {
            HealthcareProfessional professional = professionals.findById(appointment.getProfessionalId());
            summary = serviceName + " with " + nameOf(professional);
            description = "Appointment " + appointment.getAppointmentId() + " for " + nameOf(appointment.getPatient());
        }
        return new CalendarEvent(appointment.getAppointmentId() + "@soen342-clinic",
                appointment.getInterval().getStartsAt(), appointment.getInterval().getEndsAt(), summary, description);
    }

    private static String nameOf(HealthcareProfessional professional) {
        if (professional == null) {
            return "the professional";
        }
        String title = professional.getTitle() == null || professional.getTitle().isBlank() ? "" : professional.getTitle() + " ";
        return title + professional.getFirstName() + " " + professional.getLastName();
    }

    private static String nameOf(Patient patient) {
        return patient.getFirstName() + " " + patient.getLastName();
    }
}
