package resource;

import app.AppContext;
import booking.Appointment;
import booking.BookingException;
import booking.HealthcareProfessional;
import booking.Patient;
import booking.RepetitionRule;
import booking.TimeInterval;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;

/**
 * Resource allocation (Iteration III, OCL constraints 5 and 6). Run: java -cp out resource.ResourceAllocationTest
 * The SQLite part needs the sqlite-jdbc driver on the classpath (see README) and is skipped without it.
 * Seeded resources: ECG machine x1, Portable X-ray unit x1, Procedure room, Nurse (headcount 2).
 * SRV-2 Cardiology (60 min) needs ECG x1 + Nurse x1; SRV-5 Minor procedure (45 min) needs Procedure room + Nurse x2.
 */
public class ResourceAllocationTest {
    private static final LocalDate DAY = LocalDate.of(2026, 12, 7); // a Monday

    public static void main(String[] args) throws Exception {
        bookingAllocatesTheRequiredResources();
        aBusyResourceBlocksAnotherProfessional();
        roleHeadcountAndCancellationAreRespected();
        rescheduleAndSearchCheckResources();
        peakUseIsComputedInsideTheInterval();
        invalidRequirementsAreRejected();
        sqliteKeepsAllocationsAcrossRestarts();
        System.out.println("ResourceAllocationTest passed!");
    }

    static void bookingAllocatesTheRequiredResources() {
        AppContext ctx = context();
        String marc = professional(ctx, "Marc", "Bouchard", 8, 0);
        Appointment a = ctx.getBookingService().bookAppointment("PAT-1", marc, "SRV-2", at(9, 0), null);
        List<ResourceAllocation> allocated = ctx.getResourceService().getAllocations(a.getAppointmentId());
        check(allocated.size() == 2, "cardiology gets the ECG machine and one nurse");
        check(allocated.get(0).getResource().getName().equals("ECG machine") && allocated.get(0).getQuantity() == 1, "ECG x1");
        check(allocated.get(1).getResource().getName().equals("Nurse") && allocated.get(1).getQuantity() == 1, "Nurse x1");
        Appointment general = ctx.getBookingService().bookAppointment("PAT-2", marc, "SRV-1", at(10, 0), null);
        check(ctx.getResourceService().getAllocations(general.getAppointmentId()).isEmpty(),
                "a service without requirements allocates nothing");
    }

    static void aBusyResourceBlocksAnotherProfessional() {
        AppContext ctx = context();
        String marc = professional(ctx, "Marc", "Bouchard", 8, 0);
        String lea = professional(ctx, "Léa", "Fortin", 8, 30);
        String paul = professional(ctx, "Paul", "Nguyen", 8, 0);
        ctx.getBookingService().bookAppointment("PAT-1", marc, "SRV-2", at(9, 0), null);
        int before = ctx.getAppointments().getAll().size();
        expectCode("RESOURCE_UNAVAILABLE", () -> ctx.getBookingService().bookAppointment("PAT-2", lea, "SRV-2", at(9, 30), null));
        check(ctx.getAppointments().getAll().size() == before, "no appointment is created when a resource is busy");
        ctx.getBookingService().bookAppointment("PAT-2", paul, "SRV-2", at(10, 0), null);
        check(ctx.getAppointments().getAll().size() == before + 1, "09:00-10:00 and 10:00-11:00 do not overlap");
        expectCode("SLOT_UNAVAILABLE", () -> ctx.getBookingService().bookAppointment("PAT-3", marc, "SRV-1", at(9, 30), null));
    }

    static void roleHeadcountAndCancellationAreRespected() {
        AppContext ctx = context();
        String lea = professional(ctx, "Léa", "Fortin", 8, 30);
        String paul = professional(ctx, "Paul", "Nguyen", 8, 0);
        Appointment procedure = ctx.getBookingService().bookAppointment("PAT-1", paul, "SRV-5", at(11, 0), null);
        check(ctx.getResourceService().getAllocations(procedure.getAppointmentId()).get(1).getQuantity() == 2, "2 nurses");
        expectCode("RESOURCE_UNAVAILABLE", () -> ctx.getBookingService().bookAppointment("PAT-2", lea, "SRV-2", at(11, 30), null));
        ctx.getBookingService().cancelAppointment(procedure.getAppointmentId());
        Appointment cardiology = ctx.getBookingService().bookAppointment("PAT-2", lea, "SRV-2", at(11, 30), null);
        check(cardiology.getStatus().equals("CONFIRMED"), "a cancelled appointment frees its nurses");
        check(ctx.getResourceService().getAllocations(procedure.getAppointmentId()).size() == 2,
                "allocations of a cancelled appointment are kept as history");
        expectCode("RESOURCE_UNAVAILABLE", () -> ctx.getBookingService().bookAppointment("PAT-3", paul, "SRV-5", at(11, 0), null));
    }

