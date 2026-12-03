package soen342;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Repository over the referral table. Foreign Key Mapping: patient, professionals and specialty are resolved by id. */
public final class ReferralRepository {
    private static final String SELECT = """
            SELECT referral_id, patient_id, referring_professional_id, requested_professional_id,
                   requested_specialty_id, clinical_reason, priority, status, referral_type
            FROM referral""";
    private static final String UPSERT = """
            INSERT INTO referral (referral_id, patient_id, referring_professional_id, requested_professional_id,
                requested_specialty_id, clinical_reason, priority, status, referral_type)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(referral_id) DO UPDATE SET patient_id = excluded.patient_id,
                referring_professional_id = excluded.referring_professional_id,
                requested_professional_id = excluded.requested_professional_id,
                requested_specialty_id = excluded.requested_specialty_id,
                clinical_reason = excluded.clinical_reason, priority = excluded.priority,
                status = excluded.status, referral_type = excluded.referral_type""";

    private static final class ReferralMapper implements DataMapper<Referral> {
        private final PatientRepository patients;
        private final Map<Integer, HealthcareProfessional> professionals;
        private final Map<Integer, Specialty> specialties;

        ReferralMapper(PatientRepository patients, Map<Integer, HealthcareProfessional> professionals,
                       Map<Integer, Specialty> specialties) {
            this.patients = patients;
            this.professionals = professionals;
            this.specialties = specialties;
        }

        @Override
        public Referral toDomainObject(ResultSet record) throws SQLException {
            int id = record.getInt("referral_id");
            Patient patient = patients.identifyPatient(record.getInt("patient_id"));
            HealthcareProfessional referring = professionals.get(record.getInt("referring_professional_id"));
            int requestedProfessionalId = record.getInt("requested_professional_id");
            HealthcareProfessional requested = record.wasNull() ? null : professionals.get(requestedProfessionalId);
            int specialtyId = record.getInt("requested_specialty_id");
            Specialty specialty = record.wasNull() ? null : specialties.get(specialtyId);
            if (referring == null) {
                throw new SQLException("Referral " + id + " refers to missing data");
            }
            return new Referral(id, patient, referring, specialty, requested, record.getString("clinical_reason"),
                    record.getString("priority"), record.getString("status"), record.getString("referral_type"));
        }

        @Override
        public void toDataRecord(Referral referral, PreparedStatement statement) throws SQLException {
            statement.setInt(1, referral.referralId());
            statement.setInt(2, referral.patient().patientId());
            statement.setInt(3, referral.referringProfessional().professionalId());
            if (referral.requestedProfessional() == null) {
                statement.setNull(4, Types.INTEGER);
            } else {
                statement.setInt(4, referral.requestedProfessional().professionalId());
            }
            if (referral.requestedSpecialty() == null) {
                statement.setNull(5, Types.INTEGER);
            } else {
                statement.setInt(5, referral.requestedSpecialty().specialtyId());
            }
            statement.setString(6, referral.clinicalReason());
            statement.setString(7, referral.priority());
            statement.setString(8, referral.status());
            statement.setString(9, referral.referralType());
        }
    }

    private final DataSource dataSource;
    private final PatientRepository patients;
    private final ScheduleRepository schedules;

    public ReferralRepository(DataSource dataSource, PatientRepository patients, ScheduleRepository schedules) {
        this.dataSource = dataSource;
        this.patients = patients;
        this.schedules = schedules;
    }

    public void save(Referral referral) {
        dataSource.inTransaction(connection ->
                DataMapper.write(connection, UPSERT, new ReferralMapper(patients, Map.of(), Map.of()),
                        List.of(referral)));
    }

    public Referral findById(int referralId) {
        var found = query(" WHERE referral_id = ?", referralId);
        return found.isEmpty() ? null : found.get(0);
    }

    public List<Referral> findAll() {
        return query("");
    }

    public boolean existsWithType(String referralType) {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("SELECT 1 FROM referral WHERE referral_type = ? LIMIT 1")) {
            statement.setString(1, referralType);
            try (var rows = statement.executeQuery()) {
                return rows.next();
            }
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    private List<Referral> query(String where, Object... parameters) {
        var professionalsById = new LinkedHashMap<Integer, HealthcareProfessional>();
        schedules.findAllProfessionals().forEach(p -> professionalsById.put(p.professionalId(), p));
        var specialtiesById = new LinkedHashMap<Integer, Specialty>();
        schedules.findAllSpecialties().forEach(s -> specialtiesById.put(s.specialtyId(), s));
        var mapper = new ReferralMapper(patients, professionalsById, specialtiesById);
        try (var connection = dataSource.getConnection()) {
            return DataMapper.select(connection, SELECT + where + " ORDER BY referral_id", mapper, parameters);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }
}
