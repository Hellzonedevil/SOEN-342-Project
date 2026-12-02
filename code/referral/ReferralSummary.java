package referral;

import java.time.LocalDateTime;

/** Non-clinical summary for referral lists. */
public class ReferralSummary {
    private final String referralId;
    private final String requestedSpecialty;
    private final String requestedProfessional;
    private final Priority priority;
    private final ReferralStatus status;
    private final LocalDateTime issuedAt;
    private final String clinicalReason;

    public ReferralSummary(Referral referral) {
        referralId = referral.getReferralId();
        requestedSpecialty = referral.getRequestedSpecialty() == null
                ? null : referral.getRequestedSpecialty().getName();
        requestedProfessional = referral.getRequestedProfessional() == null
                ? null : referral.getRequestedProfessional().getProfessionalId();
        priority = referral.getPriority();
        status = referral.getStatus();
        issuedAt = referral.getIssuedAt();
        clinicalReason = referral.getClinicalReason();
    }

    public String getReferralId() { return referralId; }
    public String getRequestedSpecialty() { return requestedSpecialty; }
    public String getRequestedProfessional() { return requestedProfessional; }
    public Priority getPriority() { return priority; }
    public ReferralStatus getStatus() { return status; }
    public LocalDateTime getIssuedAt() { return issuedAt; }
    public String getClinicalReason() { return clinicalReason; }
}
