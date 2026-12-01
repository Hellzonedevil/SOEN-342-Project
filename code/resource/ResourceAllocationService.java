package resource;

import booking.Appointment;
import booking.ResourcePort;
import booking.TimeInterval;

import java.util.List;

/**
 * Checks and allocates the resources a service requires (Iteration III). BookingService reaches it through the
 * ResourcePort interface; the CLI also uses it to show requirements and allocations.
 */
public class ResourceAllocationService implements ResourcePort {
    private final ResourceRepository resources;
    private final ResourceAllocationRepository allocations;

    public ResourceAllocationService(ResourceRepository resources, ResourceAllocationRepository allocations) {
        this.resources = resources;
        this.allocations = allocations;
    }

    @Override
    public boolean isAvailable(String serviceId, TimeInterval interval, String excludedAppointmentId) {
        for (ResourceRequirement requirement : resources.findRequirements(serviceId)) {
            Resource resource = requirement.getResource();
            List<ResourceAllocation> overlapping =
                    allocations.findActiveOverlapping(resource.getResourceId(), interval, excludedAppointmentId);
            if (!resource.hasCapacityFor(requirement.getQuantity(), overlapping, interval)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void allocate(Appointment appointment) {
        for (ResourceRequirement requirement : resources.findRequirements(appointment.getServiceId())) {
            allocations.create(appointment, requirement.getResource(), requirement.getQuantity());
        }
    }

    public List<ResourceRequirement> getRequirements(String serviceId) {
        return resources.findRequirements(serviceId);
    }

    public List<ResourceAllocation> getAllocations(String appointmentId) {
        return allocations.findByAppointment(appointmentId);
    }

    public List<Resource> getResources() {
        return resources.getAll();
    }
}
