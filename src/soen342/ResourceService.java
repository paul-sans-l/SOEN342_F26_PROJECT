package soen342;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** Rule 6: no resource may be double booked. */
public final class ResourceService {
    private final Clock clock;
    private final ResourceRepository repository;

    public ResourceService(Clock clock, ResourceRepository repository) {
        this.clock = clock;
        this.repository = repository;
    }

    /** Returns the resources the service requires, all free during the interval, or throws. */
    public List<Resource> checkRequiredResources(int serviceId, LocalDateTime startTime, LocalDateTime endTime) {
        List<Resource> required = repository.findRequiredResources(serviceId);
        for (Resource resource : required) {
            if (repository.isBooked(resource.resourceId(), startTime, endTime)) {
                throw new IllegalArgumentException("required resource unavailable");
            }
        }
        return required;
    }

    public void allocate(int appointmentId, List<Resource> resources) {
        if (!resources.isEmpty()) {
            repository.saveAllocations(appointmentId, resources, LocalDateTime.now(clock));
        }
    }
}
