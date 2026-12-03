# Create Referral (Iteration III)

This version extends the [Iteration II version](./3_Create_Referral_SSD.md). Only the changes listed below differ; everything else is carried over unchanged.

## Changes from Iteration II

- System operations (`searchPatient`, `selectPatient`, `createReferral`) aligned with the Create Referral interaction diagram and class diagram, with the system shown as a black box. Required by the Iteration III guidelines (Deliverables): "Make sure previous all previous diagrams are correct and up-to-date, especially: SSDs, operation contracts, and relevant interaction diagrams."
- `requestedProfessionalId` added to `createReferral`, and an error is returned when neither a requested specialty nor a requested professional is given. Required by the Iteration III guidelines (Formal Specifications): "Every referral must identify a requested specialty or professional."
- `referralType` added to `createReferral` as an optional value, so that appointments can be exported by referral type. Required by the Iteration III guidelines (iCal Integration): "An administrative staff may select either a professional, a patient, or a type of referral and export the matching appointments."
- The referring professional is the Healthcare Professional creating the referral. Required by the Iteration III guidelines (Formal Specifications): "Every referral must identify a referring professional."

```mermaid
sequenceDiagram
    actor HP as Healthcare Professional
    participant System

    HP->>System: searchPatient(insuranceNumber)
    alt No patient found
        System-->>HP: error: no patient found
    else Patients found
        System-->>HP: list of patients (patientId, firstName, lastName, dateOfBirth)
    end

    HP->>System: selectPatient(patientId)
    System-->>HP: patient selected (patientId, firstName, lastName)

    Note over HP,System: specialtyId or requestedProfessionalId may be empty, but not both. The referring professional is the Healthcare Professional creating the referral.
    HP->>System: createReferral(clinicalReason, priority, specialtyId, requestedProfessionalId, referralType)
    alt clinicalReason or priority is missing
        System-->>HP: error: required referral information missing
    else specialtyId and requestedProfessionalId are both empty
        System-->>HP: error: a requested specialty or professional is required
    else Specialty not found
        System-->>HP: error: specialty not found
    else Requested professional not found
        System-->>HP: error: requested professional not found
    else Referral information is valid
        System-->>HP: referral created (referralId, status = "Created")
    end
```
