package consultation;

import booking.Appointment;
import booking.AppointmentRepository;
import booking.BookingException;
import booking.ProfessionalRepository;
import persistence.PersistenceException;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Records clinical details and finalizes an arrived appointment for its assigned professional. */
public class ConsultationService {
    private final AppointmentRepository appointments;
    private final ProfessionalRepository professionals;
    private final ClinicalRecordRepository clinicalRecords;
    private final Connection connection;
    private final Clock clock;

    public ConsultationService(AppointmentRepository appointments, ProfessionalRepository professionals,
            ClinicalRecordRepository clinicalRecords) {
        this(appointments, professionals, clinicalRecords, null, Clock.systemDefaultZone());
    }

    public ConsultationService(AppointmentRepository appointments, ProfessionalRepository professionals,
            ClinicalRecordRepository clinicalRecords, Connection connection, Clock clock) {
        this.appointments = appointments;
        this.professionals = professionals;
        this.clinicalRecords = clinicalRecords;
        this.connection = connection;
        this.clock = clock;
    }

    public List<Appointment> listArrivedAppointments(String professionalId, LocalDate date) {
        if (professionalId == null || professionalId.isBlank() || date == null) {
            throw new BookingException("INVALID_CONSULTATION_DATA");
        }
        if (professionals.findById(professionalId) == null) {
            throw new BookingException("PROFESSIONAL_NOT_FOUND");
        }
        List<Appointment> found = new ArrayList<>();
        for (Appointment appointment : appointments.getAll()) {
            if ("ARRIVED".equals(appointment.getStatus())
                    && professionalId.equals(appointment.getProfessionalId())
                    && appointment.getInterval().getStartsAt().toLocalDate().equals(date)) {
                found.add(appointment);
            }
        }
        return found;
    }

    public Consultation recordConsultation(String appointmentId, String professionalId, String observations,
            String diagnosis, String treatmentRecommendations, boolean followUpRequired, String additionalNotes) {
        Appointment appointment = appointments.findById(appointmentId);
        if (appointment == null) {
            throw new BookingException("APPOINTMENT_NOT_FOUND");
        }
        if (professionals.findById(professionalId) == null) {
            throw new BookingException("PROFESSIONAL_NOT_FOUND");
        }
        appointment.checkConsultable(professionalId);
        validateClinicalData(observations, followUpRequired, additionalNotes);
        if (!clinicalRecords.findByAppointment(appointmentId).isEmpty()) {
            throw new BookingException("CONSULTATION_ALREADY_RECORDED");
        }

        Consultation consultation = new Consultation(null, appointment, LocalDateTime.now(clock), observations.trim(),
                normalizeOptional(diagnosis), normalizeOptional(treatmentRecommendations), followUpRequired);
        if (connection == null) {
            Consultation saved = clinicalRecords.saveConsultation(consultation);
            appointments.finalizeAppointment(appointmentId, normalizeOptional(additionalNotes));
            return saved;
        }

        boolean originalAutoCommit = true;
        boolean transactionStarted = false;
        boolean autoCommitRead = false;
        try {
            originalAutoCommit = connection.getAutoCommit();
            autoCommitRead = true;
            connection.setAutoCommit(false);
            transactionStarted = true;
            Consultation saved = clinicalRecords.saveConsultation(consultation);
            appointments.finalizeAppointment(appointmentId, normalizeOptional(additionalNotes));
            connection.commit();
            transactionStarted = false;
            return saved;
        } catch (SQLException | RuntimeException exception) {
            if (transactionStarted) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackException) {
                    exception.addSuppressed(rollbackException);
                }
            }
            if (exception instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new PersistenceException("Could not finalize consultation for appointment " + appointmentId,
                    exception);
        } finally {
            if (autoCommitRead) {
                try {
                    connection.setAutoCommit(originalAutoCommit);
                } catch (SQLException exception) {
                    throw new PersistenceException("Could not restore SQLite transaction mode", exception);
                }
            }
        }
    }

    public void validateClinicalData(String observations, boolean followUpRequired, String additionalNotes) {
        if (observations == null || observations.isBlank()) {
            throw new BookingException("INVALID_CONSULTATION_DATA");
        }
    }

    private static String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
