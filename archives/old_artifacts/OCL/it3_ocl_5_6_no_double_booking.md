# OCL constraints 5 and 6 – no double booking (Iteration III, Member 3)

Written against the Iteration III design class diagram (packages `booking` and `resource`).
Intervals are half-open, `[startsAt, endsAt)`, so 09:00–09:30 and 09:30–10:00 do **not** overlap.

## Helper definitions

```ocl
context Appointment
  def: isActive() : Boolean =
    self.status <> 'CANCELLED'

  def: overlaps(other : Appointment) : Boolean =
    self.interval.startsAt < other.interval.endsAt and
    other.interval.startsAt < self.interval.endsAt
```

## 5. A professional may not be double booked

No two distinct, non-cancelled appointments of the same professional may overlap.

```ocl
context HealthcareProfessional
  inv ProfessionalNotDoubleBooked:
    let booked : Set(Appointment) =
      Appointment.allInstances()->select(a |
        a.professionalId = self.professionalId and a.isActive())
    in
      booked->forAll(a1, a2 | a1 <> a2 implies not a1.overlaps(a2))
```

## 6. No resources may be double booked

A resource can be used by at most `capacity` units at the same moment: 1 for a `Room`, the number of units for `Equipment`, and the headcount for a `HumanResourceRole` such as a nurse.
The most units are in use at the moment one of the allocations starts. So it is enough to check that, at the start of every active allocation, the quantities of all active allocations in use at that moment add up to no more than the capacity.

```ocl
context Resource
  inv ResourceNotDoubleBooked:
    let active : Set(ResourceAllocation) =
      ResourceAllocation.allInstances()->select(ra |
        ra.resource = self and ra.appointment.isActive())
    in
      active->forAll(ra |
        active->select(other |
            other.appointment.interval.startsAt <= ra.appointment.interval.startsAt and
            ra.appointment.interval.startsAt < other.appointment.interval.endsAt)
          ->collect(quantity)->sum() <= self.capacity)
```

For a room (capacity 1) this is the same as saying no two active allocations overlap:

```ocl
context Room
  inv RoomNotDoubleBooked:
    let active : Set(ResourceAllocation) =
      ResourceAllocation.allInstances()->select(ra |
        ra.resource = self and ra.appointment.isActive())
    in
      active->forAll(r1, r2 | r1 <> r2 implies not r1.appointment.overlaps(r2.appointment))
```

## Where the code enforces them

| Constraint | Checked in | Result when violated |
|---|---|---|
| 5 | `BookingService.bookAppointment` / `rescheduleAppointment` → `AppointmentRepository.hasConflict` | `SLOT_UNAVAILABLE`, nothing created or moved |
| 6 | `BookingService` → `ResourcePort.isAvailable` → `ResourceAllocationService` → `Resource.hasCapacityFor` | `RESOURCE_UNAVAILABLE`, nothing created or moved |

Both checks ignore cancelled appointments. When an appointment is rescheduled, its own allocations are excluded from the check. Booking searches (`findAvailableSlots`) also leave out times when a required resource is full.
