package app;

import booking.BookingException;
import booking.HealthcareProfessional;
import booking.RepetitionRule;
import booking.Specialty;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;

final class TestSupport {
    static final LocalDate DAY = LocalDate.of(2026, 12, 7);

    private TestSupport() { }

    static AppContext context() {
        AppContext context = new AppContext();
        context.seedDemoData();
        return context;
    }

    static String professional(AppContext context, String first, String last, Specialty specialty) {
        HealthcareProfessional professional = context.getProfessionals()
                .findOrCreate(first, last, "Dr.", specialty);
        context.getAvailabilityService().createAvailability(professional.getProfessionalId(), DAY, DAY,
                RepetitionRule.weekly(EnumSet.of(DayOfWeek.MONDAY)), LocalTime.of(8, 0), LocalTime.of(17, 0));
        return professional.getProfessionalId();
    }

    static void expectCode(String code, Runnable action) {
        try {
            action.run();
        } catch (BookingException exception) {
            check(code.equals(exception.getCode()), "expected " + code + " but got " + exception.getCode());
            return;
        }
        throw new AssertionError("expected BookingException " + code);
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
