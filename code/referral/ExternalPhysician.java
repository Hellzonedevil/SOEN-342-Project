package referral;

public class ExternalPhysician implements ReferringProfessional {
    private final String name;
    private final String licenceNumber;
    private final String organization;

    public ExternalPhysician(String name, String licenceNumber, String organization) {
        this.name = name;
        this.licenceNumber = licenceNumber;
        this.organization = organization;
    }

    @Override
    public String getProfessionalId() { return null; }
    @Override
    public String getName() { return name; }
    @Override
    public String getLicenceNumber() { return licenceNumber; }
    @Override
    public String getOrganization() { return organization; }
    @Override
    public boolean isInternal() { return false; }
}
