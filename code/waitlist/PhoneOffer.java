package waitlist;

import booking.Appointment;

import java.time.LocalDateTime;

public class PhoneOffer {
    private final String phoneOfferId;
    private final String waitlistEntryId;
    private final Appointment appointment;
    private final LocalDateTime offeredAt;
    private final OfferOutcome outcome;

    public PhoneOffer(String phoneOfferId, String waitlistEntryId, Appointment appointment, LocalDateTime offeredAt,
            OfferOutcome outcome) {
        this.phoneOfferId = phoneOfferId;
        this.waitlistEntryId = waitlistEntryId;
        this.appointment = appointment;
        this.offeredAt = offeredAt;
        this.outcome = outcome;
    }

    public String getPhoneOfferId() { return phoneOfferId; }
    public String getWaitlistEntryId() { return waitlistEntryId; }
    public Appointment getAppointment() { return appointment; }
    public LocalDateTime getOfferedAt() { return offeredAt; }
    public OfferOutcome getOutcome() { return outcome; }
}
