package soen342;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Repository over appointment_request and appointment. Foreign Key Mapping: the patient,
 * professional, location and service references are resolved by id through the other repositories.
 */
public final class AppointmentRepository {
    private static final String UPSERT_REQUEST = """
            INSERT INTO appointment_request (request_id, patient_id, staff_id, requested_at, status)
            VALUES (?, ?, NULL, ?, ?)
            ON CONFLICT(request_id) DO UPDATE SET patient_id = excluded.patient_id,
                requested_at = excluded.requested_at, status = excluded.status""";
    private static final String UPSERT_APPOINTMENT = """
            INSERT INTO appointment (appointment_id, request_id, offer_id, referral_id, patient_id,
                professional_id, service_id, start_time, end_time, status)
            VALUES (?, ?, NULL, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(appointment_id) DO UPDATE SET request_id = excluded.request_id,
                referral_id = excluded.referral_id,
                patient_id = excluded.patient_id, professional_id = excluded.professional_id,
                service_id = excluded.service_id, start_time = excluded.start_time,
                end_time = excluded.end_time, status = excluded.status""";
    // The appointment table has no location column: take it from the professional's schedule row
    // whose interval contains the appointment.
    private static final String SELECT = """
            SELECT a.appointment_id, a.request_id, a.referral_id, a.patient_id, a.professional_id, a.service_id,
                   a.start_time, a.end_time, a.status, r.requested_at, r.status AS request_status,
                   (SELECT s.location_id FROM schedule s
                     WHERE s.professional_id = a.professional_id
                       AND s.start_time <= a.start_time AND a.end_time <= s.end_time
                     ORDER BY s.schedule_id LIMIT 1) AS location_id
            FROM appointment a JOIN appointment_request r ON r.request_id = a.request_id""";

    private static final String ORDER_BY_START = " ORDER BY a.start_time, a.appointment_id";

    private static final class AppointmentMapper implements DataMapper<Appointment> {
        private final PatientRepository patients;
        private final MedicalServiceRepository services;
        private final ReferralRepository referrals;
        private final Map<Integer, HealthcareProfessional> professionals;
        private final Map<Integer, ClinicLocation> locations;

        AppointmentMapper(PatientRepository patients, MedicalServiceRepository services,
                          ReferralRepository referrals, Map<Integer, HealthcareProfessional> professionals,
                          Map<Integer, ClinicLocation> locations) {
            this.patients = patients;
            this.services = services;
            this.referrals = referrals;
            this.professionals = professionals;
            this.locations = locations;
        }

        @Override
        public Appointment toDomainObject(ResultSet record) throws SQLException {
            int id = record.getInt("appointment_id");
            Patient patient = patients.identifyPatient(record.getInt("patient_id"));
            HealthcareProfessional professional = professionals.get(record.getInt("professional_id"));
            ClinicLocation location = locations.get(record.getInt("location_id"));
            MedicalService service = services.findById(record.getInt("service_id"));
            if (professional == null || location == null || service == null) {
                throw new SQLException("Appointment " + id + " refers to missing data");
            }
            var request = new AppointmentRequest(record.getInt("request_id"),
                    DataSource.parseDateTime(record.getString("requested_at")),
                    record.getString("request_status"), patient);
            int referralId = record.getInt("referral_id");
            Referral referral = record.wasNull() ? null : referrals.findById(referralId);
            return new Appointment(id, DataSource.parseDateTime(record.getString("start_time")),
                    DataSource.parseDateTime(record.getString("end_time")), record.getString("status"),
                    patient, professional, location, service, request, referral);
        }

