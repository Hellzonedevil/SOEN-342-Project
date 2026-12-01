package app;

import booking.Appointment;
import booking.Specialty;
import persistence.SqliteDatabase;
import referral.Priority;
import referral.ReferrerRef;
import referral.Referral;
import waitlist.OfferOutcome;
import waitlist.WaitlistEntry;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static app.TestSupport.*;

/** SQLite restart persistence and prior-iteration appointment migration tests. */
public class PersistenceTest {
    public static void main(String[] args) throws Exception {
        if (!sqliteDriverAvailable()) {
            System.out.println("PersistenceTest skipped: sqlite-jdbc is not on the classpath.");
            return;
        }
        featureRecordsSurviveRestarts();
        legacyAppointmentMigrationPreservesAllocations();
        System.out.println("PersistenceTest passed!");
    }

    static void featureRecordsSurviveRestarts() throws Exception {
        Path database = Files.createTempDirectory("member-two").resolve("clinic.db");
        String professionalId;
        String referralId;
        String externalReferralId;
        String consultationAppointmentId;
        String cancelledAppointmentId;
        String entryId;
        try (AppContext context = new AppContext(database)) {
            context.seedDemoData();
            Specialty cardiology = context.getServices().findOrCreateSpecialty("Cardiology");
            String referrer = professional(context, "Taylor", "Brooks", null);
            professionalId = professional(context, "Alex", "Kim", cardiology);
            Referral referral = context.getReferralService().issueReferral("PAT-1", ReferrerRef.internal(referrer),
                    cardiology.getSpecialtyId(), professionalId, "Follow-up", Priority.ROUTINE);
            referralId = referral.getReferralId();
            Referral externalReferral = context.getReferralService().issueReferral("PAT-2",
                    ReferrerRef.external("Dr. External", "LIC-991", "North Clinic"), cardiology.getSpecialtyId(),
                    null, "Specialist assessment", Priority.URGENT);
            externalReferralId = externalReferral.getReferralId();
            Appointment appointment = context.getBookingService().bookAppointment("PAT-1", professionalId, "SRV-4",
                    DAY.atTime(9, 0), referralId);
            consultationAppointmentId = appointment.getAppointmentId();
            context.getBookingService().registerArrival(consultationAppointmentId);
            context.getConsultationService().recordConsultation(consultationAppointmentId, professionalId, "Stable",
                    null, null, false, "Return if symptoms change");

            Appointment cancelled = context.getBookingService().bookAppointment("PAT-2", professionalId, "SRV-1",
                    DAY.atTime(10, 0), null);
            cancelledAppointmentId = cancelled.getAppointmentId();
            WaitlistEntry entry = context.getWaitlistService().requestWaitlistPlacement("PAT-3", "SRV-1",
                    Priority.URGENT, professionalId, null, DAY, DAY);
            entryId = entry.getWaitlistEntryId();
            context.getCancellationService().cancelAppointment(cancelledAppointmentId, "Schedule change");
            context.getWaitlistService().recordPhoneOffer(entryId, cancelledAppointmentId, OfferOutcome.DECLINED);
        }

        try (AppContext context = new AppContext(database)) {
            context.seedDemoData();
            check(context.getReferrals().findById(referralId).getRequestedSpecialty() != null,
                    "referral and requested specialty survive restart");
            check(!context.getReferrals().findById(externalReferralId).getReferrer().isInternal(),
                    "external referring physician survives restart");
            check("COMPLETED".equals(context.getAppointments().findById(consultationAppointmentId).getStatus())
                    && "Return if symptoms change".equals(
                            context.getAppointments().findById(consultationAppointmentId).getAdditionalNotes()),
                    "consultation finalization and additional notes survive restart");
            check("CANCELLED".equals(context.getAppointments().findById(cancelledAppointmentId).getStatus()),
                    "appointment status survives restart");
            check(context.getWaitlist().findById(entryId).getOffers().get(0).getOutcome() == OfferOutcome.DECLINED,
                    "phone offer outcome survives restart");
            check(context.getClinicalRecords().findByPatient("PAT-1").getConsultations().size() == 1,
                    "clinical record survives restart");
            check(context.getProfessionals().findById(professionalId) != null,
                    "professional references restore");
        }
    }

