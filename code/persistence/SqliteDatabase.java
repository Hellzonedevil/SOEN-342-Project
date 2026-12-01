package persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Opens the shared SQLite connection and creates the small schema used by the repositories.
 * The application uses one connection so the model stays easy to follow for this prototype.
 */
public class SqliteDatabase implements AutoCloseable {
    private final Connection connection;

    public SqliteDatabase(Path file) {
        if (file == null) {
            throw new IllegalArgumentException("Database file is required");
        }

        Connection opened = null;
        try {
            Path absoluteFile = file.toAbsolutePath();
            Path parent = absoluteFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            opened = DriverManager.getConnection("jdbc:sqlite:" + absoluteFile);
            try (Statement statement = opened.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
            }
            connection = opened;
            createSchema();
        } catch (SQLException | IOException exception) {
            if (opened != null) {
                try {
                    opened.close();
                } catch (SQLException closeException) {
                    exception.addSuppressed(closeException);
                }
            }
            throw new PersistenceException(
                    "Could not open or initialize the SQLite database: " + exception.getMessage(), exception);
        }
    }

    public Connection getConnection() {
        return connection;
    }

    private void createSchema() throws SQLException {
        String[] statements = {
            "CREATE TABLE IF NOT EXISTS patient ("
                    + "patient_id TEXT PRIMARY KEY, first_name TEXT, last_name TEXT, "
                    + "phone_number TEXT, insurance_number TEXT, date_of_birth TEXT)",
            "CREATE TABLE IF NOT EXISTS specialty ("
                    + "specialty_id TEXT PRIMARY KEY, name TEXT NOT NULL COLLATE NOCASE UNIQUE)",
            "CREATE TABLE IF NOT EXISTS professional ("
                    + "professional_id TEXT PRIMARY KEY, first_name TEXT, last_name TEXT, "
                    + "title TEXT, specialty_id TEXT REFERENCES specialty(specialty_id))",
            "CREATE TABLE IF NOT EXISTS service ("
                    + "service_id TEXT PRIMARY KEY, name TEXT, duration_minutes INTEGER NOT NULL "
                    + "CHECK (duration_minutes > 0), requires_referral INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS availability_slot ("
                    + "slot_id TEXT PRIMARY KEY, professional_id TEXT NOT NULL "
                    + "REFERENCES professional(professional_id), starts_at TEXT NOT NULL, ends_at TEXT NOT NULL, "
                    + "CHECK (starts_at < ends_at))",
            "CREATE INDEX IF NOT EXISTS availability_professional_time "
                    + "ON availability_slot(professional_id, starts_at, ends_at)",
            "CREATE TABLE IF NOT EXISTS appointment ("
                    + "appointment_id TEXT PRIMARY KEY, patient_id TEXT NOT NULL REFERENCES patient(patient_id), "
                    + "professional_id TEXT NOT NULL REFERENCES professional(professional_id), "
                    + "location_id TEXT, service_id TEXT NOT NULL REFERENCES service(service_id), "
                    + "starts_at TEXT NOT NULL, ends_at TEXT NOT NULL, referral_id TEXT REFERENCES referral(referral_id), "
                    + "status TEXT NOT NULL CHECK (status IN ('CONFIRMED', 'ARRIVED', 'COMPLETED', 'CANCELLED')), "
                    + "additional_notes TEXT, "
                    + "CHECK (starts_at < ends_at))",
            "CREATE INDEX IF NOT EXISTS appointment_professional_time "
                    + "ON appointment(professional_id, status, starts_at, ends_at)",
            // Iteration III resources: Single Table Inheritance for Room, Equipment and HumanResourceRole
            "CREATE TABLE IF NOT EXISTS resource ("
                    + "resource_id TEXT PRIMARY KEY, resource_type TEXT NOT NULL "
                    + "CHECK (resource_type IN ('ROOM', 'EQUIPMENT', 'HUMAN_ROLE')), name TEXT NOT NULL, "
                    + "capacity INTEGER NOT NULL CHECK (capacity > 0), "
                    + "room_number TEXT, equipment_type TEXT, role_name TEXT)",
            "CREATE TABLE IF NOT EXISTS resource_requirement ("
                    + "service_id TEXT NOT NULL REFERENCES service(service_id), "
                    + "resource_id TEXT NOT NULL REFERENCES resource(resource_id), "
                    + "quantity INTEGER NOT NULL CHECK (quantity > 0), PRIMARY KEY (service_id, resource_id))",
            "CREATE TABLE IF NOT EXISTS resource_allocation ("
                    + "allocation_id TEXT PRIMARY KEY, "
                    + "appointment_id TEXT NOT NULL REFERENCES appointment(appointment_id), "
                    + "resource_id TEXT NOT NULL REFERENCES resource(resource_id), "
                    + "quantity INTEGER NOT NULL CHECK (quantity > 0), UNIQUE (appointment_id, resource_id))",
            "CREATE INDEX IF NOT EXISTS resource_allocation_resource ON resource_allocation(resource_id)",
            "CREATE TABLE IF NOT EXISTS clinical_record ("
                    + "record_id TEXT PRIMARY KEY, patient_id TEXT NOT NULL UNIQUE REFERENCES patient(patient_id))",
            "CREATE TABLE IF NOT EXISTS consultation ("
                    + "consultation_id TEXT PRIMARY KEY, record_id TEXT NOT NULL REFERENCES clinical_record(record_id), "
                    + "appointment_id TEXT NOT NULL UNIQUE REFERENCES appointment(appointment_id), "
                    + "conducted_on TEXT NOT NULL, observations TEXT NOT NULL, diagnosis TEXT, "
                    + "treatment_recommendations TEXT, follow_up_required INTEGER NOT NULL "
                    + "CHECK (follow_up_required IN (0, 1)))",
            "CREATE INDEX IF NOT EXISTS consultation_record ON consultation(record_id)",
            "CREATE TABLE IF NOT EXISTS referral ("
                    + "referral_id TEXT PRIMARY KEY, patient_id TEXT NOT NULL REFERENCES patient(patient_id), "
                    + "referrer_professional_id TEXT REFERENCES professional(professional_id), "
                    + "external_referrer_name TEXT, external_referrer_licence_number TEXT, "
                    + "external_referrer_organization TEXT, requested_specialty_id TEXT REFERENCES specialty(specialty_id), "
                    + "requested_professional_id TEXT REFERENCES professional(professional_id), "
                    + "clinical_reason TEXT NOT NULL, priority TEXT NOT NULL "
                    + "CHECK (priority IN ('ROUTINE', 'URGENT', 'EMERGENT')), status TEXT NOT NULL "
                    + "CHECK (status IN ('ISSUED', 'COMPLETED', 'CANCELLED')), status_reason TEXT, "
                    + "issued_at TEXT NOT NULL, "
                    + "CHECK (requested_specialty_id IS NOT NULL OR requested_professional_id IS NOT NULL), "
                    + "CHECK ((referrer_professional_id IS NOT NULL AND external_referrer_name IS NULL "
                    + "AND external_referrer_licence_number IS NULL AND external_referrer_organization IS NULL) "
                    + "OR (referrer_professional_id IS NULL AND external_referrer_name IS NOT NULL "
                    + "AND external_referrer_licence_number IS NOT NULL)))",
            "CREATE INDEX IF NOT EXISTS referral_patient_status ON referral(patient_id, status)",
            "CREATE TABLE IF NOT EXISTS waitlist_entry ("
                    + "waitlist_entry_id TEXT PRIMARY KEY, patient_id TEXT NOT NULL REFERENCES patient(patient_id), "
                    + "service_id TEXT NOT NULL REFERENCES service(service_id), priority TEXT NOT NULL "
                    + "CHECK (priority IN ('ROUTINE', 'URGENT', 'EMERGENT')), status TEXT NOT NULL "
                    + "CHECK (status IN ('ACTIVE', 'FULFILLED', 'REMOVED')), requested_at TEXT NOT NULL, "
                    + "preferred_professional_id TEXT REFERENCES professional(professional_id), "
                    + "preferred_specialty_id TEXT REFERENCES specialty(specialty_id), "
                    + "preferred_start_date TEXT, preferred_end_date TEXT, "
                    + "CHECK (preferred_start_date IS NULL OR preferred_end_date IS NULL "
                    + "OR preferred_start_date <= preferred_end_date))",
            "CREATE INDEX IF NOT EXISTS waitlist_service_status ON waitlist_entry(service_id, status)",
            "CREATE UNIQUE INDEX IF NOT EXISTS waitlist_active_patient_service "
                    + "ON waitlist_entry(patient_id, service_id) WHERE status = 'ACTIVE'",
            "CREATE TABLE IF NOT EXISTS phone_offer ("
                    + "phone_offer_id TEXT PRIMARY KEY, waitlist_entry_id TEXT NOT NULL "
                    + "REFERENCES waitlist_entry(waitlist_entry_id), appointment_id TEXT NOT NULL "
                    + "REFERENCES appointment(appointment_id), offered_at TEXT NOT NULL, outcome TEXT NOT NULL "
                    + "CHECK (outcome IN ('ACCEPTED', 'DECLINED', 'NO_ANSWER')), "
                    + "UNIQUE (waitlist_entry_id, appointment_id))"
        };
        try (Statement statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
        }
        migrateAppointmentTable();
    }

