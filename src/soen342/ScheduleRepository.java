package soen342;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Repository over clinic_location, specialty, healthcare_professional, schedule and the two
 * association tables (Association Table Mapping for professional specialties and locations).
 */
public final class ScheduleRepository {
    private static final String UPSERT_LOCATION = """
            INSERT INTO clinic_location (location_id, name, address) VALUES (?, ?, ?)
            ON CONFLICT(location_id) DO UPDATE SET name = excluded.name, address = excluded.address""";
    private static final String UPSERT_SPECIALTY = """
            INSERT INTO specialty (specialty_id, name) VALUES (?, ?)
            ON CONFLICT(specialty_id) DO UPDATE SET name = excluded.name""";
    private static final String UPSERT_PROFESSIONAL = """
            INSERT INTO healthcare_professional (professional_id, first_name, last_name, professional_information)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(professional_id) DO UPDATE SET first_name = excluded.first_name,
                last_name = excluded.last_name, professional_information = excluded.professional_information""";
    private static final String UPSERT_SCHEDULE = """
            INSERT INTO schedule (schedule_id, professional_id, location_id, start_time, end_time)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT(schedule_id) DO UPDATE SET professional_id = excluded.professional_id,
                location_id = excluded.location_id, start_time = excluded.start_time,
                end_time = excluded.end_time""";
    private static final String LINK_SPECIALTY =
            "INSERT OR IGNORE INTO professional_specialty (professional_id, specialty_id) VALUES (?, ?)";
    private static final String LINK_LOCATION =
            "INSERT OR IGNORE INTO professional_clinic_location (professional_id, location_id) VALUES (?, ?)";

    private static final class LocationMapper implements DataMapper<ClinicLocation> {
        @Override
        public ClinicLocation toDomainObject(ResultSet record) throws SQLException {
            return new ClinicLocation(record.getInt("location_id"), record.getString("name"),
                    record.getString("address"));
        }

        @Override
        public void toDataRecord(ClinicLocation location, PreparedStatement statement) throws SQLException {
            statement.setInt(1, location.locationId());
            statement.setString(2, location.name());
            statement.setString(3, location.address());
        }
    }

    private static final class SpecialtyMapper implements DataMapper<Specialty> {
        @Override
        public Specialty toDomainObject(ResultSet record) throws SQLException {
            return new Specialty(record.getInt("specialty_id"), record.getString("name"));
        }

        @Override
        public void toDataRecord(Specialty specialty, PreparedStatement statement) throws SQLException {
            statement.setInt(1, specialty.specialtyId());
            statement.setString(2, specialty.name());
        }
    }

    /** Maps the professional's own columns; the association sets are filled in by the repository. */
    private static final class ProfessionalMapper implements DataMapper<HealthcareProfessional> {
        private final Map<Integer, Set<Specialty>> specialties;
        private final Map<Integer, Set<ClinicLocation>> locations;

        ProfessionalMapper(Map<Integer, Set<Specialty>> specialties, Map<Integer, Set<ClinicLocation>> locations) {
            this.specialties = specialties;
            this.locations = locations;
        }

        @Override
        public HealthcareProfessional toDomainObject(ResultSet record) throws SQLException {
            int id = record.getInt("professional_id");
            return new HealthcareProfessional(id, record.getString("first_name"),
                    record.getString("last_name"), record.getString("professional_information"),
                    specialties.getOrDefault(id, Set.of()), locations.getOrDefault(id, Set.of()));
        }

        @Override
        public void toDataRecord(HealthcareProfessional professional, PreparedStatement statement)
                throws SQLException {
            statement.setInt(1, professional.professionalId());
            statement.setString(2, professional.firstName());
            statement.setString(3, professional.lastName());
            statement.setString(4, professional.professionalInformation());
        }
    }

    /** Foreign Key Mapping: the location reference is resolved from the already loaded locations. */
    private static final class ScheduleMapper implements DataMapper<Schedule> {
        private final Map<Integer, ClinicLocation> locations;

        ScheduleMapper(Map<Integer, ClinicLocation> locations) {
            this.locations = locations;
        }

        @Override
        public Schedule toDomainObject(ResultSet record) throws SQLException {
            ClinicLocation location = locations.get(record.getInt("location_id"));
            if (location == null) {
                throw new SQLException("Schedule " + record.getInt("schedule_id") + " has an unknown location");
            }
            return new Schedule(record.getInt("schedule_id"), record.getInt("professional_id"), location,
                    DataSource.parseDateTime(record.getString("start_time")),
                    DataSource.parseDateTime(record.getString("end_time")));
        }

        @Override
        public void toDataRecord(Schedule schedule, PreparedStatement statement) throws SQLException {
            statement.setInt(1, schedule.scheduleId());
            statement.setInt(2, schedule.professionalId());
            statement.setInt(3, schedule.location().locationId());
            statement.setString(4, DataSource.format(schedule.startTime()));
            statement.setString(5, DataSource.format(schedule.endTime()));
        }
    }

