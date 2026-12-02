package referral;

import app.Service;
import app.ServiceCatalog;
import booking.HealthcareProfessional;
import booking.Patient;
import booking.PatientRepository;
import booking.ProfessionalRepository;
import booking.Specialty;
import persistence.PersistenceException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Stores referrals and resolves their patient, referrer, and requested provider references. */
public class ReferralRepository {
    private final Map<String, Referral> referrals = new LinkedHashMap<>();
    private final Connection connection;
    private final PatientRepository patients;
    private final ProfessionalRepository professionals;
    private final ServiceCatalog catalog;
    private int nextId = 1;

    public ReferralRepository(PatientRepository patients, ProfessionalRepository professionals,
            ServiceCatalog catalog) {
        this(null, patients, professionals, catalog);
    }

    public ReferralRepository(Connection connection, PatientRepository patients,
            ProfessionalRepository professionals, ServiceCatalog catalog) {
        if (patients == null || professionals == null || catalog == null) {
            throw new IllegalArgumentException("Referral repositories and catalog are required");
        }
        this.connection = connection;
        this.patients = patients;
        this.professionals = professionals;
        this.catalog = catalog;
        if (connection != null) {
            nextId = readNextId();
        }
    }

    public Referral create(Patient patient, ReferringProfessional referrer, Specialty requestedSpecialty,
            HealthcareProfessional requestedProfessional, String clinicalReason, Priority priority,
            LocalDateTime issuedAt) {
        String id = "REF-" + nextId++;
        Referral referral = new Referral(id, patient, referrer, requestedSpecialty, requestedProfessional,
                clinicalReason, priority, ReferralStatus.ISSUED, null, issuedAt);
        if (connection == null) {
            referrals.put(id, referral);
            return referral;
        }
        String sql = "INSERT INTO referral (referral_id, patient_id, referrer_professional_id, "
                + "external_referrer_name, external_referrer_licence_number, external_referrer_organization, "
                + "requested_specialty_id, requested_professional_id, clinical_reason, priority, status, "
                + "status_reason, issued_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, id);
            statement.setString(2, patient.getPatientId());
            statement.setString(3, referrer.isInternal() ? referrer.getProfessionalId() : null);
            statement.setString(4, referrer.isInternal() ? null : referrer.getName());
            statement.setString(5, referrer.isInternal() ? null : referrer.getLicenceNumber());
            statement.setString(6, referrer.isInternal() ? null : referrer.getOrganization());
            statement.setString(7, requestedSpecialty == null ? null : requestedSpecialty.getSpecialtyId());
            statement.setString(8, requestedProfessional == null ? null : requestedProfessional.getProfessionalId());
            statement.setString(9, clinicalReason);
            statement.setString(10, priority.name());
            statement.setString(11, ReferralStatus.ISSUED.name());
            statement.setString(12, null);
            statement.setString(13, issuedAt.toString());
            statement.executeUpdate();
            return referral;
        } catch (SQLException exception) {
            throw new PersistenceException("Could not save referral " + id, exception);
        }
    }

    public Referral findById(String referralId) {
        if (connection == null) {
            return referrals.get(referralId);
        }
        String sql = "SELECT * FROM referral WHERE referral_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, referralId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? readReferral(row) : null;
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not find referral " + referralId, exception);
        }
    }

    public List<Referral> findByPatient(String patientId, ReferralStatus status) {
        if (connection == null) {
            List<Referral> found = new ArrayList<>();
            for (Referral referral : referrals.values()) {
                if (referral.getPatient().getPatientId().equals(patientId)
                        && (status == null || referral.getStatus() == status)) {
                    found.add(referral);
                }
            }
            return found;
        }
        String sql = "SELECT * FROM referral WHERE patient_id = ? AND (? IS NULL OR status = ?) ORDER BY issued_at";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, patientId);
            statement.setString(2, status == null ? null : status.name());
            statement.setString(3, status == null ? null : status.name());
            try (ResultSet rows = statement.executeQuery()) {
                List<Referral> found = new ArrayList<>();
                while (rows.next()) {
                    found.add(readReferral(rows));
                }
                return found;
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not list referrals for patient " + patientId, exception);
        }
    }

    public boolean hasEligibleReferral(String patientId, Service service, HealthcareProfessional professional) {
        if (service == null || professional == null) {
            return false;
        }
        for (Referral referral : findByPatient(patientId, ReferralStatus.ISSUED)) {
            if (referral.isEligibleFor(patientId, service, professional)) {
                return true;
            }
        }
        return false;
    }

    public void update(Referral referral) {
        if (referral == null || findById(referral.getReferralId()) == null) {
            throw new IllegalArgumentException("Referral must exist before it can be updated");
        }
        if (connection == null) {
            referrals.put(referral.getReferralId(), referral);
            return;
        }
        String sql = "UPDATE referral SET status = ?, status_reason = ? WHERE referral_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, referral.getStatus().name());
            statement.setString(2, referral.getStatusReason());
            statement.setString(3, referral.getReferralId());
            if (statement.executeUpdate() != 1) {
                throw new PersistenceException("Referral is no longer available to update: "
                        + referral.getReferralId());
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not update referral " + referral.getReferralId(), exception);
        }
    }

    public List<Referral> getAll() {
        if (connection == null) {
            return new ArrayList<>(referrals.values());
        }
        try (Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT * FROM referral ORDER BY rowid")) {
            List<Referral> found = new ArrayList<>();
            while (rows.next()) {
                found.add(readReferral(rows));
            }
            return found;
        } catch (SQLException exception) {
            throw new PersistenceException("Could not list referrals", exception);
        }
    }

    private Referral readReferral(ResultSet row) throws SQLException {
        String patientId = row.getString("patient_id");
        Patient patient = patients.findById(patientId);
        if (patient == null) {
            throw new PersistenceException("Referral references missing patient " + patientId);
        }
        String internalReferrerId = row.getString("referrer_professional_id");
        ReferringProfessional referrer;
        if (internalReferrerId != null) {
            HealthcareProfessional internal = professionals.findById(internalReferrerId);
            if (internal == null) {
                throw new PersistenceException("Referral references missing referring professional "
                        + internalReferrerId);
            }
            referrer = new InternalReferringProfessional(internal);
        } else {
            referrer = new ExternalPhysician(row.getString("external_referrer_name"),
                    row.getString("external_referrer_licence_number"),
                    row.getString("external_referrer_organization"));
        }
        String specialtyId = row.getString("requested_specialty_id");
        String requestedProfessionalId = row.getString("requested_professional_id");
        Specialty specialty = specialtyId == null ? null : catalog.findSpecialty(specialtyId);
        HealthcareProfessional requestedProfessional = requestedProfessionalId == null ? null
                : professionals.findById(requestedProfessionalId);
        return new Referral(row.getString("referral_id"), patient, referrer, specialty, requestedProfessional,
                row.getString("clinical_reason"), Priority.valueOf(row.getString("priority")),
                ReferralStatus.valueOf(row.getString("status")), row.getString("status_reason"),
                LocalDateTime.parse(row.getString("issued_at")));
    }

    private int readNextId() {
        try (Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery(
                        "SELECT COALESCE(MAX(CAST(SUBSTR(referral_id, 5) AS INTEGER)), 0) + 1 "
                                + "FROM referral WHERE referral_id LIKE 'REF-%'")) {
            return row.next() ? row.getInt(1) : 1;
        } catch (SQLException exception) {
            throw new PersistenceException("Could not read the next referral identifier", exception);
        }
    }
}
