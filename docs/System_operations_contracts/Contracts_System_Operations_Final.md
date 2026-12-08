# Operation Contracts (Iteration III)

This version extends the [Iteration II version](./Contracts_System_Operations.md). Only the changes listed below differ; everything else is carried over unchanged.

## Changes from Iteration II

- `createPrescription()` and `addMedication(medicationId)` removed. Required by the Iteration III guidelines (External Systems) ("the Board of Directors decided to exclude payments and prescription tracking from this implementation ... the users are advised to use “additional notes” ... when closing and finalizing the appointment").
- `endConsultation()` replaced by `endConsultation(additionalNotes)`, which sets `cr.additionalNotes`. Required by the Iteration III guidelines (External Systems) ("the Board of Directors decided to exclude payments and prescription tracking from this implementation ... the users are advised to use “additional notes” ... when closing and finalizing the appointment").
- `referral(patient, physician, reason, priority)` replaced by `createReferral(clinicalReason, priority, specialtyId, requestedProfessionalId, referralType)`, with a precondition that at least one of `specialtyId` or `requestedProfessionalId` is given and a postcondition associating the referring professional. Required by the Iteration III guidelines (Formal Specifications): "Every referral must identify a referring professional." and "Every referral must identify a requested specialty or professional."
- `referralType` (optional) added to `createReferral` with a postcondition setting `r.referralType`. Required by the Iteration III guidelines (iCal Integration): "An administrative staff may select either a professional, a patient, or a type of referral and export the matching appointments."
- `requestAppointment(scheduleId, serviceId)` replaced by `requestAppointment(scheduleId, serviceId, referralId)`, with preconditions that the interval is free for the professional and within the schedule, that required resources are free, and that a given referral exists and belongs to the patient. Postconditions associate the appointment with the referral and create a `ResourceAllocation` for each required resource. Required by the Iteration III guidelines (Formal Specifications): "A booked appointment must be within the availability period of the professional's schedule." and "A professional may not be double booked." and "No resources may be double booked." The referral association is required by the Iteration III guidelines (iCal Integration): "An administrative staff may select either a professional, a patient, or a type of referral and export the matching appointments."
- `selectProfessional(professionalId, startDate)`, `selectPatient(patientId, startDate)` and `selectReferralType(referralType, startDate)` added as query operations. Required by the Iteration III guidelines (iCal Integration): "An administrative staff may select either a professional, a patient, or a type of referral and export the matching appointments. The appointments are selected from current date, unless a start date is specified. Cancelled appointments must be excluded."
- `updateWaitlistPriority(waitlistEntryId, priority)` added for the use case Update Waiting List Priority, which had no SSD or contract. Required by the Iteration III guidelines (Deliverables): "Make sure previous all previous diagrams are correct and up-to-date, especially: SSDs, operation contracts, and relevant interaction diagrams."
- Contracts re-checked against the updated SSDs and interaction diagrams. Required by the Iteration III guidelines (Deliverables): "Make sure previous all previous diagrams are correct and up-to-date, especially: SSDs, operation contracts, and relevant interaction diagrams."

## Carried over from Iteration II

The contracts in [Contracts_System_Operations.md](./Contracts_System_Operations.md) remain valid for these operations:

- `searchPatient(insuranceNumber)`
- `selectPatient(patientId)`
- `registerArrival(appointmentId)`
- `startConsultation(appointmentId)`
- `recordClinicalInformation(observations, diagnosis, treatmentRecommendations, followUpRequirements)`
- `requestFollowUpAppointment(startTime, endTime)`

The Iteration II contract for `requestAppointment(scheduleId, serviceId)` is replaced; see "Changed in Iteration III".

## Removed in Iteration III

Prescription tracking is out of scope. Required by the Iteration III guidelines (External Systems) ("the Board of Directors decided to exclude payments and prescription tracking from this implementation ... the users are advised to use “additional notes” ... when closing and finalizing the appointment").

- `createPrescription()`
- `addMedication(medicationId)`

## Changed in Iteration III

### createReferral(clinicalReason, priority, specialtyId, requestedProfessionalId, referralType)

**Preconditions**
- A `Patient` `p` has been selected.
- The `HealthcareProfessional` `hp` creating the referral is identified.
- At least one of `specialtyId` or `requestedProfessionalId` is given.

