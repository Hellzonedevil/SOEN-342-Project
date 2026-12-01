package resource;

import booking.Appointment;
import booking.AppointmentRepository;
import booking.TimeInterval;
import persistence.PersistenceException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Stores resource allocations in memory or in SQLite. A row only keeps the appointment and the resource
 * (Foreign Key Mapping); the interval and the status are read from the appointment.
 */
public class ResourceAllocationRepository {
    private final List<ResourceAllocation> allocations = new ArrayList<>();
    private final Connection connection;
    private final AppointmentRepository appointments;
    private final ResourceRepository resources;
    private int nextId = 1;

    public ResourceAllocationRepository(AppointmentRepository appointments, ResourceRepository resources) {
        this(null, appointments, resources);
    }

    public ResourceAllocationRepository(Connection connection, AppointmentRepository appointments,
            ResourceRepository resources) {
        this.connection = connection;
        this.appointments = appointments;
        this.resources = resources;
        if (connection != null) {
            nextId = readNextId();
        }
    }

    public ResourceAllocation create(Appointment appointment, Resource resource, int quantity) {
        String allocationId = "ALC-" + nextId;
        ResourceAllocation allocation = new ResourceAllocation(allocationId, appointment, resource, quantity);
        if (connection == null) {
            allocations.add(allocation);
        } else {
            String sql = "INSERT INTO resource_allocation (allocation_id, appointment_id, resource_id, quantity) "
                    + "VALUES (?, ?, ?, ?)";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, allocationId);
                statement.setString(2, appointment.getAppointmentId());
                statement.setString(3, resource.getResourceId());
                statement.setInt(4, quantity);
                statement.executeUpdate();
            } catch (SQLException exception) {
                throw new PersistenceException("Could not save allocation " + allocationId, exception);
            }
        }
        nextId++;
        return allocation;
    }

    public List<ResourceAllocation> findByAppointment(String appointmentId) {
        if (connection == null) {
            List<ResourceAllocation> result = new ArrayList<>();
            for (ResourceAllocation allocation : allocations) {
                if (allocation.getAppointment().getAppointmentId().equals(appointmentId)) {
                    result.add(allocation);
                }
            }
            return result;
        }
        String sql = "SELECT allocation_id, appointment_id, resource_id, quantity FROM resource_allocation "
                + "WHERE appointment_id = ? ORDER BY rowid";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, appointmentId);
            return readAll(statement);
        } catch (SQLException exception) {
            throw new PersistenceException("Could not read the allocations of " + appointmentId, exception);
        }
    }

    /** Allocations of the resource whose appointment is not cancelled and overlaps the interval. */
    public List<ResourceAllocation> findActiveOverlapping(String resourceId, TimeInterval interval,
            String excludedAppointmentId) {
        if (connection == null) {
            List<ResourceAllocation> result = new ArrayList<>();
            for (ResourceAllocation allocation : allocations) {
                if (allocation.getResource().getResourceId().equals(resourceId) && allocation.isActive()
                        && allocation.getInterval().overlaps(interval)
                        && !allocation.getAppointment().getAppointmentId().equals(excludedAppointmentId)) {
                    result.add(allocation);
                }
            }
            return result;
        }
        // half-open intervals: 09:00-09:30 and 09:30-10:00 do not overlap
        String sql = "SELECT ra.allocation_id, ra.appointment_id, ra.resource_id, ra.quantity "
                + "FROM resource_allocation ra JOIN appointment a ON a.appointment_id = ra.appointment_id "
                + "WHERE ra.resource_id = ? AND a.status <> 'CANCELLED' AND a.starts_at < ? AND ? < a.ends_at "
                + "AND (? IS NULL OR a.appointment_id <> ?) ORDER BY a.starts_at";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, resourceId);
            statement.setString(2, interval.getEndsAt().toString());
            statement.setString(3, interval.getStartsAt().toString());
            statement.setString(4, excludedAppointmentId);
            statement.setString(5, excludedAppointmentId);
            return readAll(statement);
        } catch (SQLException exception) {
            throw new PersistenceException("Could not check the allocations of " + resourceId, exception);
        }
    }

    public List<ResourceAllocation> getAll() {
        if (connection == null) {
            return new ArrayList<>(allocations);
        }
        String sql = "SELECT allocation_id, appointment_id, resource_id, quantity FROM resource_allocation ORDER BY rowid";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            return readAll(statement);
        } catch (SQLException exception) {
            throw new PersistenceException("Could not list allocations", exception);
        }
    }

    private List<ResourceAllocation> readAll(PreparedStatement statement) throws SQLException {
        List<ResourceAllocation> result = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                Appointment appointment = appointments.findById(rows.getString("appointment_id"));
                Resource resource = resources.findById(rows.getString("resource_id"));
                if (appointment == null || resource == null) {
                    throw new PersistenceException("Allocation " + rows.getString("allocation_id")
                            + " references a missing appointment or resource");
                }
                result.add(new ResourceAllocation(rows.getString("allocation_id"), appointment, resource,
                        rows.getInt("quantity")));
            }
        }
        return result;
    }

    private int readNextId() {
        try (Statement statement = connection.createStatement();
                ResultSet row = statement.executeQuery(
                        "SELECT COALESCE(MAX(CAST(SUBSTR(allocation_id, 5) AS INTEGER)), 0) + 1 "
                                + "FROM resource_allocation WHERE allocation_id LIKE 'ALC-%'")) {
            return row.next() ? row.getInt(1) : 1;
        } catch (SQLException exception) {
            throw new PersistenceException("Could not read the next allocation identifier", exception);
        }
    }
}
