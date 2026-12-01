package booking;

/**
 * Separated Interface (Iteration III, resource allocation): what BookingService needs from the resource module.
 * It is implemented by resource.ResourceAllocationService, so the booking package does not depend on it.
 */
public interface ResourcePort {

    /**
     * True when every resource required by the service is free for the whole interval.
     * Allocations of the excluded appointment are ignored (used when an appointment is rescheduled).
     */
    boolean isAvailable(String serviceId, TimeInterval interval, String excludedAppointmentId);

    /** Allocates the resources required by the appointment's service to that appointment. */
    void allocate(Appointment appointment);

    /** Special Case used when no resource module is wired: nothing is required and nothing is allocated. */
    ResourcePort NO_RESOURCES = new ResourcePort() {
        @Override
        public boolean isAvailable(String serviceId, TimeInterval interval, String excludedAppointmentId) {
            return true;
        }

        @Override
        public void allocate(Appointment appointment) {
        }
    };
}
