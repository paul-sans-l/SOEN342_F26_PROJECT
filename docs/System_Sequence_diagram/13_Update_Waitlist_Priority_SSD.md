# Update Waiting List Priority

The use case "Update Waiting List Priority" (extends Manage Waiting List) had no SSD. It is added so that all use cases are covered. Required by the Iteration III guidelines (Deliverables): "Make sure previous all previous diagrams are correct and up-to-date, especially: SSDs, operation contracts, and relevant interaction diagrams."

```mermaid
sequenceDiagram
    actor Staff as Administrative Staff
    participant System

    Staff->>System: updateWaitlistPriority(waitlistEntryId, priority)

    alt Waitlist entry not found
        System-->>Staff: error: waitlist entry not found
    else Priority not valid
        System-->>Staff: error: invalid priority
    else Priority updated
        System-->>Staff: priority updated (waitlistEntryId, priority)
    end
```
