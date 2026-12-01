package calendar;

/** Signals why an appointment export could not be done, with a code shown by the CLI. */
public class CalendarExportException extends RuntimeException {
    private final String code;

    public CalendarExportException(String code) {
        super(code);
        this.code = code;
    }

    public CalendarExportException(String code, Throwable cause) {
        super(code, cause);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
