package waitlist;

import booking.Appointment;
import booking.BookingService;

/** Coordinates appointment cancellation with identification of matching waitlist candidates. */
public class CancellationService {
    private final BookingService booking;
    private final WaitlistService waitlist;

    public CancellationService(BookingService booking, WaitlistService waitlist) {
        this.booking = booking;
        this.waitlist = waitlist;
    }

    public CancellationResult cancelAppointment(String appointmentId, String reason) {
        Appointment cancelled = booking.cancelAppointment(appointmentId);
        String normalizedReason = reason == null || reason.isBlank() ? null : reason.trim();
        return new CancellationResult(cancelled, waitlist.viewEligibleWaitlistedPatients(appointmentId),
                normalizedReason);
    }
}