    private void migrateAppointmentTable() throws SQLException {
        String tableSql;
        try (Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery(
                        "SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'appointment'")) {
            if (!row.next()) {
                return;
            }
            tableSql = row.getString(1);
        }
        if (tableSql.contains("'ARRIVED'") && tableSql.contains("additional_notes")) {
            return;
        }

        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = OFF");
            try {
                statement.execute("CREATE TABLE appointment_new ("
                        + "appointment_id TEXT PRIMARY KEY, patient_id TEXT NOT NULL REFERENCES patient(patient_id), "
                        + "professional_id TEXT NOT NULL REFERENCES professional(professional_id), "
                        + "location_id TEXT, service_id TEXT NOT NULL REFERENCES service(service_id), "
                        + "starts_at TEXT NOT NULL, ends_at TEXT NOT NULL, "
                        + "referral_id TEXT REFERENCES referral(referral_id), "
                        + "status TEXT NOT NULL CHECK (status IN ('CONFIRMED', 'ARRIVED', 'COMPLETED', 'CANCELLED')), "
                        + "additional_notes TEXT, CHECK (starts_at < ends_at))");
                statement.execute("INSERT INTO appointment_new (appointment_id, patient_id, professional_id, "
                        + "location_id, service_id, starts_at, ends_at, referral_id, status) "
                        + "SELECT appointment_id, patient_id, professional_id, location_id, service_id, starts_at, "
                        + "ends_at, referral_id, status FROM appointment");
                statement.execute("DROP TABLE appointment");
                statement.execute("ALTER TABLE appointment_new RENAME TO appointment");
                statement.execute("CREATE INDEX IF NOT EXISTS appointment_professional_time "
                        + "ON appointment(professional_id, status, starts_at, ends_at)");
            } finally {
                statement.execute("PRAGMA foreign_keys = ON");
            }
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException exception) {
            throw new PersistenceException("Could not close the SQLite database", exception);
        }
    }
}
