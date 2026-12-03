package soen342;

import java.time.LocalDateTime;

public record ResourceAllocation(
        int allocationId, Resource resource, int appointmentId, LocalDateTime allocatedAt, String status) {}
