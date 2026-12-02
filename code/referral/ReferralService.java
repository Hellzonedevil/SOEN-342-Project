package referral;

import app.ServiceCatalog;
import booking.BookingException;
import booking.HealthcareProfessional;
import booking.Patient;
import booking.PatientRepository;
import booking.ProfessionalRepository;
import booking.Specialty;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Issues and manages internal and external consultation referrals. */
public class ReferralService {
    private final PatientRepository patients;
    private final ProfessionalRepository professionals;
    private final ServiceCatalog catalog;
    private final ReferralRepository referrals;
    private final Clock clock;

    public ReferralService(PatientRepository patients, ProfessionalRepository professionals, ServiceCatalog catalog,
            ReferralRepository referrals) {
        this(patients, professionals, catalog, referrals, Clock.systemDefaultZone());
    }

    public ReferralService(PatientRepository patients, ProfessionalRepository professionals, ServiceCatalog catalog,
            ReferralRepository referrals, Clock clock) {
        this.patients = patients;
        this.professionals = professionals;
        this.catalog = catalog;
        this.referrals = referrals;
        this.clock = clock;
    }

    public Referral issueReferral(String patientId, ReferrerRef referrer, String requestedSpecialtyId,
            String requestedProfessionalId, String clinicalReason, Priority priority) {
        Patient patient = patients.findById(patientId);
        if (patient == null) {
            throw new BookingException("PATIENT_NOT_FOUND");
        }
        validateReferralData(clinicalReason, priority, requestedSpecialtyId, requestedProfessionalId);
        ReferringProfessional resolvedReferrer = resolveReferrer(referrer);
        Specialty specialty = isBlank(requestedSpecialtyId) ? null : catalog.findSpecialty(requestedSpecialtyId);
        if (!isBlank(requestedSpecialtyId) && specialty == null) {
            throw new BookingException("INVALID_REFERRAL_DATA");
        }
        HealthcareProfessional requestedProfessional = isBlank(requestedProfessionalId) ? null
                : professionals.findById(requestedProfessionalId);
        if (!isBlank(requestedProfessionalId) && requestedProfessional == null) {
            throw new BookingException("INVALID_REFERRAL_DATA");
        }
        if (specialty != null && requestedProfessional != null && !requestedProfessional.holds(specialty)) {
            throw new BookingException("INVALID_REFERRAL_DATA");
        }
        return referrals.create(patient, resolvedReferrer, specialty, requestedProfessional, clinicalReason.trim(),
                priority, LocalDateTime.now(clock));
    }

    public Referral updateReferralStatus(String referralId, ReferralStatus newStatus, String reason) {
        Referral referral = referrals.findById(referralId);
        if (referral == null) {
            throw new BookingException("REFERRAL_NOT_FOUND");
        }
        if (newStatus == null || newStatus == ReferralStatus.ISSUED
                || (newStatus == ReferralStatus.CANCELLED && isBlank(reason))) {
            throw new BookingException("INVALID_REFERRAL_DATA");
        }
        try {
            referral.changeStatus(newStatus, isBlank(reason) ? null : reason.trim());
        } catch (IllegalArgumentException exception) {
            throw new BookingException("REFERRAL_NOT_UPDATABLE");
        }
        referrals.update(referral);
        return referral;
    }

    public List<ReferralSummary> findReferrals(String patientId, ReferralStatus status) {
        if (patients.findById(patientId) == null) {
            throw new BookingException("PATIENT_NOT_FOUND");
        }
        List<ReferralSummary> summaries = new ArrayList<>();
        for (Referral referral : referrals.findByPatient(patientId, status)) {
            summaries.add(new ReferralSummary(referral));
        }
        return summaries;
    }

    public void validateReferralData(String clinicalReason, Priority priority, String requestedSpecialtyId,
            String requestedProfessionalId) {
        if (isBlank(clinicalReason) || priority == null
                || (isBlank(requestedSpecialtyId) && isBlank(requestedProfessionalId))) {
            throw new BookingException("INVALID_REFERRAL_DATA");
        }
    }

    private ReferringProfessional resolveReferrer(ReferrerRef referrer) {
        if (referrer == null) {
            throw new BookingException("INVALID_REFERRAL_DATA");
        }
        if (referrer.isInternal()) {
            HealthcareProfessional professional = professionals.findById(referrer.getProfessionalId());
            if (professional == null) {
                throw new BookingException("INVALID_REFERRAL_DATA");
            }
            return new InternalReferringProfessional(professional);
        }
        if (isBlank(referrer.getName()) || isBlank(referrer.getLicenceNumber())) {
            throw new BookingException("INVALID_REFERRAL_DATA");
        }
        return new ExternalPhysician(referrer.getName().trim(), referrer.getLicenceNumber().trim(),
                isBlank(referrer.getOrganization()) ? null : referrer.getOrganization().trim());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
