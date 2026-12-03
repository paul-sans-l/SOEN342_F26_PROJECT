# Operation Contracts (Iteration III)

This version extends the [Iteration II version](./Contracts_System_Operations.md). Only the changes listed below differ; everything else is carried over unchanged.

## Changes from Iteration II

- `createPrescription()` and `addMedication(medicationId)` removed. Required by the Iteration III guidelines (External Systems) ("the Board of Directors decided to exclude payments and prescription tracking from this implementation ... the users are advised to use “additional notes” ... when closing and finalizing the appointment").
- `endConsultation()` replaced by `endConsultation(additionalNotes)`, which sets `cr.additionalNotes`. Required by the Iteration III guidelines (External Systems) ("the Board of Directors decided to exclude payments and prescription tracking from this implementation ... the users are advised to use “additional notes” ... when closing and finalizing the appointment").
- `referral(patient, physician, reason, priority)` replaced by `createReferral(clinicalReason, priority, specialtyId, requestedProfessionalId, referralType)`, with a precondition that at least one of `specialtyId` or `requestedProfessionalId` is given and a postcondition associating the referring professional. Required by the Iteration III guidelines (Formal Specifications): "Every referral must identify a referring professional." and "Every referral must identify a requested specialty or professional."
- `referralType` (optional) added to `createReferral` with a postcondition setting `r.referralType`. Required by the Iteration III guidelines (iCal Integration): "An administrative staff may select either a professional, a patient, or a type of referral and export the matching appointments."
- Contracts re-checked against the updated SSDs and interaction diagrams. Required by the Iteration III guidelines (Deliverables): "Make sure previous all previous diagrams are correct and up-to-date, especially: SSDs, operation contracts, and relevant interaction diagrams."

## Carried over from Iteration II

The contracts in [Contracts_System_Operations.md](./Contracts_System_Operations.md) remain valid for these operations:

- `searchPatient(insuranceNumber)`
- `selectPatient(patientId)`
- `requestAppointment(scheduleId, serviceId)`
- `registerArrival(appointmentId)`
- `startConsultation(appointmentId)`
- `recordClinicalInformation(observations, diagnosis, treatmentRecommendations, followUpRequirements)`
- `requestFollowUpAppointment(startTime, endTime)`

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
