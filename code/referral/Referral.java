package referral;

import booking.HealthcareProfessional;
import booking.Patient;
import booking.Specialty;
import app.Service;

import java.time.LocalDateTime;

/** Consultation request from a referring professional for a patient. */
public class Referral {
    private final String referralId;
    private final Patient patient;
    private final ReferringProfessional referrer;
    private final Specialty requestedSpecialty;
    private final HealthcareProfessional requestedProfessional;
    private final String clinicalReason;
    private final Priority priority;
    private ReferralStatus status;
    private String statusReason;
    private final LocalDateTime issuedAt;

    public Referral(String referralId, Patient patient, ReferringProfessional referrer, Specialty requestedSpecialty,
            HealthcareProfessional requestedProfessional, String clinicalReason, Priority priority,
            ReferralStatus status, String statusReason, LocalDateTime issuedAt) {
        this.referralId = referralId;
        this.patient = patient;
        this.referrer = referrer;
        this.requestedSpecialty = requestedSpecialty;
        this.requestedProfessional = requestedProfessional;
        this.clinicalReason = clinicalReason;
        this.priority = priority;
        this.status = status;
        this.statusReason = statusReason;
        this.issuedAt = issuedAt;
    }

    public String getReferralId() { return referralId; }
    public Patient getPatient() { return patient; }
    public ReferringProfessional getReferrer() { return referrer; }
    public Specialty getRequestedSpecialty() { return requestedSpecialty; }
    public HealthcareProfessional getRequestedProfessional() { return requestedProfessional; }
    public String getClinicalReason() { return clinicalReason; }
    public Priority getPriority() { return priority; }
    public ReferralStatus getStatus() { return status; }
    public String getStatusReason() { return statusReason; }
    public LocalDateTime getIssuedAt() { return issuedAt; }

    public void changeStatus(ReferralStatus newStatus, String reason) {
        if (newStatus == null || newStatus == ReferralStatus.ISSUED || status != ReferralStatus.ISSUED) {
            throw new IllegalArgumentException("Only an issued referral can be completed or cancelled");
        }
        status = newStatus;
        statusReason = reason;
    }

    public boolean isEligibleFor(String patientId, Service service, HealthcareProfessional professional) {
        if (status != ReferralStatus.ISSUED || patient == null || professional == null || service == null
                || !patient.getPatientId().equals(patientId)) {
            return false;
        }
        if (requestedProfessional != null
                && !requestedProfessional.getProfessionalId().equals(professional.getProfessionalId())) {
            return false;
        }
        return requestedSpecialty == null || professional.holds(requestedSpecialty);
    }
}
