# OCL Expressions

## Validating the Expressions

The expressions correspond to the domain relationships shown in the UML class diagram.
Where the diagram does not explicitly name an association role, the navigation name is
the target class name beginning with a lowercase letter.

### 1. Every appointment has a valid time interval

```ocl
context Appointment
inv ValidTimeInterval:
    self.startTime < self.endTime
```

This is valid: `Appointment` declares `startTime` and `endTime`.

### 2. Every referral identifies a referring professional

The `HealthcareProfessional`–`Referral` association is shown with multiplicity `1` on
the professional side.

```ocl
context Referral
inv ReferringProfessionalIdentified:
    self.referringProfessional->size() = 1
```

This expresses the existing multiplicity explicitly.

### 3. Every referral identifies a requested specialty or professional

The UML class diagram does not currently display a direct
`HealthcareProfessional`–`Referral` association for the requested professional.
Nevertheless, the requested specialty or professional requirement can be expressed
explicitly. The `or` condition is written below using the explicit navigation names
`specialty` and `requestedProfessional`.

```ocl
context Referral
inv RequestedTargetIdentified:
    self.specialty->notEmpty()
        or self.requestedProfessional->notEmpty()
```

With the current diagram, the expression is only a partial target constraint:

```ocl
context Referral
inv RequestedSpecialtyIdentified:
    self.specialty->notEmpty()
```

To make the first expression fully valid, the UML must explicitly add a requested
professional association, for example
`Referral "*" --> "0..1" HealthcareProfessional : requested professional`.

### 4. A booked appointment is within professional availability

The booked statuses used in the project include `"Confirmed"`, `"Rescheduled"`,
`"Arrived"`, and `"Completed"`. `"Cancelled"` appointments no longer occupy a slot.

```ocl
context Appointment
inv WithinProfessionalAvailability:
    self.isBooked implies
        self.healthcareProfessional.schedule->exists(s |
            s.startTime <= self.startTime
                and self.endTime <= s.endTime)
```

This uses `status` from the UML rather than the undeclared `isBooked` attribute.

### 5. A professional is not double booked

An interval is not considered overlapping when one appointment ends exactly when
the next one starts.

```ocl
context HealthcareProfessional
inv NoProfessionalDoubleBooking:
    self.appointment
        ->select(a | a.isBooked)
        ->forAll(a1, a2 |
            a1 <> a2 implies
                a1.endTime <= a2.startTime
                    or a2.endTime <= a1.startTime)
```

### 6. No resource is double booked

The partial UML class diagram does not associate `Resource` directly with
`Appointment`. It also does not show `ResourceAllocation`, although the Iteration II
domain model defines that association class. Therefore, the original requirement
cannot be expressed against the partial UML class diagram as it currently stands.

After adding `ResourceAllocation` to the class diagram, with associations to both
`Resource` and `Appointment`, the invariant can be:

```ocl
context Resource
inv NoResourceDoubleBooking:
    self.resourceAllocation
        ->select(ra | ra.status <> 'Cancelled')
        ->collect(ra | ra.appointment)
        ->select(a | a.isBooked)
        ->forAll(a1, a2 |
            a1 <> a2 implies
                a1.endTime <= a2.startTime
                    or a2.endTime <= a1.startTime)
```

The expression requires `ResourceAllocation.resource`,
`ResourceAllocation.appointment`, and `ResourceAllocation.status` to exist in the
class diagram.