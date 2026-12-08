# State Machines (Final Version)

These UML state machines model how the final system behaves. They are drawn from the code, not from the earlier design:

1. **[Appointment](#1-appointment-state-machine)**: the lifecycle of one appointment, from booking to completion or cancellation. It is the main state machine of the system.
2. **[Console session](#2-console-session-state-machine)**: what the staff member can do in the console, depending on whether data is loaded.

Every state, transition and rejected event below is exercised by [StateMachineCheck.java](../../tests/soen342/StateMachineCheck.java). Run it with `.\run-poc.ps1 -States` (Windows) or `./run.sh --states` (macOS/Linux). It is also part of `-All`.

Notation: a transition label reads `event [guard] / action`. `T1`–`T6` number the transitions so the tables can refer to them.

---

## 1. Appointment state machine

The state is stored in the `status` column of the `appointment` table ([schema.sql](../../db/schema.sql)) and in `Appointment.status()`.

```mermaid
stateDiagram-v2
    direction LR
    [*] --> Confirmed : T1 bookAppointment [G1-G5] / save appointment, allocate resources
    Confirmed --> Arrived : T2 registerArrival [appointment is today]
    Confirmed --> Cancelled : T6 updateStatus("Cancelled") / slot and resources freed

    state Arrived {
        state "Waiting for consultation" as Waiting
        state "Consultation in progress" as InProgress
        state "Clinical information recorded" as Recorded
        [*] --> Waiting
        Waiting --> InProgress : T3 startConsultation [own professional, no consultation yet] / save Consultation
        InProgress --> Recorded : T4 recordClinicalInformation / save ClinicalRecord
        Recorded --> [*] : T5 endConsultation / save additional notes
    }

    Arrived --> Completed : [consultation ended]
    Completed --> [*]
    Cancelled --> [*]
```

`Arrived` is a composite state. Its three substates are not stored in `status`, which stays `Arrived` during the whole consultation. They come from the consultation the system keeps in progress ([ConsultationService.java:14](../../src/soen342/ConsultationService.java#L14)) and from the `consultation` and `clinical_record` rows. When `endConsultation` finishes, the composite state completes and the appointment becomes `Completed`.

`Completed` and `Cancelled` are final: the appointment stays in the database, but no event changes its status again.

### Transitions

| # | From → To | Event (system operation) | Guard | Action | Code |
| --- | --- | --- | --- | --- | --- |
| T1 | initial → Confirmed | `bookAppointment(scheduleId, serviceId, referralId)`, menu option 6 | G1–G5 below | Save the appointment with its request (status `Approved`). Allocate the required resources. | [AppointmentService.java:131](../../src/soen342/AppointmentService.java#L131) |
| T2 | Confirmed → Arrived | `registerArrival(appointmentId)`, menu option 9 | The appointment's date is today | Save status `Arrived` | [AppointmentService.java:89](../../src/soen342/AppointmentService.java#L89) |
| T3 | Waiting → Consultation in progress | `startConsultation(appointmentId)`, menu option 10 | The professional is the appointment's professional, and no consultation exists for it yet | Save a `Consultation` | [ConsultationService.java:23](../../src/soen342/ConsultationService.java#L23) |
| T4 | Consultation in progress → Clinical information recorded | `recordClinicalInformation(observations, diagnosis, treatment, followUp)`, menu option 10 | None | Save the `ClinicalRecord` | [ConsultationService.java:45](../../src/soen342/ConsultationService.java#L45) |
| T5 | Clinical information recorded → Completed | `endConsultation(additionalNotes)`, menu option 10 | None | Save the additional notes. Save status `Completed`. | [ConsultationService.java:60](../../src/soen342/ConsultationService.java#L60) |
| T6 | Confirmed → Cancelled | `updateStatus(appointmentId, "Cancelled")` | None in the code (see the notes) | Save status `Cancelled`. The schedule and any allocated resource become free, because the availability, double-booking and resource rules ignore cancelled appointments. | [AppointmentService.java:71](../../src/soen342/AppointmentService.java#L71) |

### Guards of T1 (booking)

The guards are the OCL business rules in [OCL_expression.md](../OCL_expression/OCL_expression.md). If one fails, no appointment is created.

| Guard | Rule | Error when it fails |
| --- | --- | --- |
| G1 | The schedule has not started yet | `date not available` |
| G2 | No non-cancelled appointment overlaps the schedule ([isAvailable](../../src/soen342/AppointmentService.java#L119)) | `date not available` |
| G3 | The appointment lies inside the professional's schedule (OCL rule 4) | `appointment is outside the professional's availability` |
| G4 | The professional is not double booked (OCL rule 5) | `the professional is already booked at that time` |
| G5 | Every resource the service requires is free (OCL rule 6) | `required resource unavailable` |

### Events rejected in each state

A rejected event prints `Error: <message>` and leaves the state unchanged.

| State | Event | Message |
| --- | --- | --- |
| Confirmed | `registerArrival` on another day | `no appointment scheduled today` |
| Confirmed | `startConsultation` | `patient has not arrived for this appointment` |
| Arrived / Waiting | `registerArrival` | `arrival already registered` |
| Arrived / Waiting | `recordClinicalInformation` or `endConsultation` | `no consultation in progress` |
| Arrived / Waiting | `startConsultation` by another professional | `appointment does not belong to this professional` |
| Arrived / Consultation in progress | `endConsultation` | `record the clinical information before ending the consultation` |
| Arrived / Consultation in progress | `startConsultation` again | `a consultation already exists for this appointment` |
| Arrived / Clinical information recorded | `recordClinicalInformation` again | `clinical information is already recorded for this consultation` |
| Completed | `registerArrival` | `appointment cannot be marked as arrived` |
| Completed | `startConsultation` | `patient has not arrived for this appointment` |
| Cancelled | `registerArrival` | `appointment is cancelled` |
| Cancelled | `startConsultation` | `patient has not arrived for this appointment` |

The order of the checks in `registerArrival` matters: an unknown appointment is reported first (`appointment not found`), then a different patient, then a different day. A cancelled appointment on another day therefore reports `no appointment scheduled today`.

### Notes on the code

- **Cancellation has no menu option.** [9_Cancel_Appointment_SSD.md](../System_Sequence_diagram/9_Cancel_Appointment_SSD.md) designs a `cancelAppointment` operation, but the final code reaches `Cancelled` only through `AppointmentService.updateStatus`, which the automated checks call. `updateStatus` does not check the current status. The diagram shows `Confirmed → Cancelled` because it is the only cancellation the code performs, and the one the SSD allows.
- **`Rescheduled` is not a state.** `registerArrival` also accepts the status `Rescheduled`, but no operation sets it, so it is left out.
- **Every state is persistent.** A new session reads `Confirmed`, `Arrived`, `Completed` and `Cancelled` back from SQLite. The iCalendar export and the resource check both leave out `Cancelled` appointments ([AppointmentRepository.java:152](../../src/soen342/AppointmentRepository.java#L152), [ResourceRepository.java:29](../../src/soen342/ResourceRepository.java#L29)).

---

## 2. Console session state machine

The console ([Main.java](../../src/soen342/Main.java)) has two states. The difference is whether clinics, patients, services and schedules are loaded.

```mermaid
stateDiagram-v2
    direction LR
    state "No data loaded" as Empty
    state "Ready" as Ready
    [*] --> Empty : start [database has no clinic location]
    [*] --> Ready : start [database has data] / print "Loaded from database"
    Empty --> Ready : option 1 import availability [CSV files valid]
    Empty --> Empty : options 2-11, invalid choice / print message or error
    Ready --> Ready : options 1-11 / run the operation, or print the error
    Empty --> [*] : option 0 or end of input
    Ready --> [*] : option 0 or end of input
```

| State | Event | Result | Code |
| --- | --- | --- | --- |
| initial | Start | `Ready` if the database already has a clinic location, which prints `Loaded from database: ...`. Otherwise `No data loaded`. | [Main.java:82](../../src/soen342/Main.java#L82) |
| No data loaded | Option 1 | Loads the clinic, patient and service CSVs and imports availability, then moves to `Ready` | [Main.java:139](../../src/soen342/Main.java#L139) |
| No data loaded | Options 2 and 3 | `Choose option 1 to load ...`, state unchanged | |
| No data loaded | Options 4–11 | `Error: Import availability with option 1 first`, state unchanged | [Main.java:180](../../src/soen342/Main.java#L180) |
| Both | A choice that is not 0–11 | `Choose a number from 0 to 11.`, state unchanged | [Main.java:129](../../src/soen342/Main.java#L129) |
| Ready | Options 1–11 | Runs the operation. An invalid input prints `Error: <message>` and the menu returns. For appointments, options 6, 9 and 10 fire T1–T5 of the appointment state machine. | |
| Both | Option 0, or end of input | The program ends | [Main.java:126](../../src/soen342/Main.java#L126) |

---

## Verification

`.\run-poc.ps1 -States` prints one `PASS` line per item and ends with `ALL CHECKS PASSED`. It covers:

| Part | What is checked |
| --- | --- |
| Console session | Start with an empty database, every rejected option in `No data loaded`, the import to `Ready`, a restart straight into `Ready`, and the exit at end of input. The check drives the real `Main` console with scripted input. |
| Appointment, T1 | Booking creates `Confirmed`. G1 (a past schedule) and G2 (the same schedule twice) refuse the booking and create nothing. |
| Appointment, T2–T5 | Each transition in order, the stored status after each one (`Arrived` through the three substates, then `Completed`), and every rejected event in the table above |
| Appointment, T6 | `Confirmed → Cancelled`, the rejected events in `Cancelled`, and the freed schedule being found by search and booked again |
| Persistence | A new session reads `Completed`, `Confirmed` and `Cancelled` back from SQLite |

The guards G3–G5 are checked in detail, with boundary cases, by `-Rules` and `-Verify` (rules O4–O6).
