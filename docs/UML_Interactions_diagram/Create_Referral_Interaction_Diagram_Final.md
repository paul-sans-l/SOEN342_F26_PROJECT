# UML Interaction Diagram: Create Referral (Iteration III)

This version extends the [Iteration II version](./Create_Referral_Interaction_Diagram.md). Only the changes listed below differ; everything else is carried over unchanged.

## Changes from Iteration II

- Requested professional participant, lookup, "requested professional not found" error and association added. Required by the Iteration III guidelines (Formal Specifications): "Every referral must identify a requested specialty or professional."
- Validation added that at least one of requested specialty or requested professional is given. Required by the Iteration III guidelines (Formal Specifications): "Every referral must identify a requested specialty or professional."
- `referralType` added to `createReferral` and to `create`, and stored on `Referral`. Required by the Iteration III guidelines (iCal Integration): "An administrative staff may select either a professional, a patient, or a type of referral and export the matching appointments."
- The association between the referral and the referring professional is stated explicitly (`HCP` parameter of `create`). Required by the Iteration III guidelines (Formal Specifications): "Every referral must identify a referring professional."

This design-level sequence diagram realizes the **Create Referral** system operations defined by the [Create Referral SSD](../System_Sequence_diagram/3_Create_Referral_SSD_Final.md) and the [operation contracts](../System_operations_contracts/Contracts_System_Operations_Final.md). `ReferralInterface` is the boundary object and `ReferralController` coordinates the interaction. All remaining participants are concepts from the UML domain model (v2.0.0).

```mermaid
sequenceDiagram
    actor HCP as Healthcare Professional
    participant UI as referralUI:ReferralInterface
    participant Controller as referralController:ReferralController
    participant Patient as patient:Patient
    participant Specialty as specialty:Specialty
    participant RequestedProfessional as requestedProfessional:HealthcareProfessional
    participant Referral as referral:Referral

    HCP->>UI: searchPatient(insuranceNumber)
    UI->>Controller: searchPatient(insuranceNumber)
    Controller->>Patient: identify(insuranceNumber)

    alt No patient matches the search criteria
        Patient-->>Controller: no match
        Controller-->>UI: no patient found
        UI-->>HCP: no patient found
    else One or more patients found
        Patient-->>Controller: matching Patients
        Controller-->>UI: list of patients
        UI-->>HCP: patientId, firstName, lastName, dateOfBirth

        HCP->>UI: selectPatient(patientId)
        UI->>Controller: selectPatient(patientId)
        Controller->>Patient: identify(patientId)
        Patient-->>Controller: Patient
        Controller-->>UI: patient selected
        UI-->>HCP: patientId, firstName, lastName

        HCP->>UI: createReferral(clinicalReason, priority, specialtyId, requestedProfessionalId, referralType)
        UI->>Controller: createReferral(clinicalReason, priority, specialtyId, requestedProfessionalId, referralType, HCP)
        Controller->>Controller: validateReferralInformation(clinicalReason, priority, specialtyId, requestedProfessionalId)

        alt clinicalReason or priority is missing
            Controller-->>UI: required referral information missing
            UI-->>HCP: required referral information missing
        else specialtyId and requestedProfessionalId are both empty
            Controller-->>UI: a requested specialty or professional is required
            UI-->>HCP: a requested specialty or professional is required
        else Referral information provided
            opt specialtyId given
                Controller->>Specialty: identify(specialtyId)
            end

            opt requestedProfessionalId given
                Controller->>RequestedProfessional: identify(requestedProfessionalId)
            end

            alt Specialty does not exist
                Specialty-->>Controller: no match
                Controller-->>UI: specialty not found
                UI-->>HCP: specialty not found
            else Requested professional does not exist
                RequestedProfessional-->>Controller: no match
                Controller-->>UI: requested professional not found
                UI-->>HCP: requested professional not found
            else Requested specialty and/or professional identified
                Specialty-->>Controller: Specialty (if specialtyId given)
                RequestedProfessional-->>Controller: HealthcareProfessional (if requestedProfessionalId given)
                Controller->>Referral: create(HCP, Patient, Specialty, RequestedProfessional, clinicalReason, priority, referralType)
                Note over Referral: referralId is generated and status = "Created"
                Referral-->>Controller: referralId
                Controller->>Patient: addReferral(Referral)
                Controller-->>UI: referral created
                UI-->>HCP: referralId, clinicalReason, priority, status = "Created"
            end
        end
    end
```

## Traceability

| System operation | Design realization | Domain-model support |
|---|---|---|
| `searchPatient(insuranceNumber)` | The controller identifies the patients whose insurance number matches the search criteria. | `Patient` holds `insuranceNumber`, `firstName`, `lastName`, and `dateOfBirth`. |
| `selectPatient(patientId)` | The controller identifies the selected patient and keeps it for the next operation. | `Patient` is uniquely identified by `patientId`. |
| `createReferral(clinicalReason, priority, specialtyId, requestedProfessionalId, referralType)` | The controller validates the referral information (at least one of the requested specialty or requested professional is required) and identifies the requested specialty and/or requested professional before the referral is created for the patient, the referring professional, and the requested specialty and/or professional. | `HealthcareProfessional` (referring) creates `Referral`; `Patient` receives it; `Specialty` is the requested specialty and a second `HealthcareProfessional` may be the requested professional. `Referral` holds `referralId`, `clinicalReason`, `priority`, `status`, and `referralType`. |

## Operation Contract Realized: `createReferral(clinicalReason, priority, specialtyId, requestedProfessionalId, referralType)`

| Postcondition | Type | Realized by |
|---|---|---|
| A `Referral` `r` was created. | Instance creation | `create(HCP, Patient, Specialty, RequestedProfessional, clinicalReason, priority, referralType)` |
| `r.referralId` was set to a new unique value. | Attribute modification | `Referral` constructor |
| `r.clinicalReason` and `r.priority` became the given values. | Attribute modification | `Referral` constructor |
| `r.status` became `"Created"`. | Attribute modification | `Referral` constructor |
| `r.referralType` became `referralType` (if given). | Attribute modification | `Referral` constructor |
| `r` was associated with the referring `HealthcareProfessional`. | Association formed | `HCP` parameter of `create` |
| `r` was associated with the `Patient`. | Association formed | `create` and `addReferral(Referral)` |
| `r` was associated with the `Specialty`, based on `specialtyId` match (if given). | Association formed | `Specialty` parameter of `create` |
| `r` was associated with the requested `HealthcareProfessional`, based on `requestedProfessionalId` match (if given). | Association formed | `RequestedProfessional` parameter of `create` |

## Scope Boundary

Waiting-list offers and resource allocation are not added to this interaction. The Iteration II requirements introduce those concerns for appointment availability and booking, while the Create Referral SSD and operation contracts do not invoke them.
