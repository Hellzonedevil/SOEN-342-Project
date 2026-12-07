# Operation contracts – Iteration III (Member 3: resource allocation and iCalendar export)

## Contract CO-R1: bookAppointment – resource allocation (added to the C1 contract)

**Operation:** `bookAppointment(patientId, professionalId, serviceId, startsAt, referralId?)`
**Cross references:** Use case C1 Book Appointment; SSDs R1 (success) and R2 (failure).

**Preconditions (added to the C1 preconditions)**
- Each `ResourceRequirement` of the selected `Service` identifies a predefined `Resource` and a quantity no larger than its capacity.
- For every requirement, the resource still has the required quantity free during `[startsAt, startsAt + service duration)`. Allocations of cancelled appointments are not counted.
  Otherwise the system answers `RESOURCE_UNAVAILABLE`: no `Appointment` is created and nothing is allocated.

**Postconditions (added to the C1 postconditions)**
- For each `ResourceRequirement` `req` of the service, a `ResourceAllocation` `ra` was created *(instance creation)*.
- `ra` was associated with the new `Appointment` `a` *(association formed)*.
- `ra` was associated with `req.resource` *(association formed)*.
- `ra.quantity` became `req.quantity` *(attribute modification)*.

## Contract CO-R2: rescheduleAppointment – resource check

**Operation:** `rescheduleAppointment(appointmentId, newStartsAt)`

**Preconditions (added)**
- Every resource required by the appointment's service has the required quantity free during the new interval. The appointment's own allocations are ignored.
  Otherwise the system answers `RESOURCE_UNAVAILABLE` and the appointment is unchanged.

**Postconditions (added)**
- No `ResourceAllocation` was created or deleted. The existing allocations stay associated with the appointment, so they now cover its new interval.

## Contract CO-R3: cancelAppointment – resources

**Operation:** `cancelAppointment(appointmentId)`

**Postconditions (added)**
- No `ResourceAllocation` was deleted. Because `a.status` became `CANCELLED`, the appointment's allocations no longer count toward any resource's capacity. They are kept as history.

## Contract CO-X1: exportAppointments

**Operation:** `exportAppointments(selectionType, selectionValue, startDate?, filePath)`
**Cross references:** Use case Export Appointments to Calendar; SSDs X1 (success) and X2 (failure).

**Preconditions**
- `selectionType` is `PROFESSIONAL`, `PATIENT` or `REFERRAL_TYPE`, and `selectionValue` is not blank.
- For `PROFESSIONAL`, a `HealthcareProfessional` with that id exists (otherwise `PROFESSIONAL_NOT_FOUND`).
- For `PATIENT`, a `Patient` with that id exists (otherwise `PATIENT_NOT_FOUND`).

**Postconditions**
- No domain object was created, deleted or modified. This is a query operation; its only effect is outside the system.
- An iCalendar file was written at `filePath` (otherwise `CANNOT_WRITE_FILE` and no file is written). It has one event for each appointment that:
  - is not cancelled;
  - starts on or after `startDate`, or today when no start date is given; and
  - matches the selection: the same professional, the same patient, or a referral whose type (the requested specialty) is `selectionValue`.
- No event contains a RAMQ or insurance number, a date of birth, a phone number, a clinical reason, a diagnosis or consultation notes. When `selectionType` is `PROFESSIONAL`, no event contains a patient name.
