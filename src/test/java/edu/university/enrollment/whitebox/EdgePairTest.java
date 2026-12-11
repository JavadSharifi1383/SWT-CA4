package edu.university.enrollment.whitebox;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.CourseEnrollment.RegistrationResult;
import edu.university.enrollment.CourseEnrollment.Status;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EdgePairTest {

    private static final long NOW = 0L;

    // Every test receives a new course with capacity 10, price 1000, and advanced=true.
    private void assertRejected(Participant p, String reason) {
        CourseEnrollment course = new CourseEnrollment(10, 1000, true);
        assertEquals(RegistrationResult.REJECTED, course.register(p, NOW));
        assertEquals(Status.REJECTED, course.getStatus(p.getId()));
        assertEquals(List.of("REJECTED:" + p.getId() + ":" + reason), course.getAuditLog());
    }

    private void assertAccepted(Participant p, long expectedAmount) {
        CourseEnrollment course = new CourseEnrollment(10, 1000, true);
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(p, NOW));
        assertEquals(Status.PENDING_PAYMENT, course.getStatus(p.getId()));
        assertEquals(expectedAmount, course.getPayableAmount(p.getId()));
        assertEquals(List.of("PAYMENT_REQUIRED:" + p.getId() + ":" + expectedAmount + ":" + NOW),
                course.getAuditLog());
    }

    @Test
    void tp01_emptyId() {
        // TP1: 0 -> 1 -> 10 -> 17; TR01, TR19
        assertRejected(new Participant("", 25, 0, false, true), "EMPTY_ID");
    }

    @Test
    void tp02_ageBelowMinimum() {
        // TP2: 0 -> 1 -> 2 -> 11 -> 17; TR02, TR03, TR20
        assertRejected(new Participant("P1", 15, 0, false, true), "AGE_OUT_OF_RANGE");
    }

    @Test
    void tp03_ageAboveMaximum() {
        // TP3: 0 -> 1 -> 2 -> 3 -> 11 -> 17; TR02, TR04, TR05, TR21
        assertRejected(new Participant("P1", 101, 0, false, true), "AGE_OUT_OF_RANGE");
    }

    @Test
    void tp04_blacklisted() {
        // TP4: 0 -> 1 -> 2 -> 3 -> 4 -> 12 -> 17; TR02, TR04, TR06, TR07, TR22
        assertRejected(new Participant("P1", 25, 0, true, true), "BLACKLISTED");
    }

    @Test
    void tp05_negativeHistory() {
        // TP5: 0 -> 1 -> 2 -> 3 -> 4 -> 5 -> 13 -> 17; TR02, TR04, TR06, TR08, TR09, TR23
        assertRejected(new Participant("P1", 25, -1, false, true), "INVALID_HISTORY");
    }

    @Test
    void tp06_prerequisiteFailed() {
        // TP6: 0 -> 1 -> 2 -> 3 -> 4 -> 5 -> 6 -> 14 -> 17
        // TR02, TR04, TR06, TR08, TR10, TR11, TR24
        assertRejected(new Participant("P1", 25, 0, false, false), "PREREQUISITE");
    }

    @Test
    void tp07_validRegularParticipant() {
        // TP7: 0 -> 1 -> 2 -> 3 -> 4 -> 5 -> 6 -> 7 -> 16 -> 17
        // TR02, TR04, TR06, TR08, TR10, TR12, TR14, TR27
        assertAccepted(new Participant("P1", 25, 0, false, true), 950L);
    }

    @Test
    void tp08_negativeScholarshipPercent() {
        // TP8: 0 -> 1 -> 2 -> 3 -> 4 -> 5 -> 6 -> 7 -> 8 -> 15 -> 17
        // TR02, TR04, TR06, TR08, TR10, TR12, TR13, TR15, TR25
        assertRejected(new ScholarshipParticipant("P1", 25, 0, false, true, -1, false),
                "INVALID_SCHOLARSHIP");
    }

    @Test
    void tp09_scholarshipPercentAboveMaximum() {
        // TP9: 0 -> 1 -> 2 -> 3 -> 4 -> 5 -> 6 -> 7 -> 8 -> 9 -> 15 -> 17
        // TR02, TR04, TR06, TR08, TR10, TR12, TR13, TR16, TR17, TR26
        assertRejected(new ScholarshipParticipant("P1", 25, 0, false, true, 101, false),
                "INVALID_SCHOLARSHIP");
    }

    @Test
    void tp10_validScholarshipParticipant() {
        // TP10: 0 -> 1 -> 2 -> 3 -> 4 -> 5 -> 6 -> 7 -> 8 -> 9 -> 16 -> 17
        // TR02, TR04, TR06, TR08, TR10, TR12, TR13, TR16, TR18, TR28
        assertAccepted(new ScholarshipParticipant("P1", 25, 0, false, true, 50, false), 500L);
    }
}
