package consultation;

import booking.Appointment;
import booking.Patient;
import booking.PatientRepository;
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

/** Stores patient clinical records and consultations in memory or SQLite. */
public class ClinicalRecordRepository {
    private final Map<String, ClinicalRecord> records = new LinkedHashMap<>();
    private final Connection connection;
    private final PatientRepository patients;
    private int nextRecordId = 1;
    private int nextConsultationId = 1;

    public ClinicalRecordRepository(PatientRepository patients) {
        this(null, patients);
    }

    public ClinicalRecordRepository(Connection connection, PatientRepository patients) {
        if (patients == null) {
            throw new IllegalArgumentException("Clinical records require a patient repository");
        }
        this.connection = connection;
        this.patients = patients;
        if (connection != null) {
            nextRecordId = readNextId("clinical_record", "record_id", "REC-");
            nextConsultationId = readNextId("consultation", "consultation_id", "CON-");
        }
    }

    public ClinicalRecord findByPatient(String patientId) {
        if (connection == null) {
            return records.get(patientId);
        }
        String sql = "SELECT record_id FROM clinical_record WHERE patient_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, patientId);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    return null;
                }
                Patient patient = patients.findById(patientId);
                if (patient == null) {
                    throw new PersistenceException("Clinical record references missing patient " + patientId);
                }
                ClinicalRecord record = new ClinicalRecord(row.getString("record_id"), patient);
                loadConsultations(record);
                return record;
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not find clinical record for patient " + patientId, exception);
        }
    }

    public Consultation saveConsultation(Consultation consultation) {
        if (consultation == null || consultation.getAppointment() == null) {
            throw new IllegalArgumentException("Consultation and appointment are required");
        }
        Patient patient = consultation.getAppointment().getPatient();
        if (patient == null || patients.findById(patient.getPatientId()) == null) {
            throw new IllegalArgumentException("Consultation patient must exist");
        }
        String id = "CON-" + nextConsultationId++;
        Consultation saved = consultation.withId(id);
        if (connection == null) {
            ClinicalRecord record = records.get(patient.getPatientId());
            if (record == null) {
                record = new ClinicalRecord("REC-" + nextRecordId++, patient);
                records.put(patient.getPatientId(), record);
            }
            record.addConsultation(saved);
            return saved;
        }

        ClinicalRecord record = findByPatient(patient.getPatientId());
        if (record == null) {
            String recordId = "REC-" + nextRecordId++;
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO clinical_record (record_id, patient_id) VALUES (?, ?)")) {
                statement.setString(1, recordId);
                statement.setString(2, patient.getPatientId());
                statement.executeUpdate();
                record = new ClinicalRecord(recordId, patient);
            } catch (SQLException exception) {
                throw new PersistenceException("Could not create clinical record for patient "
                        + patient.getPatientId(), exception);
            }
        }
        String sql = "INSERT INTO consultation (consultation_id, record_id, appointment_id, conducted_on, "
                + "observations, diagnosis, treatment_recommendations, follow_up_required) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, id);
            statement.setString(2, record.getRecordId());
            statement.setString(3, consultation.getAppointment().getAppointmentId());
            statement.setString(4, consultation.getConductedOn().toString());
            statement.setString(5, consultation.getObservations());
            statement.setString(6, consultation.getDiagnosis());
            statement.setString(7, consultation.getTreatmentRecommendations());
            statement.setInt(8, consultation.isFollowUpRequired() ? 1 : 0);
            statement.executeUpdate();
            return saved;
        } catch (SQLException exception) {
            throw new PersistenceException("Could not save consultation for appointment "
                    + consultation.getAppointment().getAppointmentId(), exception);
        }
    }

    public List<Consultation> findByAppointment(String appointmentId) {
        if (connection == null) {
            List<Consultation> found = new ArrayList<>();
            for (ClinicalRecord record : records.values()) {
                for (Consultation consultation : record.getConsultations()) {
                    if (consultation.getAppointment().getAppointmentId().equals(appointmentId)) {
                        found.add(consultation);
                    }
                }
            }
            return found;
        }
        List<Consultation> found = new ArrayList<>();
        String sql = "SELECT c.consultation_id, c.conducted_on, c.observations, c.diagnosis, "
                + "c.treatment_recommendations, c.follow_up_required, a.appointment_id, a.patient_id, "
                + "a.professional_id, a.location_id, a.service_id, a.starts_at, a.ends_at, a.referral_id, "
                + "a.status, a.additional_notes FROM consultation c JOIN appointment a "
                + "ON a.appointment_id = c.appointment_id WHERE c.appointment_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, appointmentId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    found.add(readConsultation(rows));
                }
                return found;
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not find consultation for appointment " + appointmentId, exception);
        }
    }

    private void loadConsultations(ClinicalRecord record) throws SQLException {
        String sql = "SELECT c.consultation_id, c.conducted_on, c.observations, c.diagnosis, "
                + "c.treatment_recommendations, c.follow_up_required, a.appointment_id, a.patient_id, "
                + "a.professional_id, a.location_id, a.service_id, a.starts_at, a.ends_at, a.referral_id, "
                + "a.status, a.additional_notes FROM consultation c JOIN appointment a "
                + "ON a.appointment_id = c.appointment_id WHERE c.record_id = ? ORDER BY c.rowid";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, record.getRecordId());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    record.addConsultation(readConsultation(rows));
                }
            }
        }
    }

    private Consultation readConsultation(ResultSet row) throws SQLException {
        Patient patient = patients.findById(row.getString("patient_id"));
        if (patient == null) {
            throw new PersistenceException("Consultation references missing patient "
                    + row.getString("patient_id"));
        }
        Appointment appointment = new Appointment(row.getString("appointment_id"), patient,
                row.getString("professional_id"), row.getString("location_id"), row.getString("service_id"),
                new booking.TimeInterval(LocalDateTime.parse(row.getString("starts_at")),
                        LocalDateTime.parse(row.getString("ends_at"))),
                row.getString("referral_id"), row.getString("status"), row.getString("additional_notes"));
        return new Consultation(row.getString("consultation_id"), appointment,
                LocalDateTime.parse(row.getString("conducted_on")), row.getString("observations"),
                row.getString("diagnosis"), row.getString("treatment_recommendations"),
                row.getInt("follow_up_required") != 0);
    }

    private int readNextId(String table, String column, String prefix) {
        String sql = "SELECT COALESCE(MAX(CAST(SUBSTR(" + column + ", ? ) AS INTEGER)), 0) + 1 "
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
}
