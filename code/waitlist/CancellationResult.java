package waitlist;

import booking.Appointment;

import java.util.ArrayList;
import java.util.List;

public class CancellationResult {
    private final Appointment appointment;
    private final List<WaitlistCandidate> candidates;
    private final String reason;

    public CancellationResult(Appointment appointment, List<WaitlistCandidate> candidates) {
        this(appointment, candidates, null);
    }

    public CancellationResult(Appointment appointment, List<WaitlistCandidate> candidates, String reason) {
        this.appointment = appointment;
        this.candidates = new ArrayList<>(candidates);
        this.reason = reason;
    }

    public Appointment getAppointment() { return appointment; }
    public List<WaitlistCandidate> getCandidates() { return new ArrayList<>(candidates); }
    public String getReason() { return reason; }
}
