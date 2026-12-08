package edu.university.enrollment.baseline_ai;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.CourseEnrollment.CancelResult;
import edu.university.enrollment.CourseEnrollment.PaymentResult;
import edu.university.enrollment.CourseEnrollment.RegistrationResult;
import edu.university.enrollment.CourseEnrollment.Status;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class CourseEnrollmentTest {

    private CourseEnrollment course;

    @BeforeEach
    void setUp() {
        course = new CourseEnrollment(2, 1000, false);
    }

    private Participant regular(String id) {
        return new Participant(id, 25, 0, false, true);
    }

    @Nested
    class Constructor {

        @Test
        void validConstructorSetsCapacity() {
            CourseEnrollment c = new CourseEnrollment(5, 500, true);
            assertEquals(5, c.getCapacity());
        }

        @Test
        void zeroCapacityThrows() {
            assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(0, 1000, false));
        }

        @Test
        void negativePriceThrows() {
            assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(1, -1, false));
        }

        @Test
        void zeroPriceIsAllowed() {
            CourseEnrollment c = new CourseEnrollment(1, 0, false);
            assertEquals(1, c.getCapacity());
        }
    }

    @Nested
    class Registration {

        @Test
        void validParticipantRequiresPayment() {
            assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(regular("a"), 0));
            assertEquals(Status.PENDING_PAYMENT, course.getStatus("a"));
        }

        @Test
        void nullParticipantThrows() {
            assertThrows(NullPointerException.class, () -> course.register(null, 0));
        }

        @Test
        void duplicateRegistrationIsAlreadyProcessed() {
            course.register(regular("a"), 0);
            assertEquals(RegistrationResult.ALREADY_PROCESSED, course.register(regular("a"), 1));
        }

        @Test
        void blankIdIsRejected() {
            Participant p = new Participant("   ", 25, 0, false, false);
            assertEquals(RegistrationResult.REJECTED, course.register(p, 0));
        }

        @ParameterizedTest
        @ValueSource(ints = {10, 15, 101, 120})
        void ageOutOfRangeIsRejected(int age) {
            Participant p = new Participant("a", age, 0, false, false);
            assertEquals(RegistrationResult.REJECTED, course.register(p, 0));
            assertEquals(Status.REJECTED, course.getStatus("a"));
        }

        @ParameterizedTest
        @ValueSource(ints = {16, 30, 60, 100})
        void ageInRangeIsAccepted(int age) {
            Participant p = new Participant("a", age, 0, false, false);
            assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(p, 0));
        }

        @Test
        void blacklistedIsRejected() {
            Participant p = new Participant("a", 25, 0, true, false);
            assertEquals(RegistrationResult.REJECTED, course.register(p, 0));
        }

        @Test
        void negativeHistoryIsRejected() {
            Participant p = new Participant("a", 25, -1, false, false);
            assertEquals(RegistrationResult.REJECTED, course.register(p, 0));
        }

        @Test
        void advancedCourseWithoutPlacementIsRejected() {
            CourseEnrollment advanced = new CourseEnrollment(2, 1000, true);
            Participant p = new Participant("a", 25, 0, false, false);
            assertEquals(RegistrationResult.REJECTED, advanced.register(p, 0));
        }

        @Test
        void advancedCourseWithPlacementIsAccepted() {
            CourseEnrollment advanced = new CourseEnrollment(2, 1000, true);
            Participant p = new Participant("a", 25, 0, false, true);
            assertEquals(RegistrationResult.PAYMENT_REQUIRED, advanced.register(p, 0));
        }

        @Test
        void scholarshipWithWaiverIsAcceptedInAdvancedCourse() {
            CourseEnrollment advanced = new CourseEnrollment(2, 1000, true);
            ScholarshipParticipant s = new ScholarshipParticipant("s", 25, 0, false, false, 20, true);
            assertEquals(RegistrationResult.PAYMENT_REQUIRED, advanced.register(s, 0));
        }

        @ParameterizedTest
        @ValueSource(ints = {-1, 101})
        void invalidScholarshipPercentIsRejected(int percent) {
            ScholarshipParticipant s = new ScholarshipParticipant("s", 25, 0, false, false, percent, false);
            assertEquals(RegistrationResult.REJECTED, course.register(s, 0));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, 50, 100})
        void validScholarshipPercentIsAccepted(int percent) {
            ScholarshipParticipant s = new ScholarshipParticipant("s", 25, 0, false, false, percent, false);
            assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(s, 0));
        }

        @Test
        void rejectionIsWrittenToAuditLog() {
            Participant p = new Participant("a", 25, 0, true, false);
            course.register(p, 0);
            assertTrue(course.getAuditLog().get(0).startsWith("REJECTED:a"));
        }

        @Test
        void participantIsWaitlistedWhenFull() {
            course.register(regular("a"), 0);
            course.register(regular("b"), 0);
            assertEquals(RegistrationResult.WAITLISTED, course.register(regular("c"), 0));
            assertEquals(Status.WAITLISTED, course.getStatus("c"));
            assertEquals(1, course.getWaitlistSnapshot().size());
        }
    }

    @Nested
    class Pricing {

        @Test
        void newParticipantGetsFivePercent() {
            assertEquals(950, course.calculatePayableAmount(new Participant("a", 25, 0, false, false)));
        }

        @Test
        void returningParticipantWithoutPlacementGetsFifteenPercent() {
            assertEquals(850, course.calculatePayableAmount(new Participant("a", 25, 2, false, false)));
        }

        @Test
        void loyalYoungParticipantGetsExtraTenPercent() {
            assertEquals(750, course.calculatePayableAmount(new Participant("a", 25, 2, false, true)));
        }

        @Test
        void loyalOlderParticipantDoesNotGetExtraDiscount() {
            assertEquals(850, course.calculatePayableAmount(new Participant("a", 45, 2, false, true)));
        }

        @Test
        void scholarshipPercentIsApplied() {
            ScholarshipParticipant s = new ScholarshipParticipant("s", 40, 0, false, false, 60, false);
            assertEquals(400, course.calculatePayableAmount(s));
        }

        @Test
        void fullScholarshipMakesCourseFree() {
            ScholarshipParticipant s = new ScholarshipParticipant("s", 40, 0, false, false, 100, false);
            assertEquals(0, course.calculatePayableAmount(s));
        }

        @Test
        void nullParticipantThrows() {
            assertThrows(NullPointerException.class, () -> course.calculatePayableAmount(null));
        }

        @Test
        void payableAmountIsStoredOnRegistration() {
            course.register(new Participant("a", 25, 0, false, false), 0);
            assertEquals(950, course.getPayableAmount("a"));
        }

        @Test
        void unknownParticipantAmountThrows() {
            assertThrows(IllegalArgumentException.class, () -> course.getPayableAmount("x"));
        }
    }

    @Nested
    class Payment {

        @Test
        void acceptedPaymentEnrolls() {
            course.register(regular("a"), 0);
            assertEquals(PaymentResult.PAID, course.pay("a", true, 1));
            assertEquals(Status.ENROLLED, course.getStatus("a"));
        }

        @Test
        void unknownParticipantIsNotPayable() {
            assertEquals(PaymentResult.NOT_PAYABLE, course.pay("x", true, 0));
        }

        @Test
        void enrolledParticipantIsNotPayableAgain() {
            course.register(regular("a"), 0);
            course.pay("a", true, 1);
            assertEquals(PaymentResult.NOT_PAYABLE, course.pay("a", true, 2));
        }

        @Test
        void failedPaymentIncrementsAttempts() {
            course.register(regular("a"), 0);
            assertEquals(PaymentResult.FAILED, course.pay("a", false, 1));
            assertEquals(1, course.getFailedAttempts("a"));
            assertEquals(Status.PENDING_PAYMENT, course.getStatus("a"));
        }

        @Test
        void threeFailuresLockParticipant() {
            course.register(regular("a"), 0);
            course.pay("a", false, 1);
            course.pay("a", false, 2);
            assertEquals(PaymentResult.LOCKED, course.pay("a", false, 3));
            assertEquals(Status.LOCKED, course.getStatus("a"));
            assertEquals(18, course.getLockedUntil("a"));
        }

        @Test
        void paymentDuringLockIsRejected() {
            course.register(regular("a"), 0);
            course.pay("a", false, 1);
            course.pay("a", false, 2);
            course.pay("a", false, 3);
            assertEquals(PaymentResult.LOCKED, course.pay("a", true, 10));
        }

        @Test
        void paymentAfterLockExpiresSucceeds() {
            course.register(regular("a"), 0);
            course.pay("a", false, 1);
            course.pay("a", false, 2);
            course.pay("a", false, 3);
            assertEquals(PaymentResult.PAID, course.pay("a", true, 20));
            assertEquals(Status.ENROLLED, course.getStatus("a"));
            assertEquals(0, course.getFailedAttempts("a"));
        }

        @Test
        void waitlistedParticipantIsNotPayable() {
            course.register(regular("a"), 0);
            course.register(regular("b"), 0);
            course.register(regular("c"), 0);
            assertEquals(PaymentResult.NOT_PAYABLE, course.pay("c", true, 1));
        }

        @Test
        void unknownParticipantHasZeroAttemptsAndLock() {
            assertEquals(0, course.getFailedAttempts("x"));
            assertEquals(0, course.getLockedUntil("x"));
            assertNull(course.getStatus("x"));
        }
    }

    @Nested
    class Cancellation {

        @Test
        void cancelPendingParticipant() {
            course.register(regular("a"), 0);
            assertEquals(CancelResult.CANCELLED, course.cancel("a"));
            assertEquals(Status.CANCELLED, course.getStatus("a"));
        }

        @Test
        void cancelEnrolledParticipantRefunds() {
            course.register(regular("a"), 0);
            course.pay("a", true, 1);
            assertEquals(CancelResult.REFUNDED, course.cancel("a"));
            assertEquals(Status.CANCELLED, course.getStatus("a"));
        }

        @Test
        void cancelWaitlistedParticipantRemovesFromWaitlist() {
            course.register(regular("a"), 0);
            course.register(regular("b"), 0);
            course.register(regular("c"), 0);
            assertEquals(CancelResult.CANCELLED, course.cancel("c"));
            assertTrue(course.getWaitlistSnapshot().isEmpty());
        }

        @Test
        void cancelUnknownParticipantIsNotCancellable() {
            assertEquals(CancelResult.NOT_CANCELLABLE, course.cancel("x"));
        }

        @Test
        void cancelTwiceIsNotCancellable() {
            course.register(regular("a"), 0);
            course.cancel("a");
            assertEquals(CancelResult.NOT_CANCELLABLE, course.cancel("a"));
        }

        @Test
        void refundPromotesFirstWaitlistedParticipant() {
            course.register(regular("a"), 0);
            course.register(regular("b"), 0);
            course.register(regular("c"), 0);
            course.pay("a", true, 1);
            course.cancel("a");
            assertEquals(Status.PENDING_PAYMENT, course.getStatus("c"));
            assertTrue(course.getWaitlistSnapshot().isEmpty());
        }

        @Test
        void lockedParticipantIsNotCancellable() {
            course.register(regular("a"), 0);
            course.pay("a", false, 1);
            course.pay("a", false, 2);
            course.pay("a", false, 3);
            assertEquals(CancelResult.NOT_CANCELLABLE, course.cancel("a"));
        }
    }

    @Test
    void auditLogIsUnmodifiable() {
        course.register(regular("a"), 0);
        assertThrows(UnsupportedOperationException.class, () -> course.getAuditLog().add("x"));
    }
}