    static void rescheduleAndSearchCheckResources() {
        AppContext ctx = context();
        String marc = professional(ctx, "Marc", "Bouchard", 8, 0);
        String lea = professional(ctx, "Léa", "Fortin", 8, 30);
        Appointment marcs = ctx.getBookingService().bookAppointment("PAT-1", marc, "SRV-2", at(9, 0), null);
        Appointment leas = ctx.getBookingService().bookAppointment("PAT-2", lea, "SRV-2", at(13, 30), null);
        expectCode("RESOURCE_UNAVAILABLE", () -> ctx.getBookingService().rescheduleAppointment(leas.getAppointmentId(), at(9, 30)));
        check(ctx.getAppointments().findById(leas.getAppointmentId()).getInterval().getStartsAt().equals(at(13, 30)),
                "a refused reschedule leaves the appointment unchanged");
        Appointment moved = ctx.getBookingService().rescheduleAppointment(marcs.getAppointmentId(), at(10, 0));
        check(ctx.getResourceService().getAllocations(moved.getAppointmentId()).get(0).getInterval().getStartsAt().equals(at(10, 0)),
                "allocations follow the rescheduled appointment");
        ctx.getBookingService().bookAppointment("PAT-3", lea, "SRV-2", at(8, 30), null);
        TimeInterval morning = new TimeInterval(at(8, 0), at(13, 0));
        List<TimeInterval> offered = ctx.getBookingService().findAvailableSlots(lea, "SRV-2", morning);
        check(offered.size() == 1 && offered.get(0).getStartsAt().equals(at(11, 30)),
                "Léa is booked at 08:30 and the ECG machine is used 10:00-11:00, so only 11:30 is offered");
        for (TimeInterval slot : offered) {
            check(!slot.overlaps(moved.getInterval()), "search does not offer times when the ECG machine is in use");
        }
        check(ctx.getBookingService().findAvailableSlots(lea, "SRV-1", morning).size() == 7,
                "services without requirements are only limited by Léa's own bookings");
    }

    static void peakUseIsComputedInsideTheInterval() {
        HumanResourceRole nurse = new HumanResourceRole("RES-X", "Nurse", 2);
        Patient p = new Patient("PAT-9", "Test", "Patient", null, null, null);
        Appointment early = new Appointment("APT-91", p, "PRO-1", null, "SRV-2", new TimeInterval(at(9, 0), at(9, 30)), null);
        Appointment late = new Appointment("APT-92", p, "PRO-2", null, "SRV-2", new TimeInterval(at(9, 30), at(10, 0)), null);
        List<ResourceAllocation> overlapping = List.of(new ResourceAllocation("A1", early, nurse, 1),
                new ResourceAllocation("A2", late, nurse, 1));
        TimeInterval hour = new TimeInterval(at(9, 0), at(10, 0));
        check(nurse.hasCapacityFor(1, overlapping, hour), "never more than 2 nurses at the same moment");
        check(!nurse.hasCapacityFor(2, overlapping, hour), "3 nurses would be needed at 09:00");
        check(!nurse.hasCapacityFor(3, List.of(), hour), "a quantity above the capacity never fits");
        Room room = new Room("RES-Y", "Room", "1");
        check(room.getCapacity() == 1 && !room.hasCapacityFor(1, List.of(overlapping.get(0)), hour), "a room is used once at a time");
    }

    static void invalidRequirementsAreRejected() {
        ResourceRepository repository = new ResourceRepository();
        repository.add(new Room("RES-1", "Exam room", "101"));
        expectIllegal(() -> repository.addRequirement("SRV-1", "RES-1", 2));
        expectIllegal(() -> repository.addRequirement("SRV-1", "RES-404", 1));
        expectIllegal(() -> repository.add(new Room("RES-1", "Duplicate", "102")));
        expectIllegal(() -> new Equipment("RES-2", "ECG", "ECG", 0));
    }

    static void sqliteKeepsAllocationsAcrossRestarts() throws Exception {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            System.out.println("  (SQLite part skipped: sqlite-jdbc is not on the classpath)");
            return;
        }
        Path db = Files.createTempDirectory("resources").resolve("clinic.db");
        String marc;
        String lea;
        try (AppContext ctx = new AppContext(db)) {
            ctx.seedDemoData();
            marc = professional(ctx, "Marc", "Bouchard", 8, 0);
            lea = professional(ctx, "Léa", "Fortin", 8, 30);
            ctx.getBookingService().bookAppointment("PAT-1", marc, "SRV-2", at(9, 0), null);
        }
        try (AppContext ctx = new AppContext(db)) {
            ctx.seedDemoData();
            check(ctx.getResourceService().getResources().size() == 5, "resources are stored once");
            check(ctx.getResourceService().getRequirements("SRV-5").size() == 2, "requirements are stored");
            Resource nurse = ctx.getResourceService().getResources().get(4);
            check(nurse instanceof HumanResourceRole && nurse.getCapacity() == 2, "single table inheritance restores the subclass");
            expectCode("RESOURCE_UNAVAILABLE", () -> ctx.getBookingService().bookAppointment("PAT-2", lea, "SRV-2", at(9, 30), null));
            Appointment next = ctx.getBookingService().bookAppointment("PAT-2", lea, "SRV-2", at(10, 30), null);
            check(ctx.getResourceService().getAllocations(next.getAppointmentId()).get(0).getAllocationId().equals("ALC-3"),
                    "allocation identifiers continue after a restart");
        }
    }

    // ------------------------------------------------------------------ helpers

    static AppContext context() {
        AppContext ctx = new AppContext();
        ctx.seedDemoData();
        return ctx;
    }

    /** Creates the professional with availability from the given time to 17:00 on DAY. */
    static String professional(AppContext ctx, String first, String last, int hour, int minute) {
        HealthcareProfessional p = ctx.getProfessionals().findOrCreate(first, last, "Dr.");
        ctx.getAvailabilityService().createAvailability(p.getProfessionalId(), DAY, DAY,
                RepetitionRule.weekly(EnumSet.of(DayOfWeek.MONDAY)), LocalTime.of(hour, minute), LocalTime.of(17, 0));
        return p.getProfessionalId();
    }

    static LocalDateTime at(int hour, int minute) {
        return DAY.atTime(hour, minute);
    }

    static void expectCode(String code, Runnable action) {
        try {
            action.run();
        } catch (BookingException e) {
            check(code.equals(e.getCode()), "expected " + code + " but got " + e.getCode());
            return;
        }
        throw new AssertionError("expected BookingException " + code);
    }

    static void expectIllegal(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException e) {
            return;
        }
        throw new AssertionError("expected IllegalArgumentException");
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
