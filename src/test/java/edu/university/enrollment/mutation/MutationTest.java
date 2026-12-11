package edu.university.enrollment.mutation;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.CourseEnrollment.CancelResult;
import edu.university.enrollment.CourseEnrollment.PaymentResult;
import edu.university.enrollment.CourseEnrollment.RegistrationResult;
import edu.university.enrollment.CourseEnrollment.Status;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MutationTest {

    private static final long NOW = 100;
    private static final long UNLOCK = NOW + 15;

    private static Participant valid(String id) {
        return new Participant(id, 25, 0, false, false);
    }

    private static CourseEnrollment lockedCourse() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(valid("a"), NOW);
        for (int i = 0; i < 3; i++) {
            course.pay("a", false, NOW);
        }
        return course;
    }

    @Test
    void acceptedPaymentIsAudited() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(valid("a"), NOW);
        course.pay("a", true, NOW);
        assertEquals(List.of("PAYMENT_REQUIRED:a:950:100", "PAYMENT_ACCEPTED:a"), course.getAuditLog());
    }

    @Test
    void failedPaymentsAndLockAreAudited() {
        CourseEnrollment course = lockedCourse();
        assertEquals(List.of("PAYMENT_REQUIRED:a:950:100", "PAYMENT_FAILED:a:1", "PAYMENT_FAILED:a:2",
                "PAYMENT_FAILED:a:3", "LOCKED:a:115"), course.getAuditLog());
    }

    @Test
    void waitlistingIsAudited() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(valid("a"), NOW);
        course.register(valid("b"), NOW);
        assertEquals(List.of("PAYMENT_REQUIRED:a:950:100", "WAITLISTED:b"), course.getAuditLog());
    }

    @Test
    void refundIsAuditedAsRefund() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(valid("a"), NOW);
        course.pay("a", true, NOW);
        course.cancel("a");
        assertEquals(List.of("PAYMENT_REQUIRED:a:950:100", "PAYMENT_ACCEPTED:a", "REFUNDED:a"), course.getAuditLog());
    }

    @Test
    void lockedParticipantKeepsSeat() {
        CourseEnrollment course = lockedCourse();
        assertEquals(RegistrationResult.WAITLISTED, course.register(valid("b"), UNLOCK + 1));
    }

    @Test
    void enrolledParticipantKeepsSeat() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(valid("a"), NOW);
        course.pay("a", true, NOW);
        assertEquals(RegistrationResult.WAITLISTED, course.register(valid("b"), NOW));
    }

    @Test
    void waiverGetterReturnsStoredValue() {
        assertFalse(new ScholarshipParticipant("a", 25, 0, false, false, 0, false).hasPrerequisiteWaiver());
    }

    @Test
    void olderLoyalScholarGetsLoyaltyDiscount() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        assertEquals(750, course.calculatePayableAmount(new ScholarshipParticipant("a", 40, 1, false, true, 0, false)));
    }

    @Test
    void paymentExactlyAtLockExpiryIsAccepted() {
        CourseEnrollment course = lockedCourse();
        assertEquals(PaymentResult.PAID, course.pay("a", true, UNLOCK));
        assertEquals(Status.ENROLLED, course.getStatus("a"));
    }

    @Test
    void cancellingPendingParticipantDoesNotPromote() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(valid("a"), NOW);
        course.register(valid("b"), NOW);
        assertEquals(CancelResult.CANCELLED, course.cancel("a"));
        assertEquals(Status.WAITLISTED, course.getStatus("b"));
    }
}
