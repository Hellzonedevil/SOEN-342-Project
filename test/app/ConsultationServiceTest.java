package app;

import booking.Appointment;
import booking.BookingException;
import consultation.Consultation;

import static app.TestSupport.*;

/** Consultation arrival, recording, and appointment-finalization tests. */
public class ConsultationServiceTest {
    public static void main(String[] args) {
        consultationRequiresArrivalAndAssignedProfessional();
        consultationDataMustBeValidAndCannotBeRecordedTwice();
        System.out.println("ConsultationServiceTest passed!");
    }

    static void consultationRequiresArrivalAndAssignedProfessional() {
        AppContext context = context();
        String assigned = professional(context, "Ari", "Martin", null);
        String other = professional(context, "Rae", "Chen", null);
        Appointment appointment = context.getBookingService()
                .bookAppointment("PAT-1", assigned, "SRV-1", DAY.atTime(9, 0), null);

        expectCode("PATIENT_NOT_ARRIVED", () -> context.getConsultationService().recordConsultation(
                appointment.getAppointmentId(), assigned, "Vitals normal", null, null, false, null));
        context.getBookingService().registerArrival(appointment.getAppointmentId());
        expectCode("PROFESSIONAL_MISMATCH", () -> context.getConsultationService().recordConsultation(
                appointment.getAppointmentId(), other, "Vitals normal", null, null, false, null));

        Consultation recorded = context.getConsultationService().recordConsultation(appointment.getAppointmentId(),
                assigned, "Vitals normal", "No acute findings", "Rest and monitor", true,
                "Patient requested follow-up");
        Appointment completed = context.getAppointments().findById(appointment.getAppointmentId());
        check("COMPLETED".equals(completed.getStatus()), "consultation finalizes the appointment");
        check("Patient requested follow-up".equals(completed.getAdditionalNotes()),
                "additional notes are retained");
        check(recorded.getConsultationId() != null
                && context.getClinicalRecords().findByPatient("PAT-1").getConsultations().size() == 1,
                "consultation is attached to the patient's clinical record");
    }

    static void consultationDataMustBeValidAndCannotBeRecordedTwice() {
        AppContext context = context();
        String assigned = professional(context, "Jordan", "Park", null);
        Appointment appointment = context.getBookingService()
                .bookAppointment("PAT-1", assigned, "SRV-1", DAY.atTime(9, 0), null);

        expectCode("APPOINTMENT_NOT_FOUND", () -> context.getConsultationService().recordConsultation(
                "APT-404", assigned, "Vitals normal", null, null, false, null));
        context.getBookingService().registerArrival(appointment.getAppointmentId());
        expectCode("INVALID_CONSULTATION_DATA", () -> context.getConsultationService().recordConsultation(
                appointment.getAppointmentId(), assigned, " ", null, null, false, null));

        context.getConsultationService().recordConsultation(appointment.getAppointmentId(), assigned,
                "Vitals normal", null, null, false, null);
        expectCode("APPOINTMENT_NOT_CONSULTABLE", () -> context.getConsultationService().recordConsultation(
                appointment.getAppointmentId(), assigned, "Second attempt", null, null, false, null));
    }
}
