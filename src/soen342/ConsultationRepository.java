package soen342;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** Repository over the consultation and clinical_record tables (Data Mapper, Identity Field). */
public final class ConsultationRepository {
    private static final String UPSERT_CONSULTATION = """
            INSERT INTO consultation (consultation_id, appointment_id, professional_id, patient_id, consultation_date)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT(consultation_id) DO UPDATE SET consultation_date = excluded.consultation_date""";
    private static final String SELECT_CONSULTATION = """
            SELECT consultation_id, appointment_id, consultation_date FROM consultation""";
    private static final String UPSERT_RECORD = """
            INSERT INTO clinical_record (clinical_record_id, consultation_id, observations, diagnosis,
                treatment_recommendations, follow_up_requirements, additional_notes)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(clinical_record_id) DO UPDATE SET observations = excluded.observations,
                diagnosis = excluded.diagnosis, treatment_recommendations = excluded.treatment_recommendations,
                follow_up_requirements = excluded.follow_up_requirements,
                additional_notes = excluded.additional_notes""";
    private static final String SELECT_RECORD = """
            SELECT clinical_record_id, consultation_id, observations, diagnosis, treatment_recommendations,
                   follow_up_requirements, additional_notes FROM clinical_record""";

    private static final class RecordMapper implements DataMapper<ClinicalRecord> {
        @Override
        public ClinicalRecord toDomainObject(ResultSet row) throws SQLException {
            return new ClinicalRecord(row.getInt("clinical_record_id"), row.getInt("consultation_id"),
                    row.getString("observations"), row.getString("diagnosis"),
                    row.getString("treatment_recommendations"), row.getString("follow_up_requirements"),
                    row.getString("additional_notes"));
        }

        @Override
        public void toDataRecord(ClinicalRecord record, PreparedStatement statement) throws SQLException {
            statement.setInt(1, record.clinicalRecordId());
            statement.setInt(2, record.consultationId());
            statement.setString(3, record.observations());
            statement.setString(4, record.diagnosis());
            statement.setString(5, record.treatmentRecommendations());
            statement.setString(6, record.followUpRequirements());
            statement.setString(7, record.additionalNotes());
        }
    }

    private final DataSource dataSource;

    public ConsultationRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void saveConsultation(Consultation consultation) {
        dataSource.inTransaction(connection -> {
            try (var statement = connection.prepareStatement(UPSERT_CONSULTATION)) {
                statement.setInt(1, consultation.consultationId());
                statement.setInt(2, consultation.appointment().appointmentId());
                statement.setInt(3, consultation.appointment().professional().professionalId());
                statement.setInt(4, consultation.appointment().patient().patientId());
                statement.setString(5, DataSource.format(consultation.consultationDate()));
                statement.executeUpdate();
            }
        });
    }

    public void saveClinicalRecord(ClinicalRecord record) {
        dataSource.inTransaction(connection ->
                DataMapper.write(connection, UPSERT_RECORD, new RecordMapper(), List.of(record)));
    }

    public ClinicalRecord findClinicalRecordByConsultation(int consultationId) {
        try (var connection = dataSource.getConnection()) {
            var found = DataMapper.select(connection, SELECT_RECORD + " WHERE consultation_id = ?",
                    new RecordMapper(), consultationId);
            return found.isEmpty() ? null : found.get(0);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    /** The consultation stored for the appointment, or null; the caller supplies the appointment it belongs to. */
    public Consultation findConsultationByAppointment(Appointment appointment) {
        var mapper = new DataMapper<Consultation>() {
            @Override
            public Consultation toDomainObject(ResultSet row) throws SQLException {
                return new Consultation(row.getInt("consultation_id"), appointment,
                        DataSource.parseDateTime(row.getString("consultation_date")));
            }

            @Override
            public void toDataRecord(Consultation entity, PreparedStatement statement) {
                throw new UnsupportedOperationException("use saveConsultation");
            }
        };
        try (var connection = dataSource.getConnection()) {
            var found = DataMapper.select(connection, SELECT_CONSULTATION + " WHERE appointment_id = ?",
                    mapper, appointment.appointmentId());
            return found.isEmpty() ? null : found.get(0);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    public int nextConsultationId() {
        return nextId("consultation", "consultation_id");
    }

    public int nextClinicalRecordId() {
        return nextId("clinical_record", "clinical_record_id");
    }

    private int nextId(String table, String column) {
        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT COALESCE(MAX(" + column + "), 0) + 1 FROM " + table)) {
            rows.next();
            return rows.getInt(1);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }
}
