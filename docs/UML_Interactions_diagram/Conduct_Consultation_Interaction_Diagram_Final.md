# UML Interaction Diagram: Conduct Consultation (Iteration III)

This version extends the [Iteration II version](./Conduct_Consultation_Interaction_Diagram.md). Only the changes listed below differ; everything else is carried over unchanged.

## Changes from Iteration II

- Prescription and Medication participants and messages removed. Required by the Iteration III guidelines (External Systems) ("the Board of Directors decided to exclude payments and prescription tracking from this implementation ... the users are advised to use “additional notes” ... when closing and finalizing the appointment").
- Additional notes are stored on the clinical record at `endConsultation(additionalNotes)`. Required by the Iteration III guidelines (External Systems) ("the Board of Directors decided to exclude payments and prescription tracking from this implementation ... the users are advised to use “additional notes” ... when closing and finalizing the appointment").

This design-level sequence diagram realizes the **Conduct Consultation** system operations defined by the [Conduct Consultation SSD](../System_Sequence_diagram/2_Conduct_Consultation_SSD_Final.md) and the [operation contracts](../System_operations_contracts/Contracts_System_Operations_Final.md). `ConsultationInterface` is the boundary object and `ConsultationController` coordinates the interaction. All remaining participants are concepts from the UML domain model.

```mermaid
sequenceDiagram
    actor HCP as Healthcare Professional
    participant UI as consultationUI:ConsultationInterface
    participant Controller as consultationController:ConsultationController
    participant Appointment as appointment:Appointment
    participant Consultation as consultation:Consultation
    participant Record as clinicalRecord:ClinicalRecord
    participant Schedule as schedule:Schedule
    participant Request as followUpRequest:AppointmentRequest
    participant FollowUp as followUpAppointment:Appointment

    HCP->>UI: startConsultation(appointmentId)
    UI->>Controller: startConsultation(appointmentId, HCP)
    Controller->>Appointment: verifyAssignedProfessionalAndStatus(HCP)
    Appointment-->>Controller: Patient and status

    alt Healthcare Professional is not assigned
        Controller-->>UI: access denied
        UI-->>HCP: access denied
    else Appointment status is not Arrived
        Controller-->>UI: patient has not arrived
        UI-->>HCP: patient has not arrived
    else Appointment is valid
        Controller->>Consultation: create(Appointment, HCP, Patient, consultationDate)
        Consultation-->>Controller: consultationId
        Controller-->>UI: consultation started
        UI-->>HCP: consultationId and Patient information

        HCP->>UI: recordClinicalInformation(details)
        UI->>Controller: recordClinicalInformation(details)
        Controller->>Record: create(details)
        Controller->>Consultation: associateClinicalRecord(Record)
        Controller-->>UI: clinical record saved
        UI-->>HCP: clinicalRecordId

        opt Follow-up appointment is needed
            HCP->>UI: requestFollowUpAppointment(startTime, endTime)
            UI->>Controller: requestFollowUpAppointment(startTime, endTime)
            Controller->>Schedule: checkAvailability(startTime, endTime)
            Schedule-->>Controller: availability result
            alt Healthcare Professional is available
                Controller->>Request: create(Patient, requestedAt, Approved)
                Controller->>FollowUp: create(startTime, endTime, Confirmed, Patient, HCP)
                Controller->>Request: associateAppointment(FollowUp)
                Controller-->>UI: follow-up appointment created
                UI-->>HCP: appointmentId, time, and Confirmed status
            else Healthcare Professional is unavailable
                Controller-->>UI: professional not available
                UI-->>HCP: professional not available at requested time
            end
        end

        HCP->>UI: endConsultation(additionalNotes)
        UI->>Controller: endConsultation(additionalNotes)
        Controller->>Consultation: verifyClinicalRecord()
        Controller->>Record: setAdditionalNotes(additionalNotes)
        Controller->>Appointment: setStatus(Completed)
        Controller-->>UI: consultation completed
        UI-->>HCP: consultationId and Completed status
    end
```

## Traceability

| System operation | Design realization | Domain-model support |
|---|---|---|
| `startConsultation(appointmentId)` | The controller verifies the assigned professional and `Arrived` status before creating the consultation. | `Appointment` results in `Consultation`; `HealthcareProfessional` conducts it; `Patient` receives it. |
| `recordClinicalInformation(...)` | A clinical record is created and associated with the active consultation. | `Consultation` produces zero or one `ClinicalRecord`. |
| `requestFollowUpAppointment(startTime, endTime)` | The professional's schedule is checked before an approved request and confirmed appointment are created. | `HealthcareProfessional` has `Schedule`; `AppointmentRequest` may result in `Appointment`. |
| `endConsultation(additionalNotes)` | The consultation record is verified and the additional notes are stored on the clinical record before the appointment becomes `Completed`. | `Appointment.status`, `Consultation`, and `ClinicalRecord.additionalNotes` support the contract postconditions. |

## Scope Boundary

Waiting-list offers and resource allocation are not added to this interaction. The Iteration II requirements introduce those concerns for appointment availability and booking, while the Conduct Consultation SSD and operation contracts do not invoke them.
