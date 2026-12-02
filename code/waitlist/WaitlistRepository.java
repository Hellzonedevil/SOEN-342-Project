package waitlist;

import app.Service;
import app.ServiceCatalog;
import booking.Appointment;
import booking.AppointmentRepository;
import booking.Patient;
import booking.PatientRepository;
import booking.ProfessionalRepository;
import persistence.PersistenceException;
import referral.Priority;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Stores waitlist entries and phone-offer outcomes in memory or SQLite. */
public class WaitlistRepository {
    private final Map<String, WaitlistEntry> entries = new LinkedHashMap<>();
    private final Connection connection;
    private final PatientRepository patients;
    private final ProfessionalRepository professionals;
    private final ServiceCatalog catalog;
    private final AppointmentRepository appointments;
    private int nextEntryId = 1;
    private int nextOfferId = 1;

    public WaitlistRepository(PatientRepository patients, ServiceCatalog catalog,
            AppointmentRepository appointments) {
        this(null, patients, null, catalog, appointments);
    }

    public WaitlistRepository(Connection connection, PatientRepository patients, ServiceCatalog catalog,
            AppointmentRepository appointments) {
        this(connection, patients, null, catalog, appointments);
    }

    public WaitlistRepository(Connection connection, PatientRepository patients,
            ProfessionalRepository professionals, ServiceCatalog catalog, AppointmentRepository appointments) {
        this.connection = connection;
        this.patients = patients;
        this.professionals = professionals;
        this.catalog = catalog;
        this.appointments = appointments;
        if (connection != null) {
            nextEntryId = readNextId("waitlist_entry", "waitlist_entry_id", "WLE-");
            nextOfferId = readNextId("phone_offer", "phone_offer_id", "PHO-");
        }
    }

