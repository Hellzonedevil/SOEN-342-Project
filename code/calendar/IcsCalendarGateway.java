package calendar;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Gateway implementation that writes an iCalendar (.ics, RFC 5545) file.
 * All format details stay here: CRLF line endings, UTC date-times, text escaping and line folding at 75 octets.
 * Using the iCal4j library instead would only change this class.
 */
public class IcsCalendarGateway implements CalendarGateway {
    private static final DateTimeFormatter UTC_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final String CRLF = "\r\n";
    private static final int MAX_LINE_OCTETS = 75;

    private final ZoneId clinicZone;
    private final Clock clock;

    /** Appointment times are local to the clinic in Montreal. */
    public IcsCalendarGateway() {
        this(ZoneId.of("America/Montreal"), Clock.systemUTC());
    }

    public IcsCalendarGateway(ZoneId clinicZone, Clock clock) {
        this.clinicZone = clinicZone;
        this.clock = clock;
    }

    @Override
    public void writeCalendar(String calendarName, List<CalendarEvent> events, Path file) {
        StringBuilder ics = new StringBuilder();
        line(ics, "BEGIN:VCALENDAR");
        line(ics, "VERSION:2.0");
        line(ics, "PRODID:-//SOEN 342//Appointment Tracking System//EN");
        line(ics, "CALSCALE:GREGORIAN");
        line(ics, "METHOD:PUBLISH");
        line(ics, "X-WR-CALNAME:" + escape(calendarName));
        String stamp = clock.instant().atOffset(ZoneOffset.UTC).format(UTC_FORMAT);
        for (CalendarEvent event : events) {
            line(ics, "BEGIN:VEVENT");
            line(ics, "UID:" + escape(event.getUid()));
            line(ics, "DTSTAMP:" + stamp);
            line(ics, "DTSTART:" + utc(event.getStartsAt()));
            line(ics, "DTEND:" + utc(event.getEndsAt()));
            line(ics, "SUMMARY:" + escape(event.getSummary()));
            line(ics, "DESCRIPTION:" + escape(event.getDescription()));
            line(ics, "STATUS:CONFIRMED");
            line(ics, "END:VEVENT");
        }
        line(ics, "END:VCALENDAR");
        try {
            Files.writeString(file, ics.toString(), StandardCharsets.UTF_8);
        } catch (IOException | SecurityException exception) {
            throw new CalendarExportException("CANNOT_WRITE_FILE", exception);
        }
    }

    private String utc(LocalDateTime local) {
        return local.atZone(clinicZone).withZoneSameInstant(ZoneOffset.UTC).format(UTC_FORMAT);
    }

    /** TEXT escaping from RFC 5545: backslash, semicolon, comma and new lines. */
    static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replace("\r\n", "\\n").replace("\n", "\\n").replace("\r", "\\n");
    }

    /** Appends one content line, folded so that no physical line is longer than 75 octets in UTF-8. */
    static void line(StringBuilder out, String content) {
        int octets = 0;
        int i = 0;
        while (i < content.length()) {
            int codePoint = content.codePointAt(i);
            int size = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8).length;
            if (octets + size > MAX_LINE_OCTETS) {
                out.append(CRLF).append(' ');
                octets = 1;
            }
            out.appendCodePoint(codePoint);
            octets += size;
            i += Character.charCount(codePoint);
        }
        out.append(CRLF);
    }
}
