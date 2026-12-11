package edu.university.enrollment.blackbox;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.CourseEnrollment.CancelResult;
import edu.university.enrollment.CourseEnrollment.PaymentResult;
import edu.university.enrollment.CourseEnrollment.RegistrationResult;
import edu.university.enrollment.CourseEnrollment.Status;
import edu.university.enrollment.Participant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FsmTest {

    private static final long NOW = 100;
    private static final long UNLOCK = NOW + 15;

    private static Participant valid(String id) {
        return new Participant(id, 25, 0, false, false);
    }

    private static CourseEnrollment single() {
        return new CourseEnrollment(1, 1000, false);
    }

    private static void fail(CourseEnrollment course, String id, int times) {
        for (int i = 0; i < times; i++) {
            course.pay(id, false, NOW);
        }
    }

    private static CourseEnrollment reach(String id, Status target) {
        CourseEnrollment course = single();
        switch (target) {
            case REJECTED -> course.register(new Participant(id, 10, 0, false, false), NOW);
            case WAITLISTED -> {
                course.register(valid("other"), NOW);
                course.register(valid(id), NOW);
            }
            default -> {
                course.register(valid(id), NOW);
                if (target == Status.ENROLLED) course.pay(id, true, NOW);
                if (target == Status.LOCKED) fail(course, id, 3);
                if (target == Status.CANCELLED) course.cancel(id);
            }
        }
        assertEquals(target, course.getStatus(id));
        return course;
    }

    @Test
    void t01InvalidRegister() {
        CourseEnrollment course = single();
        assertEquals(RegistrationResult.REJECTED, course.register(new Participant("a", 15, 0, false, false), NOW));
        assertEquals(Status.REJECTED, course.getStatus("a"));
    }

    @Test
    void t02ValidRegister() {
        CourseEnrollment course = single();
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(valid("a"), NOW));
        assertEquals(Status.PENDING_PAYMENT, course.getStatus("a"));
        assertEquals(0, course.getFailedAttempts("a"));
        assertEquals(950, course.getPayableAmount("a"));
    }

    @Test
    void t03RegisterWhenFull() {
        CourseEnrollment course = single();
        course.register(valid("a"), NOW);
        assertEquals(RegistrationResult.WAITLISTED, course.register(valid("b"), NOW));
        assertEquals(Status.WAITLISTED, course.getStatus("b"));
        assertEquals(List.of("b"), course.getWaitlistSnapshot());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void t04PayAccepted(int failures) {
        CourseEnrollment course = reach("a", Status.PENDING_PAYMENT);
        fail(course, "a", failures);
        assertEquals(PaymentResult.PAID, course.pay("a", true, NOW));
        assertEquals(Status.ENROLLED, course.getStatus("a"));
        assertEquals(0, course.getFailedAttempts("a"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void t05PayRejected(int failures) {
        CourseEnrollment course = reach("a", Status.PENDING_PAYMENT);
        fail(course, "a", failures);
        assertEquals(PaymentResult.FAILED, course.pay("a", false, NOW));
        assertEquals(Status.PENDING_PAYMENT, course.getStatus("a"));
        assertEquals(failures + 1, course.getFailedAttempts("a"));
    }

    @Test
    void t06ThirdFailureLocks() {
        CourseEnrollment course = reach("a", Status.PENDING_PAYMENT);
        fail(course, "a", 2);
        assertEquals(PaymentResult.LOCKED, course.pay("a", false, NOW));
        assertEquals(Status.LOCKED, course.getStatus("a"));
        assertEquals(UNLOCK, course.getLockedUntil("a"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void t07PayDuringLock(boolean accepted) {
        CourseEnrollment course = reach("a", Status.LOCKED);
        assertEquals(PaymentResult.LOCKED, course.pay("a", accepted, UNLOCK - 1));
        assertEquals(Status.LOCKED, course.getStatus("a"));
        assertEquals(3, course.getFailedAttempts("a"));
        assertEquals(UNLOCK, course.getLockedUntil("a"));
    }

    @Test
    void t08PayAcceptedAfterLock() {
        CourseEnrollment course = reach("a", Status.LOCKED);
        assertEquals(PaymentResult.PAID, course.pay("a", true, UNLOCK));
        assertEquals(Status.ENROLLED, course.getStatus("a"));
        assertEquals(0, course.getFailedAttempts("a"));
        assertTrue(course.getAuditLog().contains("UNLOCKED:a"));
    }

    @Test
    void t09PayRejectedAfterLock() {
        CourseEnrollment course = reach("a", Status.LOCKED);
        assertEquals(PaymentResult.LOCKED, course.pay("a", false, UNLOCK));
        assertEquals(Status.LOCKED, course.getStatus("a"));
        assertEquals(4, course.getFailedAttempts("a"));
        assertEquals(UNLOCK + 15, course.getLockedUntil("a"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void t10CancelPending(int failures) {
        CourseEnrollment course = reach("a", Status.PENDING_PAYMENT);
        fail(course, "a", failures);
        course.register(valid("b"), NOW);
        assertEquals(CancelResult.CANCELLED, course.cancel("a"));
        assertEquals(Status.CANCELLED, course.getStatus("a"));
        assertEquals(Status.WAITLISTED, course.getStatus("b"));
        assertEquals("CANCELLED:a", course.getAuditLog().get(course.getAuditLog().size() - 1));
    }

    @Test
    void t11CancelEnrolled() {
        CourseEnrollment course = reach("a", Status.ENROLLED);
        course.register(valid("b"), NOW);
        course.register(valid("c"), NOW);
        assertEquals(CancelResult.REFUNDED, course.cancel("a"));
        assertEquals(Status.CANCELLED, course.getStatus("a"));
        assertEquals(Status.PENDING_PAYMENT, course.getStatus("b"));
        assertEquals(Status.WAITLISTED, course.getStatus("c"));
        assertEquals(List.of("c"), course.getWaitlistSnapshot());
    }

    @Test
    void t12CancelWaitlisted() {
        CourseEnrollment course = reach("b", Status.WAITLISTED);
        assertEquals(CancelResult.CANCELLED, course.cancel("b"));
        assertEquals(Status.CANCELLED, course.getStatus("b"));
        assertEquals(List.of(), course.getWaitlistSnapshot());
    }

    @Test
    void t13PromoteFirstWaitlisted() {
        CourseEnrollment course = reach("a", Status.ENROLLED);
        course.register(valid("b"), NOW);
        course.register(valid("c"), NOW);
        course.cancel("b");
        course.cancel("a");
        assertEquals(Status.PENDING_PAYMENT, course.getStatus("c"));
        assertEquals(0, course.getFailedAttempts("c"));
        assertTrue(course.getAuditLog().contains("PROMOTED:c"));
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"PENDING_PAYMENT", "WAITLISTED", "ENROLLED", "LOCKED", "CANCELLED", "REJECTED"})
    void illegalRegister(Status state) {
        CourseEnrollment course = reach("a", state);
        assertEquals(RegistrationResult.ALREADY_PROCESSED, course.register(valid("a"), NOW));
        assertEquals(state, course.getStatus("a"));
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"WAITLISTED", "ENROLLED", "CANCELLED", "REJECTED"})
    void illegalPay(Status state) {
        CourseEnrollment course = reach("a", state);
        assertEquals(PaymentResult.NOT_PAYABLE, course.pay("a", true, NOW));
        assertEquals(state, course.getStatus("a"));
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"LOCKED", "CANCELLED", "REJECTED"})
    void illegalCancel(Status state) {
        CourseEnrollment course = reach("a", state);
        assertEquals(CancelResult.NOT_CANCELLABLE, course.cancel("a"));
        assertEquals(state, course.getStatus("a"));
    }

    @Test
    void illegalUnknownId() {
        CourseEnrollment course = single();
        assertEquals(PaymentResult.NOT_PAYABLE, course.pay("x", true, NOW));
        assertEquals(CancelResult.NOT_CANCELLABLE, course.cancel("x"));
        assertNull(course.getStatus("x"));
    }

    @Test
    void pairLockThenFailAfterExpiry() {
        CourseEnrollment course = reach("a", Status.PENDING_PAYMENT);
        fail(course, "a", 2);
        assertEquals(PaymentResult.LOCKED, course.pay("a", false, NOW));
        assertEquals(PaymentResult.LOCKED, course.pay("a", false, UNLOCK));
        assertEquals(Status.LOCKED, course.getStatus("a"));
        assertEquals(4, course.getFailedAttempts("a"));
        assertEquals(UNLOCK + 15, course.getLockedUntil("a"));
    }

    @Test
    void pairPayDuringLockThenAtExpiry() {
        CourseEnrollment course = reach("a", Status.LOCKED);
        assertEquals(PaymentResult.LOCKED, course.pay("a", true, UNLOCK - 1));
        assertEquals(PaymentResult.PAID, course.pay("a", true, UNLOCK));
        assertEquals(Status.ENROLLED, course.getStatus("a"));
        assertEquals(0, course.getFailedAttempts("a"));
    }

    @Test
    void pairPromotedThenCancelled() {
        CourseEnrollment course = reach("a", Status.ENROLLED);
        course.register(valid("b"), NOW);
        course.register(valid("c"), NOW);
        course.cancel("a");
        assertEquals(Status.PENDING_PAYMENT, course.getStatus("b"));
        assertEquals(CancelResult.CANCELLED, course.cancel("b"));
        assertEquals(Status.WAITLISTED, course.getStatus("c"));
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(valid("d"), NOW));
    }
}
