package soen342;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;

/** Repository over the patient table (Data Mapper + Identity Field patient_id). */
public final class PatientRepository {
    private static final List<String> HEADER = List.of(
            "Patient ID", "First Name", "Last Name", "Date of Birth", "Telephone", "RAMQ No.");
    private static final String COLUMNS =
            "SELECT patient_id, first_name, last_name, date_of_birth, phone_number, insurance_number FROM patient";
    private static final String UPSERT = """
            INSERT INTO patient (patient_id, first_name, last_name, date_of_birth, phone_number, insurance_number)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT(patient_id) DO UPDATE SET first_name = excluded.first_name,
                last_name = excluded.last_name, date_of_birth = excluded.date_of_birth,
                phone_number = excluded.phone_number, insurance_number = excluded.insurance_number""";

    private static final class PatientMapper implements DataMapper<Patient> {
        @Override
        public Patient toDomainObject(ResultSet record) throws SQLException {
            String dateOfBirth = record.getString("date_of_birth");
            return new Patient(record.getInt("patient_id"), record.getString("first_name"),
                    record.getString("last_name"), dateOfBirth == null ? null : LocalDate.parse(dateOfBirth),
                    record.getString("phone_number"), record.getString("insurance_number"));
        }

        @Override
        public void toDataRecord(Patient patient, PreparedStatement statement) throws SQLException {
            statement.setInt(1, patient.patientId());
            statement.setString(2, patient.firstName());
            statement.setString(3, patient.lastName());
            statement.setString(4, patient.dateOfBirth() == null ? null : patient.dateOfBirth().toString());
            statement.setString(5, patient.phoneNumber());
            statement.setString(6, patient.insuranceNumber());
        }
    }

    private final DataSource dataSource;
    private final DataMapper<Patient> mapper = new PatientMapper();

    public PatientRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public int loadPatients(Path file) throws IOException {
        var rows = Csv.read(file, HEADER);
        var updated = new LinkedHashMap<Integer, Patient>();
        patients().forEach(patient -> updated.put(patient.patientId(), patient));
        for (var row : rows) {
            int id = Csv.id(row.get(0));
            var patient = new Patient(id, Csv.required(row.get(1), "First name"),
                    Csv.required(row.get(2), "Last name"),
                    row.get(3).isEmpty() ? null : LocalDate.parse(row.get(3)),
                    row.get(4), row.get(5));
            Csv.putRecord(updated, id, patient);
        }
        dataSource.inTransaction(connection -> DataMapper.write(connection, UPSERT, mapper, updated.values()));
        return rows.size();
    }

    public List<Patient> patients() {
        try (var connection = dataSource.getConnection()) {
            return List.copyOf(DataMapper.select(connection, COLUMNS + " ORDER BY patient_id", mapper));
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    public Patient identifyPatient(String firstName, String lastName, String insuranceNumber) {
        var matches = patients().stream()
                .filter(patient -> patient.firstName().equalsIgnoreCase(firstName)
                        && patient.lastName().equalsIgnoreCase(lastName))
                .filter(patient -> insuranceNumber.isEmpty()
                        || patient.insuranceNumber().equalsIgnoreCase(insuranceNumber))
                .toList();
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("patient not found");
        }
        if (matches.size() > 1) {
            throw new IllegalArgumentException("more than one patient matches; provide the insurance number");
        }
        return matches.get(0);
    }

    public Patient identifyPatient(int patientId) {
        try (var connection = dataSource.getConnection()) {
            var found = DataMapper.select(connection, COLUMNS + " WHERE patient_id = ?", mapper, patientId);
            if (found.isEmpty()) {
                throw new IllegalArgumentException("patient not found");
            }
            return found.get(0);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    public List<Patient> searchPatient(String insuranceNumber) {
        if (insuranceNumber == null || insuranceNumber.isBlank()) {
            return List.of();
        }
        try (var connection = dataSource.getConnection()) {
            return List.copyOf(DataMapper.select(connection,
                    COLUMNS + " WHERE insurance_number = ? COLLATE NOCASE ORDER BY patient_id",
                    mapper, insuranceNumber.strip()));
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }
}