    private final DataSource dataSource;
    private final DataMapper<ClinicLocation> locationMapper = new LocationMapper();
    private final DataMapper<Specialty> specialtyMapper = new SpecialtyMapper();

    public ScheduleRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void saveLocations(Collection<ClinicLocation> locations) {
        dataSource.inTransaction(connection ->
                DataMapper.write(connection, UPSERT_LOCATION, locationMapper, locations));
    }

    public void saveSchedules(Collection<Schedule> schedules) {
        dataSource.inTransaction(connection ->
                DataMapper.write(connection, UPSERT_SCHEDULE, new ScheduleMapper(Map.of()), schedules));
    }

    public void saveAvailability(Collection<Specialty> specialties,
                                 Collection<HealthcareProfessional> professionals,
                                 Collection<Schedule> schedules) {
        dataSource.inTransaction(connection -> {
            DataMapper.write(connection, UPSERT_SPECIALTY, specialtyMapper, specialties);
            DataMapper.write(connection, UPSERT_PROFESSIONAL, new ProfessionalMapper(Map.of(), Map.of()),
                    professionals);
            try (var specialtyLink = connection.prepareStatement(LINK_SPECIALTY);
                 var locationLink = connection.prepareStatement(LINK_LOCATION)) {
                for (var professional : professionals) {
                    for (var specialty : professional.specialties()) {
                        specialtyLink.setInt(1, professional.professionalId());
                        specialtyLink.setInt(2, specialty.specialtyId());
                        specialtyLink.executeUpdate();
                    }
                    for (var location : professional.locations()) {
                        locationLink.setInt(1, professional.professionalId());
                        locationLink.setInt(2, location.locationId());
                        locationLink.executeUpdate();
                    }
                }
            }
            DataMapper.write(connection, UPSERT_SCHEDULE, new ScheduleMapper(Map.of()), schedules);
        });
    }

    public List<ClinicLocation> findAllLocations() {
        try (var connection = dataSource.getConnection()) {
            return locations(connection);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    public List<Specialty> findAllSpecialties() {
        try (var connection = dataSource.getConnection()) {
            return specialties(connection);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    public List<HealthcareProfessional> findAllProfessionals() {
        try (var connection = dataSource.getConnection()) {
            var specialtiesById = new LinkedHashMap<Integer, Specialty>();
            specialties(connection).forEach(specialty -> specialtiesById.put(specialty.specialtyId(), specialty));
            var locationsById = new LinkedHashMap<Integer, ClinicLocation>();
            locations(connection).forEach(location -> locationsById.put(location.locationId(), location));

            var specialtySets = new LinkedHashMap<Integer, Set<Specialty>>();
            try (var statement = connection.prepareStatement(
                    "SELECT professional_id, specialty_id FROM professional_specialty ORDER BY specialty_id");
                 var rows = statement.executeQuery()) {
                while (rows.next()) {
                    specialtySets.computeIfAbsent(rows.getInt(1), id -> new LinkedHashSet<>())
                            .add(specialtiesById.get(rows.getInt(2)));
                }
            }
            var locationSets = new LinkedHashMap<Integer, Set<ClinicLocation>>();
            try (var statement = connection.prepareStatement(
                    "SELECT professional_id, location_id FROM professional_clinic_location ORDER BY location_id");
                 var rows = statement.executeQuery()) {
                while (rows.next()) {
                    locationSets.computeIfAbsent(rows.getInt(1), id -> new LinkedHashSet<>())
                            .add(locationsById.get(rows.getInt(2)));
                }
            }
            return DataMapper.select(connection,
                    "SELECT professional_id, first_name, last_name, professional_information "
                            + "FROM healthcare_professional ORDER BY professional_id",
                    new ProfessionalMapper(specialtySets, locationSets));
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    public List<Schedule> findAllSchedules() {
        try (var connection = dataSource.getConnection()) {
            var locationsById = new LinkedHashMap<Integer, ClinicLocation>();
            locations(connection).forEach(location -> locationsById.put(location.locationId(), location));
            return DataMapper.select(connection,
                    "SELECT schedule_id, professional_id, location_id, start_time, end_time "
                            + "FROM schedule ORDER BY schedule_id",
                    new ScheduleMapper(locationsById));
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    private List<ClinicLocation> locations(Connection connection) throws SQLException {
        return DataMapper.select(connection,
                "SELECT location_id, name, address FROM clinic_location ORDER BY location_id", locationMapper);
    }

    private List<Specialty> specialties(Connection connection) throws SQLException {
        return DataMapper.select(connection,
                "SELECT specialty_id, name FROM specialty ORDER BY specialty_id", specialtyMapper);
    }
}
