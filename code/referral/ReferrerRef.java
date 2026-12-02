package referral;

/** Input value used to identify an internal or external referring professional. */
public class ReferrerRef {
    private final String professionalId;
    private final String name;
    private final String licenceNumber;
    private final String organization;

    private ReferrerRef(String professionalId, String name, String licenceNumber, String organization) {
        this.professionalId = professionalId;
        this.name = name;
        this.licenceNumber = licenceNumber;
        this.organization = organization;
    }

    public static ReferrerRef internal(String professionalId) {
        return new ReferrerRef(professionalId, null, null, null);
    }

    public static ReferrerRef external(String name, String licenceNumber, String organization) {
        return new ReferrerRef(null, name, licenceNumber, organization);
    }

    public String getProfessionalId() { return professionalId; }
    public String getName() { return name; }
    public String getLicenceNumber() { return licenceNumber; }
    public String getOrganization() { return organization; }
    public boolean isInternal() { return professionalId != null; }
}
