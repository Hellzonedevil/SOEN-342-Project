package waitlist;

import app.Service;
import booking.Appointment;
import booking.HealthcareProfessional;
import booking.Patient;
import referral.Priority;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** A patient's active request for an appointment, with preference and phone-offer history. */
public class WaitlistEntry {
    private final String waitlistEntryId;
    private final Patient patient;
    private final Service service;
    private Priority priority;
    private WaitlistStatus status;
    private final LocalDateTime requestedAt;
    private final WaitlistPreferences preferences;
    private final List<PhoneOffer> offers = new ArrayList<>();

    public WaitlistEntry(String waitlistEntryId, Patient patient, Service service, Priority priority,
            WaitlistStatus status, LocalDateTime requestedAt, WaitlistPreferences preferences) {
        this.waitlistEntryId = waitlistEntryId;
        this.patient = patient;
        this.service = service;
        this.priority = priority;
        this.status = status;
        this.requestedAt = requestedAt;
        this.preferences = preferences;
    }

    public String getWaitlistEntryId() { return waitlistEntryId; }
    public Patient getPatient() { return patient; }
    public Service getService() { return service; }
    public Priority getPriority() { return priority; }
    public WaitlistStatus getStatus() { return status; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
    public WaitlistPreferences getPreferences() { return preferences; }
    public List<PhoneOffer> getOffers() { return new ArrayList<>(offers); }

    public void changePriority(Priority newPriority) {
        if (status != WaitlistStatus.ACTIVE || newPriority == null) {
            throw new IllegalArgumentException("Only an active entry can have its priority changed");
        }
        priority = newPriority;
    }

    public boolean matches(Appointment appointment, HealthcareProfessional professional) {
        if (status != WaitlistStatus.ACTIVE || appointment == null || professional == null
                || !service.getServiceId().equals(appointment.getServiceId())) {
            return false;
        }
        LocalDate date = appointment.getInterval().getStartsAt().toLocalDate();
        if (preferences.getPreferredStartDate() != null && date.isBefore(preferences.getPreferredStartDate())) {
            return false;
        }
        if (preferences.getPreferredEndDate() != null && date.isAfter(preferences.getPreferredEndDate())) {
            return false;
        }
        if (preferences.getPreferredProfessionalId() != null
                && !preferences.getPreferredProfessionalId().equals(professional.getProfessionalId())) {
            return false;
        }
        return preferences.getPreferredSpecialtyId() == null || professional.getSpecialty() != null
                && preferences.getPreferredSpecialtyId().equals(professional.getSpecialty().getSpecialtyId());
    }

    public PhoneOffer recordOffer(PhoneOffer offer) {
        if (status != WaitlistStatus.ACTIVE) {
            throw new IllegalArgumentException("Only an active entry can receive an offer");
        }
        offers.add(offer);
        if (offer.getOutcome() == OfferOutcome.ACCEPTED) {
            status = WaitlistStatus.FULFILLED;
        }
        return offer;
    }

    void restoreOffer(PhoneOffer offer) {
        offers.add(offer);
    }

    public void markFulfilled() {
        if (status != WaitlistStatus.ACTIVE) {
            throw new IllegalArgumentException("Only an active entry can be fulfilled");
        }
        status = WaitlistStatus.FULFILLED;
    }

    public void remove() {
        if (status != WaitlistStatus.ACTIVE) {
            throw new IllegalArgumentException("Only an active entry can be removed");
        }
        status = WaitlistStatus.REMOVED;
    }
}
