package resource;

import persistence.PersistenceException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stores the predefined resources and the requirements of each service, in memory or in SQLite.
 * The Room, Equipment and HumanResourceRole subclasses share one table (Single Table Inheritance):
 * resource_type tells which subclass a row is, and the columns of the other subclasses stay NULL.
 */
public class ResourceRepository {
    private static final String COLUMNS =
            "r.resource_id, r.resource_type, r.name, r.capacity, r.room_number, r.equipment_type, r.role_name";

    private final Map<String, Resource> resources = new LinkedHashMap<>();
    private final List<ResourceRequirement> requirements = new ArrayList<>();
    private final Connection connection;

    public ResourceRepository() {
        this(null);
    }

    public ResourceRepository(Connection connection) {
        this.connection = connection;
    }

    public void add(Resource resource) {
        if (resource == null) {
            throw new IllegalArgumentException("Resource is required");
        }
        if (findById(resource.getResourceId()) != null) {
            throw new IllegalArgumentException("Resource already exists: " + resource.getResourceId());
        }
        if (connection == null) {
            resources.put(resource.getResourceId(), resource);
            return;
        }
        String sql = "INSERT INTO resource (resource_id, resource_type, name, capacity, room_number, equipment_type, "
                + "role_name) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, resource.getResourceId());
            statement.setString(2, resource.getType().name());
            statement.setString(3, resource.getName());
            statement.setInt(4, resource.getCapacity());
            statement.setString(5, resource instanceof Room room ? room.getRoomNumber() : null);
            statement.setString(6, resource instanceof Equipment equipment ? equipment.getEquipmentType() : null);
            statement.setString(7, resource instanceof HumanResourceRole role ? role.getRoleName() : null);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new PersistenceException("Could not save resource " + resource.getResourceId(), exception);
        }
    }

    public Resource findById(String resourceId) {
        if (resourceId == null) {
            return null;
        }
        if (connection == null) {
            return resources.get(resourceId);
        }
        String sql = "SELECT " + COLUMNS + " FROM resource r WHERE r.resource_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, resourceId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? readResource(row) : null;
            }
        } catch (SQLException exception) {
            throw new PersistenceException("Could not find resource " + resourceId, exception);
        }
    }

    public List<Resource> getAll() {
        if (connection == null) {
            return new ArrayList<>(resources.values());
        }
        List<Resource> result = new ArrayList<>();
        String sql = "SELECT " + COLUMNS + " FROM resource r ORDER BY r.rowid";
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                result.add(readResource(rows));
            }
            return result;
        } catch (SQLException exception) {
            throw new PersistenceException("Could not list resources", exception);
        }
    }

    /** Records that every appointment for the service needs the given quantity of the resource. */
    public ResourceRequirement addRequirement(String serviceId, String resourceId, int quantity) {
        Resource resource = findById(resourceId);
        if (resource == null) {
            throw new IllegalArgumentException("Unknown resource: " + resourceId);
        }
        if (quantity > resource.getCapacity()) {
            throw new IllegalArgumentException("A service cannot need more than the capacity of " + resource.getName());
        }
        ResourceRequirement requirement = new ResourceRequirement(serviceId, resource, quantity);
        if (connection == null) {
            requirements.add(requirement);
            return requirement;
        }
        String sql = "INSERT INTO resource_requirement (service_id, resource_id, quantity) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, serviceId);
            statement.setString(2, resourceId);
            statement.setInt(3, quantity);
            statement.executeUpdate();
            return requirement;
        } catch (SQLException exception) {
            throw new PersistenceException("Could not save the resource requirement of " + serviceId, exception);
        }
    }

    public List<ResourceRequirement> findRequirements(String serviceId) {
        List<ResourceRequirement> result = new ArrayList<>();
        if (connection == null) {
            for (ResourceRequirement requirement : requirements) {
                if (requirement.getServiceId().equals(serviceId)) {
                    result.add(requirement);
                }
            }
            return result;
        }
        String sql = "SELECT " + COLUMNS + ", q.quantity FROM resource_requirement q "
                + "JOIN resource r ON r.resource_id = q.resource_id WHERE q.service_id = ? ORDER BY q.rowid";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, serviceId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    result.add(new ResourceRequirement(serviceId, readResource(rows), rows.getInt("quantity")));
                }
            }
            return result;
        } catch (SQLException exception) {
            throw new PersistenceException("Could not read the resource requirements of " + serviceId, exception);
        }
    }

    /** Maps one row back to the right subclass, using the resource_type discriminator. */
    private Resource readResource(ResultSet row) throws SQLException {
        String id = row.getString("resource_id");
        String name = row.getString("name");
        int capacity = row.getInt("capacity");
        ResourceType type = ResourceType.valueOf(row.getString("resource_type"));
        return switch (type) {
            case ROOM -> new Room(id, name, row.getString("room_number"));
            case EQUIPMENT -> new Equipment(id, name, row.getString("equipment_type"), capacity);
            case HUMAN_ROLE -> new HumanResourceRole(id, row.getString("role_name"), capacity);
        };
    }
}
