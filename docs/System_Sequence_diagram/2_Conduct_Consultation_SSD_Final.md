# Conduct Consultation (Iteration III)

This version extends the [Iteration II version](./2_Conduct_Consultation_SSD.md). Only the changes listed below differ; everything else is carried over unchanged.

## Changes from Iteration II

- Prescription and medication operations (`createPrescription()`, `addMedication(medicationId)`) removed from the SSD. Required by the Iteration III guidelines (External Systems) ("the Board of Directors decided to exclude payments and prescription tracking from this implementation ... the users are advised to use “additional notes” ... when closing and finalizing the appointment").
- `endConsultation()` became `endConsultation(additionalNotes)` so the free-text "additional notes" are supplied when closing the appointment. Required by the Iteration III guidelines (External Systems) ("the Board of Directors decided to exclude payments and prescription tracking from this implementation ... the users are advised to use “additional notes” ... when closing and finalizing the appointment").

```mermaid
sequenceDiagram
    actor HP as Healthcare Professional
    participant System

    HP->>System: startConsultation(appointmentId)
    System-->>HP: consultation started (consultationId, consultationDate, patient.firstName, patient.lastName, patient.dateOfBirth)

    HP->>System: recordClinicalInformation(observations, diagnosis, treatmentRecommendations, followUpRequirements)
    System-->>HP: clinical record saved (clinicalRecordId)

    opt Follow-up is needed
        HP->>System: requestFollowUpAppointment(startTime, endTime)
        System-->>HP: follow-up appointment created (appointmentId, startTime, endTime, status = "Confirmed")
    end

    Note over HP,System: additionalNotes is a free-text field for any additional details when closing the appointment
    HP->>System: endConsultation(additionalNotes)
    System-->>HP: consultation completed (consultationId, appointment status = "Completed")
```
