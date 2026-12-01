package waitlist;

import booking.Patient;
import referral.Priority;

import java.time.LocalDateTime;

/** Contact details shown to staff for an eligible patient. */
public class WaitlistCandidate {
    private final String waitlistEntryId;
    private final String patientName;
    private final String phoneNumber;
    private final Priority priority;
    private final LocalDateTime requestedAt;

    public WaitlistCandidate(WaitlistEntry entry) {
        Patient patient = entry.getPatient();
        waitlistEntryId = entry.getWaitlistEntryId();
        patientName = patient.getFirstName() + " " + patient.getLastName();
        phoneNumber = patient.getPhoneNumber();
        priority = entry.getPriority();
        requestedAt = entry.getRequestedAt();
    }

    public String getWaitlistEntryId() { return waitlistEntryId; }
    public String getPatientName() { return patientName; }
    public String getPhoneNumber() { return phoneNumber; }
    public Priority getPriority() { return priority; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
}
