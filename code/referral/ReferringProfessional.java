package referral;

/** Identifies either a clinic professional or an external physician who issued a referral. */
public interface ReferringProfessional {
    String getProfessionalId();
    String getName();
    String getLicenceNumber();
    String getOrganization();
    boolean isInternal();
}
