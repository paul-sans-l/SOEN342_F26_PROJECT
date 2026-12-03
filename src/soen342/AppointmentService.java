package soen342;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AppointmentService {
    private static final List<String> SERVICE_HEADER =
            List.of("Service ID", "Name", "Description", "Requires Resources");

    private static final String CANCELLED = "Cancelled";

    private final Clock clock;
    private final AppointmentRepository appointmentRepository;
    private final MedicalServiceRepository serviceRepository;
    private final ResourceService resourceService;
    private final List<Appointment> appointments = new ArrayList<>();
    private Map<Integer, MedicalService> services = new LinkedHashMap<>();

    public AppointmentService(Clock clock, AppointmentRepository appointmentRepository,
                              MedicalServiceRepository serviceRepository, ResourceService resourceService) {
        this.clock = clock;
        this.resourceService = resourceService;
        this.appointmentRepository = appointmentRepository;
        this.serviceRepository = serviceRepository;
        serviceRepository.findAll().forEach(service -> services.put(service.serviceId(), service));
        appointments.addAll(appointmentRepository.findAll());
    }

    public int loadMedicalServices(Path file) throws IOException {
        var rows = Csv.read(file, SERVICE_HEADER);
        var updated = new LinkedHashMap<>(services);
        for (var row : rows) {
            int id = Csv.id(row.get(0));
            String requiresResources = row.get(3);
            if (!requiresResources.equalsIgnoreCase("true")
                    && !requiresResources.equalsIgnoreCase("false")) {
                throw new IllegalArgumentException("Requires Resources must be true or false");
            }
            Csv.putRecord(updated, id, new MedicalService(id, Csv.required(row.get(1), "Service name"),
                    row.get(2), Boolean.parseBoolean(requiresResources)));
        }
        serviceRepository.saveAll(updated.values());
        services = updated;
        return rows.size();
    }

    public List<MedicalService> medicalServices() {
        return List.copyOf(services.values());
    }

    public List<Appointment> allAppointments() {
        return List.copyOf(appointments);
    }

    public List<Appointment> appointmentsForPatient(int patientId) {
        return appointments.stream()
                .filter(appointment -> appointment.patient().patientId() == patientId)
                .sorted(Comparator.comparing(Appointment::startTime))
                .toList();
    }

    public boolean isAvailable(Schedule schedule) {
        return appointments.stream().noneMatch(appointment ->
                !CANCELLED.equals(appointment.status())
                        && appointment.professional().professionalId() == schedule.professionalId()
                        && schedule.overlaps(appointment.startTime(), appointment.endTime()));
    }

    public Appointment createAppointment(Patient patient, Schedule schedule,
                                         HealthcareProfessional professional, int serviceId) {
        return createAppointment(patient, schedule, professional, serviceId, null);
    }

    public Appointment createAppointment(Patient patient, Schedule schedule,
                                         HealthcareProfessional professional, int serviceId, Referral referral) {
        if (schedule.startTime().isBefore(LocalDateTime.now(clock)) || !isAvailable(schedule)) {
            throw new IllegalArgumentException("date not available");
        }
        MedicalService service = services.get(serviceId);
        if (service == null) {
            throw new IllegalArgumentException("medical service not found");
        }

        int nextId = appointments.stream().mapToInt(Appointment::appointmentId).max().orElse(0) + 1;
        var request = new AppointmentRequest(nextId, LocalDateTime.now(clock), "Approved", patient);
        var appointment = new Appointment(nextId, schedule.startTime(), schedule.endTime(), "Confirmed",
                patient, professional, schedule.location(), service, request, referral);
        validateAppointment(appointment, schedule);
        List<Resource> required = resourceService.checkRequiredResources(
                serviceId, appointment.startTime(), appointment.endTime());
        if (service.requiresResources() && required.isEmpty()) {
            throw new IllegalArgumentException("required resource unavailable");
        }
        appointmentRepository.save(appointment);
        resourceService.allocate(appointment.appointmentId(), required);
        appointments.add(appointment);
        return appointment;
    }

    /**
     * Rule 4: a booked appointment lies within the availability period of the professional's schedule.
     * Rule 5: a professional is never double booked (cancelled appointments do not count).
     */
    public void validateAppointment(Appointment candidate, Schedule schedule) {
        if (schedule.professionalId() != candidate.professional().professionalId()
                || candidate.startTime().isBefore(schedule.startTime())
                || candidate.endTime().isAfter(schedule.endTime())) {
            throw new IllegalArgumentException("appointment is outside the professional's availability");
        }
        boolean doubleBooked = appointments.stream().anyMatch(existing ->
                existing.professional().professionalId() == candidate.professional().professionalId()
                        && !CANCELLED.equals(existing.status())
                        && existing.appointmentId() != candidate.appointmentId()
                        && existing.startTime().isBefore(candidate.endTime())
                        && candidate.startTime().isBefore(existing.endTime()));
        if (doubleBooked) {
            throw new IllegalArgumentException("the professional is already booked at that time");
        }
    }
}