        @Override
        public void toDataRecord(Appointment appointment, PreparedStatement statement) throws SQLException {
            statement.setInt(1, appointment.appointmentId());
            statement.setInt(2, appointment.request().requestId());
            if (appointment.referral() == null) {
                statement.setNull(3, Types.INTEGER);
            } else {
                statement.setInt(3, appointment.referral().referralId());
            }
            statement.setInt(4, appointment.patient().patientId());
            statement.setInt(5, appointment.professional().professionalId());
            statement.setInt(6, appointment.medicalService().serviceId());
            statement.setString(7, DataSource.format(appointment.startTime()));
            statement.setString(8, DataSource.format(appointment.endTime()));
            statement.setString(9, appointment.status());
        }
    }

    private final DataSource dataSource;
    private final PatientRepository patients;
    private final ScheduleRepository schedules;
    private final MedicalServiceRepository services;
    private final ReferralRepository referrals;

    public AppointmentRepository(DataSource dataSource, PatientRepository patients,
                                 ScheduleRepository schedules, MedicalServiceRepository services,
                                 ReferralRepository referrals) {
        this.referrals = referrals;
        this.dataSource = dataSource;
        this.patients = patients;
        this.schedules = schedules;
        this.services = services;
    }

    /** Stores the request, then the appointment that references it, in one transaction. */
    public void save(Appointment appointment) {
        dataSource.inTransaction(connection -> {
            var mapper = new AppointmentMapper(patients, services, referrals, Map.of(), Map.of());
            try (var statement = connection.prepareStatement(UPSERT_REQUEST)) {
                var request = appointment.request();
                statement.setInt(1, request.requestId());
                statement.setInt(2, request.patient().patientId());
                statement.setString(3, DataSource.format(request.requestedAt()));
                statement.setString(4, request.status());
                statement.executeUpdate();
            }
            try (var statement = connection.prepareStatement(UPSERT_APPOINTMENT)) {
                mapper.toDataRecord(appointment, statement);
                statement.executeUpdate();
            }
        });
    }

    public Appointment findById(int appointmentId) {
        var found = query(" WHERE a.appointment_id = ?", appointmentId);
        return found.isEmpty() ? null : found.get(0);
    }

    public List<Appointment> findAll() {
        return query("");
    }

    public List<Appointment> findByPatient(int patientId) {
        return query(" WHERE a.patient_id = ?", patientId);
    }

    /**
     * Non-cancelled appointments starting on or after the start date (00:00) for the selected professional,
     * patient or referral type, ordered by start time.
     */
    public List<Appointment> findMatchingAppointments(AppointmentExportCriteria criteria) {
        String from = DataSource.format(criteria.startDate().atStartOfDay());
        String where = " WHERE a.status <> 'Cancelled' AND a.start_time >= ?";
        switch (criteria.selectionType()) {
            case AppointmentExportCriteria.PROFESSIONAL -> {
                return queryOrdered(where + " AND a.professional_id = ?", ORDER_BY_START, from, criteria.selectionId());
            }
            case AppointmentExportCriteria.PATIENT -> {
                return queryOrdered(where + " AND a.patient_id = ?", ORDER_BY_START, from, criteria.selectionId());
            }
            default -> {
                return queryOrdered(where + " AND a.referral_id IN (SELECT referral_id FROM referral"
                        + " WHERE referral_type = ?)", ORDER_BY_START, from, criteria.referralType());
            }
        }
    }

    private List<Appointment> query(String where, Object... parameters) {
        return queryOrdered(where, " ORDER BY a.appointment_id", parameters);
    }

    private List<Appointment> queryOrdered(String where, String orderBy, Object... parameters) {
        var professionalsById = new LinkedHashMap<Integer, HealthcareProfessional>();
        schedules.findAllProfessionals().forEach(p -> professionalsById.put(p.professionalId(), p));
        var locationsById = new LinkedHashMap<Integer, ClinicLocation>();
        schedules.findAllLocations().forEach(l -> locationsById.put(l.locationId(), l));
        var mapper = new AppointmentMapper(patients, services, referrals, professionalsById, locationsById);
        try (var connection = dataSource.getConnection()) {
            return DataMapper.select(connection, SELECT + where + orderBy, mapper, parameters);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }
}
