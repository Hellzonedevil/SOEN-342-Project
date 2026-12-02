package waitlist;

import java.time.LocalDate;

/** Requested professional, specialty, and inclusive date range for an entry. */
public class WaitlistPreferences {
    private final String preferredProfessionalId;
    private final String preferredSpecialtyId;
    private final LocalDate preferredStartDate;
    private final LocalDate preferredEndDate;

    public WaitlistPreferences(String preferredProfessionalId, String preferredSpecialtyId,
            LocalDate preferredStartDate, LocalDate preferredEndDate) {
        this.preferredProfessionalId = preferredProfessionalId;
        this.preferredSpecialtyId = preferredSpecialtyId;
        this.preferredStartDate = preferredStartDate;
        this.preferredEndDate = preferredEndDate;
    }

    public String getPreferredProfessionalId() { return preferredProfessionalId; }
    public String getPreferredSpecialtyId() { return preferredSpecialtyId; }
    public LocalDate getPreferredStartDate() { return preferredStartDate; }
    public LocalDate getPreferredEndDate() { return preferredEndDate; }
}
