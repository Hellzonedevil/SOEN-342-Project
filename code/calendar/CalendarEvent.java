package calendar;

import java.time.LocalDateTime;

/**
 * Value Object handed to the CalendarGateway: only the text that may leave the clinic.
 * It never carries RAMQ or insurance numbers, dates of birth, clinical reasons or diagnoses.
 */
public class CalendarEvent {
    private final String uid;
    private final LocalDateTime startsAt;
    private final LocalDateTime endsAt;
    private final String summary;
    private final String description;

    public CalendarEvent(String uid, LocalDateTime startsAt, LocalDateTime endsAt, String summary, String description) {
        this.uid = uid;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.summary = summary;
        this.description = description;
    }

    public String getUid() { return uid; }
    public LocalDateTime getStartsAt() { return startsAt; }
    public LocalDateTime getEndsAt() { return endsAt; }
    public String getSummary() { return summary; }
    public String getDescription() { return description; }
}
