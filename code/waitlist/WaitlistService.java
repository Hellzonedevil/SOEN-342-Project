package waitlist;

import app.Service;
import app.ServiceCatalog;
import booking.Appointment;
import booking.AppointmentRepository;
import booking.BookingException;
import booking.HealthcareProfessional;
import booking.Patient;
import booking.PatientRepository;
import booking.ProfessionalRepository;
import booking.Specialty;
import referral.Priority;
import referral.ReferralRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Handles waitlist placement, prioritization, matching, and phone-offer outcomes. */
public class WaitlistService {
    private final WaitlistRepository waitlist;
    private final AppointmentRepository appointments;
    private final PatientRepository patients;
    private final ProfessionalRepository professionals;
    private final ServiceCatalog catalog;
    private final ReferralRepository referrals;
    private final Clock clock;

    public WaitlistService(WaitlistRepository waitlist, AppointmentRepository appointments,
            PatientRepository patients, ProfessionalRepository professionals, ServiceCatalog catalog,
            ReferralRepository referrals) {
        this(waitlist, appointments, patients, professionals, catalog, referrals, Clock.systemDefaultZone());
    }

    public WaitlistService(WaitlistRepository waitlist, AppointmentRepository appointments,
            PatientRepository patients, ProfessionalRepository professionals, ServiceCatalog catalog,
            ReferralRepository referrals, Clock clock) {
        this.waitlist = waitlist;
        this.appointments = appointments;
        this.patients = patients;
        this.professionals = professionals;
        this.catalog = catalog;
        this.referrals = referrals;
        this.clock = clock;
    }

    public WaitlistEntry requestWaitlistPlacement(String patientId, String serviceId, Priority priority,
            String preferredProfessionalId, String preferredSpecialtyId, LocalDate preferredStartDate,
            LocalDate preferredEndDate) {
        Patient patient = patients.findById(patientId);
        if (patient == null) {
            throw new BookingException("PATIENT_NOT_FOUND");
        }
        Service service = catalog.findService(serviceId);
        if (service == null || priority == null) {
            throw new BookingException("INVALID_WAITLIST_DATA");
        }
        validatePreferences(priority, preferredProfessionalId, preferredSpecialtyId, preferredStartDate,
                preferredEndDate);
        if (preferredProfessionalId != null && professionals.findById(preferredProfessionalId) == null) {
            throw new BookingException("INVALID_WAITLIST_DATA");
        }
        Specialty specialty = preferredSpecialtyId == null ? null : catalog.findSpecialty(preferredSpecialtyId);
        if (preferredSpecialtyId != null && specialty == null) {
            throw new BookingException("INVALID_WAITLIST_DATA");
        }
        if (preferredProfessionalId != null && specialty != null
                && !professionals.findById(preferredProfessionalId).holds(specialty)) {
            throw new BookingException("INVALID_WAITLIST_DATA");
        }
        if (waitlist.hasActiveEntry(patientId, serviceId)) {
            throw new BookingException("WAITLIST_ENTRY_ALREADY_EXISTS");
        }
        WaitlistPreferences preferences = new WaitlistPreferences(preferredProfessionalId, preferredSpecialtyId,
                preferredStartDate, preferredEndDate);
        return waitlist.create(patient, service, priority, preferences, LocalDateTime.now(clock));
    }

    public WaitlistEntry changeWaitlistPriority(String entryId, Priority newPriority) {
        WaitlistEntry entry = requireActiveEntry(entryId);
        if (newPriority == null) {
            throw new BookingException("INVALID_WAITLIST_DATA");
        }
        entry.changePriority(newPriority);
        waitlist.update(entry);
        return entry;
    }

    public List<WaitlistCandidate> viewWaitlist(String serviceId, String professionalId, WaitlistStatus status) {
        if ((serviceId != null && catalog.findService(serviceId) == null)
                || (professionalId != null && professionals.findById(professionalId) == null)) {
            throw new BookingException("INVALID_WAITLIST_DATA");
        }
        List<WaitlistEntry> entries = waitlist.findByFilter(serviceId, professionalId, status);
        entries.sort(priorityOrder());
        List<WaitlistCandidate> candidates = new ArrayList<>();
        for (WaitlistEntry entry : entries) {
            candidates.add(new WaitlistCandidate(entry));
        }
        return candidates;
    }