**Postconditions**

| Postcondition | Type |
|---|---|
| A `Referral` `r` was created. | Instance creation |
| `r.referralId` was set to a new unique value. | Attribute modification |
| `r.clinicalReason` and `r.priority` became the given values. | Attribute modification |
| `r.status` became `"Created"`. | Attribute modification |
| `r.referralType` became `referralType` (if `referralType` is given). | Attribute modification |
| `r` was associated with `p`. | Association formed |
| `r` was associated with the referring `HealthcareProfessional` `hp`. | Association formed |
| `r` was associated with the `Specialty` `s` with `s.specialtyId = specialtyId` (if `specialtyId` is given). | Association formed |
| `r` was associated with the requested `HealthcareProfessional` `rhp` with `rhp.professionalId = requestedProfessionalId` (if `requestedProfessionalId` is given). | Association formed |


Replaces the Iteration II operation `referral(patient, physician, reason, priority)`.

### endConsultation(additionalNotes)

**Preconditions**
- A `Consultation` `c` is in progress, created from `Appointment` `a`.
- `c` is associated with a `ClinicalRecord` `cr`.

**Postconditions**

| Postcondition | Type |
|---|---|
| `cr.additionalNotes` was set to `additionalNotes`. | Attribute modification |
| `a.status` became `"Completed"`. | Attribute modification |

Replaces the Iteration II operation `endConsultation()`.

### requestAppointment(scheduleId, serviceId, referralId)

**Preconditions**
- The caller has identified an existing `Patient` `p`.
- `scheduleId` identifies a `Schedule` `s` for a `HealthcareProfessional` `hp`.
- `serviceId` identifies a `MedicalService` `ms`.
- If `referralId` is given, a `Referral` `r` with `r.referralId = referralId` exists and `r` is associated with `p`.
- The interval of `s` is free for `hp` (no non-`Cancelled` `Appointment` of `hp` overlaps it) and lies within `s`.
- Every `Resource` required by `ms` has no non-`Cancelled` overlapping allocation.

**Postconditions**

| Postcondition | Type |
|---|---|
| An `AppointmentRequest` `ar` was created. | Instance creation |
| `ar.requestId` was set to a new unique value. | Attribute modification |
| `ar.requestedAt` became the current date and time. | Attribute modification |
| `ar.status` became `"Approved"`. | Attribute modification |
| `ar` was associated with `p`. | Association formed |
| An `Appointment` `a` was created. | Instance creation |
| `a.appointmentId` was set to a new unique value. | Attribute modification |
| `a.startTime` and `a.endTime` became the start and end of `s`. | Attribute modification |
| `a.status` became `"Confirmed"`. | Attribute modification |
| `a` was associated with `ar`. | Association formed |
| `a` was associated with `p`. | Association formed |
| `a` was associated with `hp`. | Association formed |
| `a` was associated with `ms`. | Association formed |
| `a` was associated with `r` (if `referralId` is given). | Association formed |
| A `ResourceAllocation` was created for each `Resource` required by `ms`, associated with `a` and the `Resource`. | Instance creation |

Replaces the Iteration II operation `requestAppointment(scheduleId, serviceId)`.

## Added in Iteration III

### Export Appointments

#### selectProfessional(professionalId, startDate)

**Preconditions**
- Administrative staff are logged in.
- A `HealthcareProfessional` with `professionalId` exists.

**Postconditions**

None (query operation). No domain object is created or changed; the exported calendar file is not stored.

#### selectPatient(patientId, startDate)

**Preconditions**
- Administrative staff are logged in.
- A `Patient` with `patientId` exists.

**Postconditions**

None (query operation). No domain object is created or changed; the exported calendar file is not stored.

#### selectReferralType(referralType, startDate)

**Preconditions**
- Administrative staff are logged in.
- At least one `Referral` has `referralType` as its type.

**Postconditions**

None (query operation). No domain object is created or changed; the exported calendar file is not stored.

### updateWaitlistPriority(waitlistEntryId, priority)

**Preconditions**
- Administrative staff are logged in.
- A `WaitlistEntry` `w` with `w.waitlistEntryId = waitlistEntryId` exists and `w.status` is `"Waiting"`.

**Postconditions**

| Postcondition | Type |
|---|---|
| `w.priority` became `priority`. | Attribute modification |
