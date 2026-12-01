package calendar;

import java.nio.file.Path;
import java.util.List;

/**
 * Gateway (Iteration III): the only way the domain reaches the external calendar format.
 * The export service builds CalendarEvents and never deals with the iCalendar syntax itself.
 */
public interface CalendarGateway {
    /** Writes the events as one calendar file; throws CalendarExportException("CANNOT_WRITE_FILE") on failure. */
    void writeCalendar(String calendarName, List<CalendarEvent> events, Path file);
}
