package resource;

import booking.Appointment;
import booking.TimeInterval;

/**
 * A quantity of a resource reserved for one appointment. It uses the appointment's interval, so it follows a
 * rescheduled appointment, and it stops counting once the appointment is cancelled (the record is kept as history).
 */
public class ResourceAllocation {
    private final String allocationId;
    private final Appointment appointment;
    private final Resource resource;
    private final int quantity;

    public ResourceAllocation(String allocationId, Appointment appointment, Resource resource, int quantity) {
        this.allocationId = allocationId;
        this.appointment = appointment;
        this.resource = resource;
        this.quantity = quantity;
    }

    public String getAllocationId() { return allocationId; }
    public Appointment getAppointment() { return appointment; }
    public Resource getResource() { return resource; }
    public int getQuantity() { return quantity; }

    public TimeInterval getInterval() {
        return appointment.getInterval();
    }

    public boolean isActive() {
        return !"CANCELLED".equals(appointment.getStatus());
    }

    @Override
    public String toString() {
        return resource.getName() + " x" + quantity;
    }
}
