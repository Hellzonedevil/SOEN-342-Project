-- Constraint 1: every appointment has a positive time interval.

context Appointment
inv startBeforeEnd:
  self.interval.startsAt < self.interval.endsAt

-- Constraint 2: confirmed appointments fit inside a published interval belonging to the same healthcare professional.

context Appointment
inv bookedAppointmentWithinProfessionalAvailability:
  self.status = 'CONFIRMED' implies
    AvailabilitySlot.allInstances()->exists(slot |
      slot.professionalId = self.professionalId and
      slot.interval.startsAt <= self.interval.startsAt and
      self.interval.endsAt <= slot.interval.endsAt
    )
