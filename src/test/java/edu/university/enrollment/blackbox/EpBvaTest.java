package edu.university.enrollment.blackbox;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.CourseEnrollment.PaymentResult;
import edu.university.enrollment.CourseEnrollment.RegistrationResult;
import edu.university.enrollment.CourseEnrollment.Status;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EpBvaTest {

    private static final long NOW = 100;

    private static CourseEnrollment course() {
        return new CourseEnrollment(5, 1000, false);
    }

    private static Participant valid(String id) {
        return new Participant(id, 25, 0, false, false);
    }

    private static String lastAudit(CourseEnrollment course) {
        List<String> log = course.getAuditLog();
        return log.get(log.size() - 1);
    }

    @ParameterizedTest
    @CsvSource({"0, false", "1, true", "2, true"})
    void capacity(int capacity, boolean accepted) {
        if (accepted) {
            assertEquals(capacity, new CourseEnrollment(capacity, 1000, false).getCapacity());
        } else {
            assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(capacity, 1000, false));
        }
    }

    @ParameterizedTest
    @CsvSource({"-1, false", "0, true", "1, true"})
    void basePrice(long basePrice, boolean accepted) {
        if (accepted) {
            assertEquals(basePrice, new CourseEnrollment(1, basePrice, false).calculatePayableAmount(valid("a")));
        } else {
            assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(1, basePrice, false));
        }
    }

    @Test
    void nullId() {
        assertThrows(NullPointerException.class, () -> new Participant(null, 25, 0, false, false));
    }

    @ParameterizedTest
    @CsvSource({"'', REJECTED", "'   ', REJECTED", "a, PAYMENT_REQUIRED"})
    void id(String id, RegistrationResult expected) {
        CourseEnrollment course = course();
        assertEquals(expected, course.register(valid(id), NOW));
        if (expected == RegistrationResult.REJECTED) {
            assertEquals("REJECTED::EMPTY_ID", lastAudit(course));
        }
    }

    @ParameterizedTest
    @CsvSource({"15, REJECTED", "16, PAYMENT_REQUIRED", "17, PAYMENT_REQUIRED",
            "99, PAYMENT_REQUIRED", "100, PAYMENT_REQUIRED", "101, REJECTED"})
    void age(int age, RegistrationResult expected) {
        CourseEnrollment course = course();
        assertEquals(expected, course.register(new Participant("a", age, 0, false, false), NOW));
        if (expected == RegistrationResult.REJECTED) {
            assertEquals("REJECTED:a:AGE_OUT_OF_RANGE", lastAudit(course));
        }
    }

    @ParameterizedTest
    @CsvSource({"true, REJECTED", "false, PAYMENT_REQUIRED"})
    void blacklist(boolean blacklisted, RegistrationResult expected) {
        CourseEnrollment course = course();
        assertEquals(expected, course.register(new Participant("a", 25, 0, blacklisted, false), NOW));
        if (expected == RegistrationResult.REJECTED) {
            assertEquals("REJECTED:a:BLACKLISTED", lastAudit(course));
        }
    }

    @ParameterizedTest
    @CsvSource({"-1, REJECTED", "0, PAYMENT_REQUIRED", "1, PAYMENT_REQUIRED"})
    void history(int completed, RegistrationResult expected) {
        CourseEnrollment course = course();
        assertEquals(expected, course.register(new Participant("a", 25, completed, false, false), NOW));
        if (expected == RegistrationResult.REJECTED) {
            assertEquals("REJECTED:a:INVALID_HISTORY", lastAudit(course));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "false, false, false, false, PAYMENT_REQUIRED",
            "true, false, false, false, REJECTED",
            "true, false, true, false, PAYMENT_REQUIRED",
            "true, true, false, true, PAYMENT_REQUIRED",
            "true, true, false, false, REJECTED"})
    void prerequisite(boolean advanced, boolean scholarship, boolean placement, boolean waiver,
                      RegistrationResult expected) {
        CourseEnrollment course = new CourseEnrollment(5, 1000, advanced);
        Participant p = scholarship
                ? new ScholarshipParticipant("a", 25, 0, false, placement, 0, waiver)
                : new Participant("a", 25, 0, false, placement);
        assertEquals(expected, course.register(p, NOW));
        if (expected == RegistrationResult.REJECTED) {
            assertEquals("REJECTED:a:PREREQUISITE", lastAudit(course));
        }
    }

    @ParameterizedTest
    @CsvSource({"-1, REJECTED", "0, PAYMENT_REQUIRED", "1, PAYMENT_REQUIRED",
            "99, PAYMENT_REQUIRED", "100, PAYMENT_REQUIRED", "101, REJECTED"})
    void scholarshipRange(int percent, RegistrationResult expected) {
        CourseEnrollment course = course();
        assertEquals(expected,
                course.register(new ScholarshipParticipant("a", 25, 0, false, false, percent, false), NOW));
        if (expected == RegistrationResult.REJECTED) {
            assertEquals("REJECTED:a:INVALID_SCHOLARSHIP", lastAudit(course));
        }
    }

    @Test
    void firstInvalidWins() {
        CourseEnrollment course = course();
        assertEquals(RegistrationResult.REJECTED, course.register(new Participant("a", 10, 0, true, false), NOW));
        assertEquals("REJECTED:a:AGE_OUT_OF_RANGE", lastAudit(course));
    }

    @Test
    void duplicateId() {
        CourseEnrollment afterReject = course();
        afterReject.register(new Participant("a", 10, 0, false, false), NOW);
        assertEquals(RegistrationResult.ALREADY_PROCESSED, afterReject.register(valid("a"), NOW));
        assertEquals(Status.REJECTED, afterReject.getStatus("a"));

        CourseEnrollment afterCancel = course();
        afterCancel.register(valid("a"), NOW);
        afterCancel.cancel("a");
        assertEquals(RegistrationResult.ALREADY_PROCESSED, afterCancel.register(valid("a"), NOW));
        assertEquals(Status.CANCELLED, afterCancel.getStatus("a"));

        CourseEnrollment trimmed = course();
        trimmed.register(valid("a"), NOW);
        assertEquals(RegistrationResult.ALREADY_PROCESSED, trimmed.register(valid(" a "), NOW));
    }

    @Test
    void capacityBoundary() {
        CourseEnrollment course = new CourseEnrollment(2, 1000, false);
        course.register(valid("a"), NOW);
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(valid("b"), NOW));
        assertEquals(RegistrationResult.WAITLISTED, course.register(valid("c"), NOW));
        assertEquals(List.of("c"), course.getWaitlistSnapshot());
    }

    @ParameterizedTest
    @CsvSource({"0, 950", "1, 850"})
    void regularPrice(int completed, long expected) {
        assertEquals(expected, course().calculatePayableAmount(new Participant("a", 25, completed, false, false)));
    }

    @ParameterizedTest
    @CsvSource({"29, 750", "30, 750", "31, 850"})
    void loyaltyAge(int age, long expected) {
        assertEquals(expected, course().calculatePayableAmount(new Participant("a", age, 1, false, true)));
    }

    @Test
    void scholarLoyalty() {
        assertEquals(750, course().calculatePayableAmount(
                new ScholarshipParticipant("a", 40, 1, false, true, 0, false)));
    }

    @ParameterizedTest
    @CsvSource({"14, 850", "15, 850", "16, 840"})
    void scholarVsBase(int percent, long expected) {
        assertEquals(expected, course().calculatePayableAmount(
                new ScholarshipParticipant("a", 25, 1, false, false, percent, false)));
    }

    @ParameterizedTest
    @CsvSource({"89, 10", "90, 0", "91, 0"})
    void discountCap(int percent, long expected) {
        assertEquals(expected, course().calculatePayableAmount(
                new ScholarshipParticipant("a", 25, 1, false, true, percent, false)));
    }

    @ParameterizedTest
    @CsvSource({"-20, 950", "150, 0"})
    void percentOutOfRange(int percent, long expected) {
        assertEquals(expected, course().calculatePayableAmount(
                new ScholarshipParticipant("a", 25, 0, false, false, percent, false)));
    }

    @Test
    void rounding() {
        assertEquals(950, new CourseEnrollment(1, 999, false).calculatePayableAmount(valid("a")));
    }

    @ParameterizedTest
    @CsvSource({"2, FAILED", "3, LOCKED", "4, LOCKED"})
    void failedAttempts(int failures, PaymentResult expected) {
        CourseEnrollment course = course();
        course.register(valid("a"), NOW);
        PaymentResult result = null;
        for (int i = 1; i <= failures; i++) {
            result = course.pay("a", false, i <= 3 ? NOW : NOW + 15);
        }
        assertEquals(expected, result);
        assertEquals(failures, course.getFailedAttempts("a"));
    }

    @ParameterizedTest
    @CsvSource({"-1, LOCKED, LOCKED", "0, PAID, ENROLLED", "1, PAID, ENROLLED"})
    void lockExpiry(long offset, PaymentResult expected, Status status) {
        CourseEnrollment course = course();
        course.register(valid("a"), NOW);
        for (int i = 0; i < 3; i++) {
            course.pay("a", false, NOW);
        }
        long lockedUntil = course.getLockedUntil("a");
        assertEquals(NOW + 15, lockedUntil);
        assertEquals(expected, course.pay("a", true, lockedUntil + offset));
        assertEquals(status, course.getStatus("a"));
    }

    @Test
    void unknownId() {
        CourseEnrollment course = course();
        assertEquals(PaymentResult.NOT_PAYABLE, course.pay("x", true, NOW));
        assertEquals(null, course.getStatus("x"));
    }
}
