package calendar;

/**
 * Separated Interface: gives the type of a referral, which is the specialty it requests (for example "Cardiology").
 * It is wired in AppContext to the referral module (C3), so the export does not depend on its classes.
 */
@FunctionalInterface
public interface ReferralTypeLookup {
    /** Returns the referral type, or null when the referral is unknown. */
    String referralTypeOf(String referralId);
}
