package referral;

import booking.HealthcareProfessional;

public class InternalReferringProfessional implements ReferringProfessional {
    private final HealthcareProfessional professional;

    public InternalReferringProfessional(HealthcareProfessional professional) {
        this.professional = professional;
    }

    @Override
    public String getProfessionalId() { return professional.getProfessionalId(); }
    @Override
    public String getName() {
        return (professional.getTitle() == null ? "" : professional.getTitle() + " ")
                + professional.getFirstName() + " " + professional.getLastName();
    }
    @Override
    public String getLicenceNumber() { return null; }
    @Override
    public String getOrganization() { return null; }
    @Override
    public boolean isInternal() { return true; }
}
