package consultation;

import booking.Appointment;

import java.time.LocalDateTime;

/** Clinical details recorded for one completed appointment. */
public class Consultation {
    private final String consultationId;
    private final Appointment appointment;
    private final LocalDateTime conductedOn;
    private final String observations;
    private final String diagnosis;
    private final String treatmentRecommendations;
    private final boolean followUpRequired;

    public Consultation(String consultationId, Appointment appointment, LocalDateTime conductedOn,
            String observations, String diagnosis, String treatmentRecommendations, boolean followUpRequired) {
        this.consultationId = consultationId;
        this.appointment = appointment;
        this.conductedOn = conductedOn;
        this.observations = observations;
        this.diagnosis = diagnosis;
        this.treatmentRecommendations = treatmentRecommendations;
        this.followUpRequired = followUpRequired;
    }

    public String getConsultationId() { return consultationId; }
    public Appointment getAppointment() { return appointment; }
    public LocalDateTime getConductedOn() { return conductedOn; }
    public String getObservations() { return observations; }
    public String getDiagnosis() { return diagnosis; }
    public String getTreatmentRecommendations() { return treatmentRecommendations; }
    public boolean isFollowUpRequired() { return followUpRequired; }

    Consultation withId(String id) {
        return new Consultation(id, appointment, conductedOn, observations, diagnosis, treatmentRecommendations,
                followUpRequired);
    }
}