    public List<WaitlistCandidate> viewEligibleWaitlistedPatients(String cancelledAppointmentId) {
        Appointment appointment = appointments.findById(cancelledAppointmentId);
        if (appointment == null) {
            throw new BookingException("APPOINTMENT_NOT_FOUND");
        }
        if (!"CANCELLED".equals(appointment.getStatus())) {
            throw new BookingException("APPOINTMENT_NOT_CANCELLED");
        }
        HealthcareProfessional professional = professionals.findById(appointment.getProfessionalId());
        if (professional == null) {
            throw new BookingException("INVALID_WAITLIST_DATA");
        }
        List<WaitlistEntry> eligible = new ArrayList<>();
        for (WaitlistEntry entry : waitlist.findActiveByService(appointment.getServiceId())) {
            if (entry.matches(appointment, professional)
                    && (!entry.getService().isRequiresReferral()
                            || referrals.hasEligibleReferral(entry.getPatient().getPatientId(), entry.getService(),
                                    professional))) {
                eligible.add(entry);
            }
        }
        eligible.sort(priorityOrder());
        List<WaitlistCandidate> candidates = new ArrayList<>();
        for (WaitlistEntry entry : eligible) {
            candidates.add(new WaitlistCandidate(entry));
        }
        return candidates;
    }

    public PhoneOffer recordPhoneOffer(String entryId, String cancelledAppointmentId, OfferOutcome outcome) {
        WaitlistEntry entry = requireActiveEntry(entryId);
        Appointment appointment = appointments.findById(cancelledAppointmentId);
        if (appointment == null) {
            throw new BookingException("APPOINTMENT_NOT_FOUND");
        }
        if (!"CANCELLED".equals(appointment.getStatus())) {
            throw new BookingException("APPOINTMENT_NOT_CANCELLED");
        }
        HealthcareProfessional professional = professionals.findById(appointment.getProfessionalId());
        if (!entry.matches(appointment, professional)) {
            throw new BookingException("WAITLIST_ENTRY_NOT_ELIGIBLE");
        }
        if (entry.getService().isRequiresReferral()
                && !referrals.hasEligibleReferral(entry.getPatient().getPatientId(), entry.getService(),
                        professional)) {
            throw new BookingException("WAITLIST_ENTRY_NOT_ELIGIBLE");
        }
        if (outcome == null || waitlist.hasDeclinedOffer(entryId, cancelledAppointmentId)
                || hasOffer(entry, cancelledAppointmentId)) {
            throw new BookingException("INVALID_PHONE_OFFER");
        }
        return waitlist.recordOffer(entry, appointment, outcome, LocalDateTime.now(clock));
    }

    public void removeWaitlistEntry(String entryId) {
        WaitlistEntry entry = requireActiveEntry(entryId);
        boolean hasDeclined = false;
        for (PhoneOffer offer : entry.getOffers()) {
            if (offer.getOutcome() == OfferOutcome.DECLINED) {
                hasDeclined = true;
                break;
            }
        }
        if (!hasDeclined) {
            throw new BookingException("WAITLIST_ENTRY_NOT_DECLINED");
        }
        entry.remove();
        waitlist.update(entry);
    }

    public void validatePreferences(Priority priority, String professionalId, String specialtyId, LocalDate start,
            LocalDate end) {
        if (priority == null || (professionalId == null && specialtyId == null && start == null && end == null)
                || start != null && end != null && end.isBefore(start)) {
            throw new BookingException("INVALID_WAITLIST_DATA");
        }
    }

    private WaitlistEntry requireActiveEntry(String entryId) {
        WaitlistEntry entry = waitlist.findById(entryId);
        if (entry == null) {
            throw new BookingException("WAITLIST_ENTRY_NOT_FOUND");
        }
        if (entry.getStatus() != WaitlistStatus.ACTIVE) {
            throw new BookingException("WAITLIST_ENTRY_NOT_ACTIVE");
        }
        return entry;
    }

    private static Comparator<WaitlistEntry> priorityOrder() {
        return Comparator.comparingInt((WaitlistEntry entry) -> entry.getPriority().ordinal()).reversed()
                .thenComparing(WaitlistEntry::getRequestedAt);
    }

    private static boolean hasOffer(WaitlistEntry entry, String appointmentId) {
        for (PhoneOffer offer : entry.getOffers()) {
            if (offer.getAppointment().getAppointmentId().equals(appointmentId)) {
                return true;
            }
        }
        return false;
    }
}
