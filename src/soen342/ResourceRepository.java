package soen342;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/** Repository over resource, resource_requirement and resource_allocation. */
public final class ResourceRepository {
    private static final String UPSERT_RESOURCE = """
            INSERT INTO resource (resource_id, name, resource_type, status) VALUES (?, ?, ?, ?)
            ON CONFLICT(resource_id) DO UPDATE SET name = excluded.name,
                resource_type = excluded.resource_type, status = excluded.status""";
    private static final String INSERT_REQUIREMENT = """
            INSERT INTO resource_requirement (service_id, resource_id, quantity) VALUES (?, ?, ?)""";
    private static final String INSERT_ALLOCATION = """
            INSERT INTO resource_allocation (appointment_id, resource_id, allocated_at, status)
            VALUES (?, ?, ?, ?)""";
    private static final String SELECT_REQUIRED = """
            SELECT r.resource_id, r.name, r.resource_type, r.status
            FROM resource r JOIN resource_requirement q ON q.resource_id = r.resource_id
            WHERE q.service_id = ? ORDER BY r.resource_id""";
    // Overlap of half-open intervals; back-to-back appointments do not overlap.
    private static final String IS_BOOKED = """
            SELECT EXISTS (SELECT 1 FROM resource_allocation ra
                           JOIN appointment a ON a.appointment_id = ra.appointment_id
                           WHERE ra.resource_id = ? AND a.status <> 'Cancelled'
                             AND a.start_time < ? AND ? < a.end_time)""";

    private static final class ResourceMapper implements DataMapper<Resource> {
        @Override
        public Resource toDomainObject(ResultSet record) throws SQLException {
            return new Resource(record.getInt("resource_id"), record.getString("name"),
                    record.getString("resource_type"), record.getString("status"));
        }

        @Override
        public void toDataRecord(Resource resource, PreparedStatement statement) throws SQLException {
            statement.setInt(1, resource.resourceId());
            statement.setString(2, resource.name());
            statement.setString(3, resource.resourceType());
            statement.setString(4, resource.status());
        }
    }

    private final DataSource dataSource;
    private final DataMapper<Resource> mapper = new ResourceMapper();

    public ResourceRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void saveResource(Resource resource) {
        dataSource.inTransaction(connection ->
                DataMapper.write(connection, UPSERT_RESOURCE, mapper, List.of(resource)));
    }

    public void saveRequirement(int serviceId, int resourceId, int quantity) {
        dataSource.inTransaction(connection -> {
            try (var statement = connection.prepareStatement(INSERT_REQUIREMENT)) {
                statement.setInt(1, serviceId);
                statement.setInt(2, resourceId);
                statement.setInt(3, quantity);
                statement.executeUpdate();
            }
        });
    }

    public List<Resource> findRequiredResources(int serviceId) {
        try (var connection = dataSource.getConnection()) {
            return DataMapper.select(connection, SELECT_REQUIRED, mapper, serviceId);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    public void saveAllocations(int appointmentId, Collection<Resource> resources, LocalDateTime allocatedAt) {
        dataSource.inTransaction(connection -> {
            try (var statement = connection.prepareStatement(INSERT_ALLOCATION)) {
                for (Resource resource : resources) {
                    statement.setInt(1, appointmentId);
                    statement.setInt(2, resource.resourceId());
                    statement.setString(3, DataSource.format(allocatedAt));
                    statement.setString(4, "Allocated");
                    statement.executeUpdate();
                }
            }
        });
    }

    public boolean isBooked(int resourceId, LocalDateTime start, LocalDateTime end) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement(IS_BOOKED)) {
            statement.setInt(1, resourceId);
            statement.setString(2, DataSource.format(end));
            statement.setString(3, DataSource.format(start));
            try (var rows = statement.executeQuery()) {
                return rows.next() && rows.getInt(1) != 0;
            }
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }
}
