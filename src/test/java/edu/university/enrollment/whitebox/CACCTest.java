package edu.university.enrollment.whitebox;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CACCTest {

    // P = A && B && (C || D)
    // A: completedCourses > 0; B: passedPlacementTest
    // C: age <= 30; D: instanceof ScholarshipParticipant
    // Every fixture has the same initial discount (15%).

    private Participant t1() {
        // A=T, B=T, C=F, D=T; P=T
        return new ScholarshipParticipant("P1", 31, 1, false, true, 15, false);
    }

    private Participant t2() {
        // A=F, B=T, C=F, D=T; P=F
        return new ScholarshipParticipant("P1", 31, 0, false, true, 15, false);
    }

    private Participant t3() {
        // A=T, B=F, C=F, D=T; P=F
        return new ScholarshipParticipant("P1", 31, 1, false, false, 15, false);
    }

    private Participant t4() {
        // A=T, B=T, C=T, D=F; P=T
        return new Participant("P1", 30, 1, false, true);
    }

    private Participant t5() {
        // A=T, B=T, C=F, D=F; P=F
        return new Participant("P1", 31, 1, false, true);
    }

    private void assertCaccPair(Participant predicateTrue, Participant predicateFalse) {
        CourseEnrollment course = new CourseEnrollment(10, 1000, false);
        // Verify that the initial discount cannot account for the difference.
        assertEquals(15, predicateTrue.getMaximumDiscountPercent());
        assertEquals(15, predicateFalse.getMaximumDiscountPercent());
        // P=true: 15% + 10% = 25%; P=false: 15%.
        assertEquals(750L, course.calculatePayableAmount(predicateTrue));
        assertEquals(850L, course.calculatePayableAmount(predicateFalse));
    }

    @Test
    void cacc_A_completedCourses() {
        // Major A: T1 (T,T,F,T) vs T2 (F,T,F,T); P: T -> F
        assertCaccPair(t1(), t2());
    }

    @Test
    void cacc_B_placementTest() {
        // Major B: T1 (T,T,F,T) vs T3 (T,F,F,T); P: T -> F
        assertCaccPair(t1(), t3());
    }

    @Test
    void cacc_C_age() {
        // Major C: T4 (T,T,T,F) vs T5 (T,T,F,F); P: T -> F
        assertCaccPair(t4(), t5());
    }

    @Test
    void cacc_D_scholarshipType() {
        // Major D: T1 (T,T,F,T) vs T5 (T,T,F,F); P: T -> F
        assertCaccPair(t1(), t5());
    }
}