    static void legacyAppointmentMigrationPreservesAllocations() throws Exception {
        Path database = Files.createTempDirectory("appointment-migration").resolve("clinic.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + database);
                Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("CREATE TABLE patient (patient_id TEXT PRIMARY KEY, first_name TEXT, last_name TEXT, "
                    + "phone_number TEXT, insurance_number TEXT, date_of_birth TEXT)");
            statement.execute("CREATE TABLE professional (professional_id TEXT PRIMARY KEY, first_name TEXT, "
                    + "last_name TEXT, title TEXT, specialty_id TEXT)");
            statement.execute("CREATE TABLE service (service_id TEXT PRIMARY KEY, name TEXT, "
                    + "duration_minutes INTEGER NOT NULL, requires_referral INTEGER NOT NULL)");
            statement.execute("CREATE TABLE appointment (appointment_id TEXT PRIMARY KEY, "
                    + "patient_id TEXT NOT NULL REFERENCES patient(patient_id), "
                    + "professional_id TEXT NOT NULL REFERENCES professional(professional_id), location_id TEXT, "
                    + "service_id TEXT NOT NULL REFERENCES service(service_id), starts_at TEXT NOT NULL, "
                    + "ends_at TEXT NOT NULL, referral_id TEXT, status TEXT NOT NULL "
                    + "CHECK (status IN ('CONFIRMED', 'CANCELLED')), CHECK (starts_at < ends_at))");
            statement.execute("CREATE TABLE resource (resource_id TEXT PRIMARY KEY, resource_type TEXT NOT NULL, "
                    + "name TEXT NOT NULL, capacity INTEGER NOT NULL, room_number TEXT, equipment_type TEXT, "
                    + "role_name TEXT)");
            statement.execute("CREATE TABLE resource_allocation (allocation_id TEXT PRIMARY KEY, "
                    + "appointment_id TEXT NOT NULL REFERENCES appointment(appointment_id), "
                    + "resource_id TEXT NOT NULL REFERENCES resource(resource_id), quantity INTEGER NOT NULL, "
                    + "UNIQUE (appointment_id, resource_id))");
            statement.execute("INSERT INTO patient VALUES ('PAT-OLD', 'Old', 'Patient', NULL, NULL, NULL)");
            statement.execute("INSERT INTO professional VALUES ('PRO-OLD', 'Old', 'Doctor', 'Dr.', NULL)");
            statement.execute("INSERT INTO service VALUES ('SRV-OLD', 'Old service', 30, 0)");
            statement.execute("INSERT INTO appointment VALUES ('APT-OLD', 'PAT-OLD', 'PRO-OLD', NULL, "
                    + "'SRV-OLD', '2026-12-07T09:00', '2026-12-07T09:30', NULL, 'CONFIRMED')");
            statement.execute("INSERT INTO resource VALUES ('RES-OLD', 'ROOM', 'Old room', 1, '1', NULL, NULL)");
            statement.execute("INSERT INTO resource_allocation VALUES ('ALC-OLD', 'APT-OLD', 'RES-OLD', 1)");
        }

        try (SqliteDatabase migrated = new SqliteDatabase(database)) {
            Connection connection = migrated.getConnection();
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("UPDATE appointment SET status = 'ARRIVED' WHERE appointment_id = 'APT-OLD'");
                try (ResultSet allocation = statement.executeQuery(
                        "SELECT COUNT(*) FROM resource_allocation WHERE appointment_id = 'APT-OLD'")) {
                    check(allocation.next() && allocation.getInt(1) == 1,
                            "legacy resource allocations remain attached after migration");
                }
                try (ResultSet notes = statement.executeQuery(
                        "SELECT additional_notes FROM appointment WHERE appointment_id = 'APT-OLD'")) {
                    check(notes.next() && notes.getString(1) == null, "legacy appointments receive empty notes");
                }
                try (ResultSet foreignKeys = statement.executeQuery("PRAGMA foreign_key_check")) {
                    check(!foreignKeys.next(), "migration preserves all foreign-key relationships");
                }
            }
        }
    }

    private static boolean sqliteDriverAvailable() {
        try {
            Class.forName("org.sqlite.JDBC");
            return true;
        } catch (ClassNotFoundException exception) {
            return false;
        }
    }
}
