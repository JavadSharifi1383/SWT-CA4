package edu.university.enrollment.blackbox;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.CourseEnrollment.PaymentResult;
import edu.university.enrollment.CourseEnrollment.RegistrationResult;
import edu.university.enrollment.CourseEnrollment.Status;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.stream.Stream;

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

    @Test
    void capacityInvalid() {
        assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(0, 1000, false));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void capacityValid(int capacity) {
        assertEquals(capacity, new CourseEnrollment(capacity, 1000, false).getCapacity());
    }

    @Test
    void basePriceInvalid() {
        assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(1, -1, false));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1})
    void basePriceValid(long basePrice) {
        assertEquals(basePrice, new CourseEnrollment(1, basePrice, false).calculatePayableAmount(valid("a")));
    }

    @Test
    void nullId() {
        assertThrows(NullPointerException.class, () -> new Participant(null, 25, 0, false, false));
    }

    @ParameterizedTest
    @CsvSource({"'', REJECTED, REJECTED::EMPTY_ID", "'   ', REJECTED, REJECTED::EMPTY_ID",
            "a, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:950:100"})
    void id(String id, RegistrationResult expected, String audit) {
        CourseEnrollment course = course();
        assertEquals(expected, course.register(valid(id), NOW));
        assertEquals(audit, lastAudit(course));
    }

    @ParameterizedTest
    @CsvSource({"15, REJECTED, REJECTED:a:AGE_OUT_OF_RANGE", "16, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:950:100",
            "17, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:950:100", "99, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:950:100",
            "100, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:950:100", "101, REJECTED, REJECTED:a:AGE_OUT_OF_RANGE"})
    void age(int age, RegistrationResult expected, String audit) {
        CourseEnrollment course = course();
        assertEquals(expected, course.register(new Participant("a", age, 0, false, false), NOW));
        assertEquals(audit, lastAudit(course));
    }

    @ParameterizedTest
    @CsvSource({"true, REJECTED, REJECTED:a:BLACKLISTED", "false, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:950:100"})
    void blacklist(boolean blacklisted, RegistrationResult expected, String audit) {
        CourseEnrollment course = course();
        assertEquals(expected, course.register(new Participant("a", 25, 0, blacklisted, false), NOW));
        assertEquals(audit, lastAudit(course));
    }

    @ParameterizedTest
    @CsvSource({"-1, REJECTED, REJECTED:a:INVALID_HISTORY", "0, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:950:100",
            "1, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:850:100"})
    void history(int completed, RegistrationResult expected, String audit) {
        CourseEnrollment course = course();
        assertEquals(expected, course.register(new Participant("a", 25, completed, false, false), NOW));
        assertEquals(audit, lastAudit(course));
    }

    static Stream<Arguments> prerequisiteCases() {
        return Stream.of(
                Arguments.of(false, new Participant("a", 25, 0, false, false), "PAYMENT_REQUIRED:a:950:100"),
                Arguments.of(true, new Participant("a", 25, 0, false, false), "REJECTED:a:PREREQUISITE"),
                Arguments.of(true, new Participant("a", 25, 0, false, true), "PAYMENT_REQUIRED:a:950:100"),
                Arguments.of(true, new ScholarshipParticipant("a", 25, 0, false, false, 0, true),
                        "PAYMENT_REQUIRED:a:950:100"),
                Arguments.of(true, new ScholarshipParticipant("a", 25, 0, false, false, 0, false),
                        "REJECTED:a:PREREQUISITE"));
    }

    @ParameterizedTest
    @MethodSource("prerequisiteCases")
    void prerequisite(boolean advanced, Participant participant, String audit) {
        CourseEnrollment course = new CourseEnrollment(5, 1000, advanced);
        course.register(participant, NOW);
        assertEquals(audit, lastAudit(course));
    }

    @ParameterizedTest
    @CsvSource({"-1, REJECTED, REJECTED:a:INVALID_SCHOLARSHIP", "0, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:950:100",
            "1, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:950:100", "99, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:10:100",
            "100, PAYMENT_REQUIRED, PAYMENT_REQUIRED:a:0:100", "101, REJECTED, REJECTED:a:INVALID_SCHOLARSHIP"})
    void scholarshipRange(int percent, RegistrationResult expected, String audit) {
        CourseEnrollment course = course();
        assertEquals(expected,
                course.register(new ScholarshipParticipant("a", 25, 0, false, false, percent, false), NOW));
        assertEquals(audit, lastAudit(course));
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
    @CsvSource({"1, FAILED, 2", "2, LOCKED, 3", "3, LOCKED, 4"})
    void failedAttempts(int earlierFailures, PaymentResult expected, int attempts) {
        CourseEnrollment course = course();
        course.register(valid("a"), NOW);
        for (int i = 0; i < earlierFailures; i++) {
            course.pay("a", false, NOW);
        }
        assertEquals(expected, course.pay("a", false, NOW + 15));
        assertEquals(attempts, course.getFailedAttempts("a"));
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
