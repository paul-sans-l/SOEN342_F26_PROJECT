package soen342;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Data Source pattern: the only class that knows the JDBC URL. Hands out SQLite connections with
 * foreign keys enabled and creates the schema the first time a connection is requested.
 */
public final class DataSource {
    /** One ISO-8601 format for every stored timestamp so that SQL string comparison orders correctly. */
    static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    /** A unit of database work run on one connection. */
    @FunctionalInterface
    interface Work {
        void run(Connection connection) throws SQLException;
    }

    private final Path databaseFile;
    private final Path schemaFile;
    private boolean initialized;

    public DataSource(Path databaseFile, Path schemaFile) {
        this.databaseFile = databaseFile;
        this.schemaFile = schemaFile;
    }

    public static DataSource defaultSource() {
        return new DataSource(Path.of("data", "clinic.db"), Path.of("db", "schema.sql"));
    }

    public synchronized Connection getConnection() throws SQLException {
        if (!initialized) {
            createDatabaseDirectory();
        }
        var connection = DriverManager.getConnection("jdbc:sqlite:" + databaseFile);
        try {
            try (var statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
            }
            if (!initialized) {
                applySchema(connection);
                initialized = true;
            }
            return connection;
        } catch (SQLException | RuntimeException e) {
            connection.close();
            throw e;
        }
    }

    static String format(LocalDateTime value) {
        return value.format(DATE_TIME);
    }

    static LocalDateTime parseDateTime(String value) {
        return LocalDateTime.parse(value, DATE_TIME);
    }

    /** Runs the work in one transaction; SQL failures are rethrown unchecked after rollback. */
    void inTransaction(Work work) {
        try (var connection = getConnection()) {
            connection.setAutoCommit(false);
            try {
                work.run(connection);
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw failure(e);
        }
    }

    static IllegalStateException failure(SQLException e) {
        return new IllegalStateException("Database error: " + e.getMessage(), e);
    }

    private void createDatabaseDirectory() throws SQLException {
        var parent = databaseFile.toAbsolutePath().getParent();
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (IOException e) {
            throw new SQLException("Cannot create directory for " + databaseFile, e);
        }
    }

    private void applySchema(Connection connection) throws SQLException {
        String script;
        try {
            script = Files.readString(schemaFile);
        } catch (IOException e) {
            throw new SQLException("Cannot read schema " + schemaFile, e);
        }
        connection.setAutoCommit(false);
        try (var statement = connection.createStatement()) {
            for (var sql : script.split(";")) {
                if (!sql.isBlank()) {
                    statement.execute(sql);
                }
            }
            connection.commit();
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }
}
