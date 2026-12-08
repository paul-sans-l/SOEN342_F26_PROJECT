# Book Appointment (Iteration III)

This version extends the [Iteration II version](./1_Book_Appointment_SSD.md). Only the changes listed below differ; everything else is carried over unchanged.

## Changes from Iteration II

- `referralId` (optional) added to `requestAppointment`, with the errors "referral not found" and "referral does not belong to this patient". Required by the Iteration III guidelines (iCal Integration): "An administrative staff may select either a professional, a patient, or a type of referral and export the matching appointments." An appointment records its referral so that it can be selected by referral type.
- Error "appointment is outside the professional's availability" added. Required by the Iteration III guidelines (Formal Specifications): "A booked appointment must be within the availability period of the professional's schedule."
- Error "the professional is already booked at that time" added. Required by the Iteration III guidelines (Formal Specifications): "A professional may not be double booked."
- Error "required resource unavailable" now also covers a resource already booked at that time. Required by the Iteration III guidelines (Formal Specifications): "No resources may be double booked."
- SSD re-checked against the code and the class diagram. Required by the Iteration III guidelines (Deliverables): "Make sure previous all previous diagrams are correct and up-to-date, especially: SSDs, operation contracts, and relevant interaction diagrams."

```mermaid
sequenceDiagram
    actor PatientOrStaff as Patient or Staff
    participant System

    PatientOrStaff->>System: identification(firstName, lastName, insuranceNumber)
    System-->>PatientOrStaff: successful identification (patientId)
    PatientOrStaff->>System: searchAvailability(specialtyId, startDate, endDate)

    alt Dates available
        System-->>PatientOrStaff: available dates (scheduleId, startTime, endTime, professional's firstName, lastName)
        Note over PatientOrStaff,System: referralId may be empty (an appointment has zero or one referral).
        PatientOrStaff->>System: requestAppointment(scheduleId, serviceId, referralId)

        alt Appointment available and required resources available
            System-->>PatientOrStaff: confirmed (appointmentId, startTime, endTime, status = "Confirmed")
        else Referral not found
            System-->>PatientOrStaff: error: referral not found
        else Referral belongs to another patient
            System-->>PatientOrStaff: error: referral does not belong to this patient
        else Date no longer available
            System-->>PatientOrStaff: date not available
        else Appointment outside the schedule
            System-->>PatientOrStaff: error: appointment is outside the professional's availability
        else Professional already booked
            System-->>PatientOrStaff: error: the professional is already booked at that time
        else Required resource unavailable or already booked
            System-->>PatientOrStaff: error: required resource unavailable
        end
    else No date available
        System-->>PatientOrStaff: no date available

        opt Patient joins the waiting list
            PatientOrStaff->>System: joinWaitingList(specialtyId, startDate, endDate)
            System-->>PatientOrStaff: waitlist entry created (waitlistEntryId, priority, status = "Waiting")
        end
    end
```
