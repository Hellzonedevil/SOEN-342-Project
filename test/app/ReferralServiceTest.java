package app;

import booking.Appointment;
import booking.Specialty;
import calendar.CalendarExportType;
import referral.Priority;
import referral.ReferrerRef;
import referral.Referral;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static app.TestSupport.*;

/** Referral validation, eligibility, and calendar integration tests. */
public class ReferralServiceTest {
    public static void main(String[] args) throws Exception {
        referralRequiresAValidRequestedDestination();
        requestedSpecialtySupportsReferralTypeCalendarExport();
        System.out.println("ReferralServiceTest passed!");
    }

    static void referralRequiresAValidRequestedDestination() {
        AppContext context = context();
        String referrer = professional(context, "Morgan", "Lee", null);
        expectCode("INVALID_REFERRAL_DATA", () -> context.getReferralService().issueReferral("PAT-1",
                ReferrerRef.internal(referrer), null, null, "Missing requested destination", Priority.ROUTINE));
        expectCode("INVALID_REFERRAL_DATA", () -> context.getReferralService().issueReferral("PAT-1",
                ReferrerRef.internal("PRO-404"), null, "PRO-404", "Unknown professionals", Priority.ROUTINE));
    }

    static void requestedSpecialtySupportsReferralTypeCalendarExport() throws Exception {
        AppContext context = context();
        Specialty cardiology = context.getServices().findOrCreateSpecialty("Cardiology");
        String referrer = professional(context, "Morgan", "Lee", null);
        String specialist = professional(context, "Sam", "Patel", cardiology);
        Referral referral = context.getReferralService().issueReferral("PAT-1", ReferrerRef.internal(referrer),
                cardiology.getSpecialtyId(), specialist, "Recurring palpitations", Priority.URGENT);
        check(cardiology.getSpecialtyId().equals(context.getReferrals().findById(referral.getReferralId())
                .getRequestedSpecialty().getSpecialtyId()), "requested specialty is available from the repository");
        check(context.getCatalog().referralIsEligible(referral.getReferralId(), "PAT-1", specialist, "SRV-4"),
                "matching issued referral is eligible for booking");

        expectCode("INVALID_REFERRAL", () -> context.getBookingService().bookAppointment("PAT-1", referrer,
                "SRV-4", DAY.atTime(9, 0), referral.getReferralId()));
        Appointment appointment = context.getBookingService().bookAppointment("PAT-1", specialist, "SRV-4",
                DAY.atTime(9, 0), referral.getReferralId());
        Path calendar = Files.createTempFile("referral-calendar", ".ics");
        int exported = context.getCalendarExport().exportAppointments(CalendarExportType.REFERRAL_TYPE,
                "cardiology", DAY, calendar);
        check(exported == 1 && Files.readString(calendar, StandardCharsets.UTF_8)
                .contains(appointment.getAppointmentId()), "calendar export filters by requested specialty");
    }
}
