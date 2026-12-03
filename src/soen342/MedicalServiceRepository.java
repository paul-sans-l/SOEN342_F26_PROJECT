package soen342;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;

/**
 * Repository over the medical_service table. requiresResources is derived on read from
 * resource_requirement, as the data model has no such column.
 */
public final class MedicalServiceRepository {
    private static final String SELECT = """
            SELECT service_id, name, description,
                   EXISTS (SELECT 1 FROM resource_requirement r WHERE r.service_id = medical_service.service_id)
                       AS requires_resources
            FROM medical_service""";
    private static final String UPSERT = """
            INSERT INTO medical_service (service_id, name, description) VALUES (?, ?, ?)
            ON CONFLICT(service_id) DO UPDATE SET name = excluded.name, description = excluded.description""";

    private static final class ServiceMapper implements DataMapper<MedicalService> {
        @Override
        public MedicalService toDomainObject(ResultSet record) throws SQLException {
            return new MedicalService(record.getInt("service_id"), record.getString("name"),
                    record.getString("description"), record.getInt("requires_resources") != 0);
        }

        @Override
        public void toDataRecord(MedicalService service, PreparedStatement statement) throws SQLException {
            statement.setInt(1, service.serviceId());
            statement.setString(2, service.name());
            statement.setString(3, service.description());
        }
    }

    private final DataSource dataSource;
    private final DataMapper<MedicalService> mapper = new ServiceMapper();

    public MedicalServiceRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void saveAll(Collection<MedicalService> services) {
        dataSource.inTransaction(connection -> DataMapper.write(connection, UPSERT, mapper, services));
    }

    public List<MedicalService> findAll() {
        try (var connection = dataSource.getConnection()) {
            return DataMapper.select(connection, SELECT + " ORDER BY service_id", mapper);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    public MedicalService findById(int serviceId) {
        try (var connection = dataSource.getConnection()) {
            var found = DataMapper.select(connection, SELECT + " WHERE service_id = ?", mapper, serviceId);
            return found.isEmpty() ? null : found.get(0);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }
}
