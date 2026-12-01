package app;

import booking.BookingCatalog;
import booking.ProfessionalRepository;
import booking.HealthcareProfessional;
import referral.ReferralRepository;

/**
 * Adapter that answers BookingService's catalog questions from the in-memory repositories.
 * It is also given to AvailabilityService as its ServiceDurationProvider.
 */
public class InMemoryBookingCatalog implements BookingCatalog {
    private final ProfessionalRepository professionals;
    private final ServiceCatalog services;
    private final ReferralRepository referrals;

    public InMemoryBookingCatalog(ProfessionalRepository professionals, ServiceCatalog services) {
        this(professionals, services, null);
    }

    public InMemoryBookingCatalog(ProfessionalRepository professionals, ServiceCatalog services,
            ReferralRepository referrals) {
        this.professionals = professionals;
        this.services = services;
        this.referrals = referrals;
    }

    @Override
    public boolean professionalExists(String professionalId) {
        return professionalId != null && professionals.existsById(professionalId);
    }

    @Override
    public boolean serviceExists(String serviceId) {
        return services.findService(serviceId) != null;
    }

    @Override
    public boolean requiresReferral(String serviceId) {
        Service s = services.findService(serviceId);
        return s != null && s.isRequiresReferral();
    }

    @Override
    public int getDurationMinutes(String serviceId) {
        Service s = services.findService(serviceId);
        return s == null ? 0 : s.getDurationMinutes();
    }

    @Override
    public String getServiceName(String serviceId) {
        Service s = services.findService(serviceId);
        return s == null ? serviceId : s.getName();
    }

    @Override
    public boolean referralIsEligible(String referralId, String patientId, String professionalId, String serviceId) {
        if (referrals == null || referralId == null) {
            return false;
        }
        app.Service service = services.findService(serviceId);
        HealthcareProfessional professional = professionals.findById(professionalId);
        referral.Referral referral = referrals.findById(referralId);
        return referral != null && service != null && professional != null
                && referral.isEligibleFor(patientId, service, professional);
    }
}
