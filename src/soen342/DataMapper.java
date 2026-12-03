package soen342;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Data Mapper pattern: moves data between domain objects and database rows so that neither side
 * knows about the other. Implemented as nested classes of the repositories.
 */
public interface DataMapper<T> {
    /** Builds a domain object from the current row of the result set. */
    T toDomainObject(ResultSet record) throws SQLException;

    /** Binds the entity's fields to the statement parameters, in the order the SQL expects. */
    void toDataRecord(T entity, PreparedStatement statement) throws SQLException;

    /** Runs a parameterised query and maps every row. */
    static <T> List<T> select(Connection connection, String sql, DataMapper<T> mapper, Object... parameters)
            throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setObject(i + 1, parameters[i]);
            }
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<T>();
                while (rows.next()) {
                    result.add(mapper.toDomainObject(rows));
                }
                return result;
            }
        }
    }

    /** Runs a parameterised write once per entity. */
    static <T> void write(Connection connection, String sql, DataMapper<T> mapper, Collection<T> entities)
            throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            for (T entity : entities) {
                mapper.toDataRecord(entity, statement);
                statement.executeUpdate();
            }
        }
    }
}
