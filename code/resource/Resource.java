package resource;

import booking.TimeInterval;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A predefined clinic resource that some services require beyond the professional's availability.
 * The capacity is the number of units that can be used at the same time (1 for a room).
 */
public abstract class Resource {
    private final String resourceId;
    private final String name;
    private final int capacity;

    protected Resource(String resourceId, String name, int capacity) {
        if (resourceId == null || resourceId.isBlank() || name == null || name.isBlank()) {
            throw new IllegalArgumentException("A resource needs an identifier and a name");
        }
        if (capacity <= 0) {
            throw new IllegalArgumentException("A resource capacity must be positive");
        }
        this.resourceId = resourceId;
        this.name = name;
        this.capacity = capacity;
    }

    public String getResourceId() { return resourceId; }
    public String getName() { return name; }
    public int getCapacity() { return capacity; }

    public abstract ResourceType getType();

    /**
     * Information Expert: the resource knows its capacity, so it decides whether the requested quantity still fits
     * next to the active allocations that overlap the interval (OCL constraint 6, no double booking).
     * The peak use inside the interval is reached at its start or at the start of one of the overlapping allocations.
     */
    public boolean hasCapacityFor(int quantity, List<ResourceAllocation> overlapping, TimeInterval interval) {
        if (quantity <= 0 || quantity > capacity) {
            return false;
        }
        List<LocalDateTime> checkpoints = new ArrayList<>();
        checkpoints.add(interval.getStartsAt());
        for (ResourceAllocation allocation : overlapping) {
            LocalDateTime start = allocation.getInterval().getStartsAt();
            if (start.isAfter(interval.getStartsAt()) && start.isBefore(interval.getEndsAt())) {
                checkpoints.add(start);
            }
        }
        for (LocalDateTime moment : checkpoints) {
            int inUse = quantity;
            for (ResourceAllocation allocation : overlapping) {
                TimeInterval used = allocation.getInterval();
                if (!used.getStartsAt().isAfter(moment) && moment.isBefore(used.getEndsAt())) {
                    inUse += allocation.getQuantity();
                }
            }
            if (inUse > capacity) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        return name;
    }
}
