package app;

import booking.Appointment;
import booking.Specialty;
import referral.Priority;
import waitlist.CancellationResult;
import waitlist.OfferOutcome;
import waitlist.WaitlistCandidate;
import waitlist.WaitlistEntry;
import waitlist.WaitlistStatus;

import java.util.List;

import static app.TestSupport.*;

/** Waitlist placement, prioritization, cancellation matching, and phone-offer tests. */
public class WaitlistServiceTest {
    public static void main(String[] args) {
        cancellationReturnsPriorityOrderedCandidates();
        offerOutcomesFulfillOrAllowRemoval();
        System.out.println("WaitlistServiceTest passed!");
    }

    static void cancellationReturnsPriorityOrderedCandidates() {
        AppContext context = context();
        Specialty cardiology = context.getServices().findOrCreateSpecialty("Cardiology");
        String specialist = professional(context, "Casey", "Ng", cardiology);
        Appointment appointment = context.getBookingService()
                .bookAppointment("PAT-1", specialist, "SRV-1", DAY.atTime(9, 0), null);
        WaitlistEntry routine = context.getWaitlistService().requestWaitlistPlacement("PAT-2", "SRV-1",
                Priority.ROUTINE, null, cardiology.getSpecialtyId(), DAY, DAY);
        WaitlistEntry urgent = context.getWaitlistService().requestWaitlistPlacement("PAT-3", "SRV-1",
                Priority.URGENT, specialist, null, DAY, DAY);
        context.getWaitlistService().changeWaitlistPriority(routine.getWaitlistEntryId(), Priority.EMERGENT);
        expectCode("WAITLIST_ENTRY_ALREADY_EXISTS", () -> context.getWaitlistService()
                .requestWaitlistPlacement("PAT-2", "SRV-1", Priority.ROUTINE, specialist, null, DAY, DAY));

        CancellationResult result = context.getCancellationService()
                .cancelAppointment(appointment.getAppointmentId(), "Patient called to cancel");
        List<WaitlistCandidate> candidates = result.getCandidates();
        check(candidates.size() == 2, "cancellation returns both eligible waitlist candidates");
        check(candidates.get(0).getWaitlistEntryId().equals(routine.getWaitlistEntryId())
                && candidates.get(1).getWaitlistEntryId().equals(urgent.getWaitlistEntryId()),
                "candidates are sorted by descending priority");
    }

    static void offerOutcomesFulfillOrAllowRemoval() {
        AppContext context = context();
        String specialist = professional(context, "Casey", "Ng", null);
        Appointment appointment = context.getBookingService()
                .bookAppointment("PAT-1", specialist, "SRV-1", DAY.atTime(9, 0), null);
        WaitlistEntry declined = context.getWaitlistService().requestWaitlistPlacement("PAT-2", "SRV-1",
                Priority.ROUTINE, specialist, null, DAY, DAY);
        WaitlistEntry accepted = context.getWaitlistService().requestWaitlistPlacement("PAT-3", "SRV-1",
                Priority.URGENT, specialist, null, DAY, DAY);
        context.getBookingService().cancelAppointment(appointment.getAppointmentId());

        context.getWaitlistService().recordPhoneOffer(declined.getWaitlistEntryId(), appointment.getAppointmentId(),
                OfferOutcome.DECLINED);
        context.getWaitlistService().removeWaitlistEntry(declined.getWaitlistEntryId());
        check(context.getWaitlist().findById(declined.getWaitlistEntryId()).getStatus() == WaitlistStatus.REMOVED,
                "declined entry can be removed");

        context.getWaitlistService().recordPhoneOffer(accepted.getWaitlistEntryId(), appointment.getAppointmentId(),
                OfferOutcome.ACCEPTED);
        check(context.getWaitlist().findById(accepted.getWaitlistEntryId()).getStatus() == WaitlistStatus.FULFILLED,
                "accepted offer fulfills its entry");
    }
}
