package booking;

// A booked appointment, including its current schedule and booking status.
public class Appointment {
    private final String appointmentId;
    private final Patient patient;
    private final String professionalId;
    private final String locationId;
    private final String serviceId;
    private TimeInterval interval;
    private final String referralId; // this may potentially be null when not required
    private String status;
    private String additionalNotes;

    // Basically, new bookings start confirmed; SQLite uses the other constructor to restore a saved status.
    public Appointment(String appointmentId, Patient patient, String professionalId, String locationId, String serviceId, TimeInterval interval, String referralId) {
        this(appointmentId, patient, professionalId, locationId, serviceId, interval, referralId, "CONFIRMED", null);
    }

    Appointment(String appointmentId, Patient patient, String professionalId, String locationId, String serviceId, TimeInterval interval, String referralId, String status) {
        this(appointmentId, patient, professionalId, locationId, serviceId, interval, referralId, status, null);
    }

    public Appointment(String appointmentId, Patient patient, String professionalId, String locationId, String serviceId,
            TimeInterval interval, String referralId, String status, String additionalNotes) {
        this.appointmentId = appointmentId;
        this.patient = patient;
        this.professionalId = professionalId;
        this.locationId = locationId;
        this.serviceId = serviceId;
        this.interval = interval;
        this.referralId = referralId;
        this.status = status;
        this.additionalNotes = additionalNotes;
    }

    public String getAppointmentId() { return appointmentId; }
    public Patient getPatient() { return patient; }
    public String getProfessionalId() { return professionalId; }
    public String getLocationId() { return locationId; }
    public String getServiceId() { return serviceId; }
    public TimeInterval getInterval() { return interval; }
    public String getReferralId() { return referralId; }
    public String getStatus() { return status; }
    public String getAdditionalNotes() { return additionalNotes; }

    public void checkConsultable(String consultingProfessionalId) {
        if (!professionalId.equals(consultingProfessionalId)) {
            throw new BookingException("PROFESSIONAL_MISMATCH");
        }
        if ("CONFIRMED".equals(status)) {
            throw new BookingException("PATIENT_NOT_ARRIVED");
        }
        if (!"ARRIVED".equals(status)) {
            throw new BookingException("APPOINTMENT_NOT_CONSULTABLE");
        }
    }

    public void markArrived() {
        if (!"CONFIRMED".equals(status)) {
            throw new BookingException("APPOINTMENT_NOT_ARRIVING");
        }
        status = "ARRIVED";
    }

    public void finalizeAppointment(String notes) {
        if (!"ARRIVED".equals(status)) {
            throw new BookingException("APPOINTMENT_NOT_FINALIZABLE");
        }
        status = "COMPLETED";
        additionalNotes = notes;
    }

    void cancel() {
        status = "CANCELLED";
    }

    void reschedule(TimeInterval newInterval) {
        interval = newInterval;
    }
}