    public WaitlistEntry create(Patient patient, Service service, Priority priority, WaitlistPreferences preferences,
            LocalDateTime requestedAt) {
        if (hasActiveEntry(patient.getPatientId(), service.getServiceId())) {
            throw new IllegalArgumentException("Patient already has an active entry for this service");
        }
        String id = "WLE-" + nextEntryId++;
        WaitlistEntry entry = new WaitlistEntry(id, patient, service, priority, WaitlistStatus.ACTIVE, requestedAt,
                preferences);
        if (connection == null) {
            entries.put(id, entry);
            return entry;
        }
        String sql = "INSERT INTO waitlist_entry (waitlist_entry_id, patient_id, service_id, priority, status, "
                + "requested_at, preferred_professional_id, preferred_specialty_id, preferred_start_date, "
                + "preferred_end_date) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, id);
            statement.setString(2, patient.getPatientId());
            statement.setString(3, service.getServiceId());
            statement.setString(4, priority.name());
            statement.setString(5, WaitlistStatus.ACTIVE.name());
            statement.setString(6, requestedAt.toString());
            statement.setString(7, preferences.getPreferredProfessionalId());
            statement.setString(8, preferences.getPreferredSpecialtyId());
            statement.setString(9, stringOf(preferences.getPreferredStartDate()));
            statement.setString(10, stringOf(preferences.getPreferredEndDate()));
            statement.executeUpdate();
            return entry;
        } catch (SQLException exception) {
            throw new PersistenceException("Could not save waitlist entry " + id, exception);
        }
    }

    public WaitlistEntry findById(String entryId) {
        if (connection == null) {
            return entries.get(entryId);
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT * FROM waitlist_entry WHERE waitlist_entry_id = ?")) {
            statement.setString(1, entryId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? readEntry(row) : null;
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not find waitlist entry " + entryId, exception);
        }
    }

    public List<WaitlistEntry> findByFilter(String serviceId, String professionalId, WaitlistStatus status) {
        if (connection == null) {
            List<WaitlistEntry> found = new ArrayList<>();
            for (WaitlistEntry entry : entries.values()) {
                if (matchesFilter(entry, serviceId, professionalId, status)) {
                    found.add(entry);
                }
            }
            return found;
        }
        String sql = "SELECT * FROM waitlist_entry WHERE (? IS NULL OR service_id = ?) "
                + "AND (? IS NULL OR status = ?) ORDER BY requested_at";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, serviceId);
            statement.setString(2, serviceId);
            statement.setString(3, status == null ? null : status.name());
            statement.setString(4, status == null ? null : status.name());
            try (ResultSet rows = statement.executeQuery()) {
                List<WaitlistEntry> found = new ArrayList<>();
                while (rows.next()) {
                    WaitlistEntry entry = readEntry(rows);
                    if (professionalId == null || matchesProfessional(entry, professionalId)) {
                        found.add(entry);
                    }
                }
                return found;
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not filter waitlist entries", exception);
        }
    }

    public List<WaitlistEntry> findActiveByService(String serviceId) {
        return findByFilter(serviceId, null, WaitlistStatus.ACTIVE);
    }

    public boolean hasActiveEntry(String patientId, String serviceId) {
        if (connection == null) {
            for (WaitlistEntry entry : entries.values()) {
                if (entry.getStatus() == WaitlistStatus.ACTIVE
                        && entry.getPatient().getPatientId().equals(patientId)
                        && entry.getService().getServiceId().equals(serviceId)) {
                    return true;
                }
            }
            return false;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM waitlist_entry WHERE patient_id = ? AND service_id = ? AND status = 'ACTIVE' LIMIT 1")) {
            statement.setString(1, patientId);
            statement.setString(2, serviceId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next();
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not check active waitlist entry", exception);
        }
    }

    public boolean hasDeclinedOffer(String entryId, String appointmentId) {
        if (connection == null) {
            WaitlistEntry entry = entries.get(entryId);
            if (entry == null) {
                return false;
            }
            for (PhoneOffer offer : entry.getOffers()) {
                if (offer.getAppointment().getAppointmentId().equals(appointmentId)
                        && offer.getOutcome() == OfferOutcome.DECLINED) {
                    return true;
                }
            }
            return false;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM phone_offer WHERE waitlist_entry_id = ? AND appointment_id = ? "
                        + "AND outcome = 'DECLINED' LIMIT 1")) {
            statement.setString(1, entryId);
            statement.setString(2, appointmentId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next();
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not find declined phone offer", exception);
        }
    }

    public PhoneOffer recordOffer(WaitlistEntry entry, Appointment appointment, OfferOutcome outcome,
            LocalDateTime offeredAt) {
        String id = "PHO-" + nextOfferId++;
        PhoneOffer offer = new PhoneOffer(id, entry.getWaitlistEntryId(), appointment, offeredAt, outcome);
        if (connection == null) {
            entry.recordOffer(offer);
            update(entry);
            return offer;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO phone_offer (phone_offer_id, waitlist_entry_id, appointment_id, offered_at, outcome) "
                        + "VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, id);
            statement.setString(2, entry.getWaitlistEntryId());
            statement.setString(3, appointment.getAppointmentId());
            statement.setString(4, offeredAt.toString());
            statement.setString(5, outcome.name());
            statement.executeUpdate();
            entry.recordOffer(offer);
            update(entry);
            return offer;
        } catch (SQLException exception) {
            throw new PersistenceException("Could not save phone offer " + id, exception);
        }
    }

    public void update(WaitlistEntry entry) {
        if (connection == null) {
            entries.put(entry.getWaitlistEntryId(), entry);
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE waitlist_entry SET priority = ?, status = ? WHERE waitlist_entry_id = ?")) {
            statement.setString(1, entry.getPriority().name());
            statement.setString(2, entry.getStatus().name());
            statement.setString(3, entry.getWaitlistEntryId());
            if (statement.executeUpdate() != 1) {
                throw new PersistenceException("Waitlist entry is no longer available: "
                        + entry.getWaitlistEntryId());
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not update waitlist entry " + entry.getWaitlistEntryId(),
                    exception);
        }
    }

    private WaitlistEntry readEntry(ResultSet row) throws SQLException {
        String patientId = row.getString("patient_id");
        Patient patient = patients.findById(patientId);
        if (patient == null) {
            throw new PersistenceException("Waitlist entry references missing patient " + patientId);
        }
        Service service = catalog.findService(row.getString("service_id"));
        if (service == null) {
            throw new PersistenceException("Waitlist entry references missing service " + row.getString("service_id"));
        }
        WaitlistPreferences preferences = new WaitlistPreferences(row.getString("preferred_professional_id"),
                row.getString("preferred_specialty_id"), dateOf(row.getString("preferred_start_date")),
                dateOf(row.getString("preferred_end_date")));
        WaitlistEntry entry = new WaitlistEntry(row.getString("waitlist_entry_id"), patient, service,
                Priority.valueOf(row.getString("priority")), WaitlistStatus.valueOf(row.getString("status")),
                LocalDateTime.parse(row.getString("requested_at")), preferences);
        loadOffers(entry);
        return entry;
    }

    private void loadOffers(WaitlistEntry entry) throws SQLException {
        String sql = "SELECT phone_offer_id, appointment_id, offered_at, outcome FROM phone_offer "
                + "WHERE waitlist_entry_id = ? ORDER BY offered_at";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, entry.getWaitlistEntryId());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    Appointment appointment = appointments.findById(rows.getString("appointment_id"));
                    if (appointment == null) {
                        throw new PersistenceException("Phone offer references missing appointment "
                                + rows.getString("appointment_id"));
                    }
                    entry.restoreOffer(new PhoneOffer(rows.getString("phone_offer_id"), entry.getWaitlistEntryId(),
                            appointment, LocalDateTime.parse(rows.getString("offered_at")),
                            OfferOutcome.valueOf(rows.getString("outcome"))));
                }
            }
        }
    }

    private boolean matchesFilter(WaitlistEntry entry, String serviceId, String professionalId,
            WaitlistStatus status) {
        return (serviceId == null || serviceId.equals(entry.getService().getServiceId()))
                && (professionalId == null || matchesProfessional(entry, professionalId))
                && (status == null || status == entry.getStatus());
    }

    private boolean matchesProfessional(WaitlistEntry entry, String professionalId) {
        WaitlistPreferences preferences = entry.getPreferences();
        if (professionalId.equals(preferences.getPreferredProfessionalId())) {
            return true;
        }
        if (preferences.getPreferredProfessionalId() == null && preferences.getPreferredSpecialtyId() == null) {
            return true;
        }
        if (professionals == null) {
            return false;
        }
        booking.HealthcareProfessional professional = professionals.findById(professionalId);
        return professional != null && professional.getSpecialty() != null
                && professional.getSpecialty().getSpecialtyId()
                        .equals(preferences.getPreferredSpecialtyId());
    }

    private int readNextId(String table, String column, String prefix) {
        String sql = "SELECT COALESCE(MAX(CAST(SUBSTR(" + column + ", ?) AS INTEGER)), 0) + 1 "
                + "FROM " + table + " WHERE " + column + " LIKE ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, prefix.length() + 1);
            statement.setString(2, prefix + "%");
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? row.getInt(1) : 1;
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not read the next identifier from " + table, exception);
        }
    }

    private static String stringOf(LocalDate date) {
        return date == null ? null : date.toString();
    }

    private static LocalDate dateOf(String date) {
        return date == null ? null : LocalDate.parse(date);
    }
}
