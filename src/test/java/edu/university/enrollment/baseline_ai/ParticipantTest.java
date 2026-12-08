package edu.university.enrollment.baseline_ai;

import edu.university.enrollment.Participant;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ParticipantTest {

    @Test
    void constructorStoresAllFields() {
        Participant p = new Participant("p1", 25, 2, false, true);
        assertEquals("p1", p.getId());
        assertEquals(25, p.getAge());
        assertEquals(2, p.getCompletedCourses());
        assertFalse(p.isBlacklisted());
        assertTrue(p.hasPassedPlacementTest());
    }

    @Test
    void constructorTrimsId() {
        Participant p = new Participant("  p1  ", 25, 0, false, false);
        assertEquals("p1", p.getId());
    }

    @Test
    void constructorRejectsNullId() {
        assertThrows(NullPointerException.class, () -> new Participant(null, 25, 0, false, false));
    }

    @Test
    void maximumDiscountIsFiveForNewParticipant() {
        Participant p = new Participant("p1", 25, 0, false, false);
        assertEquals(5, p.getMaximumDiscountPercent());
    }

    @Test
    void maximumDiscountIsFifteenForReturningParticipant() {
        Participant p = new Participant("p1", 25, 3, false, false);
        assertEquals(15, p.getMaximumDiscountPercent());
    }

    @Test
    void nonAdvancedCourseHasNoPrerequisite() {
        Participant p = new Participant("p1", 25, 0, false, false);
        assertTrue(p.satisfiesCoursePrerequisite(false));
    }

    @Test
    void advancedCourseRequiresPlacementTest() {
        Participant passed = new Participant("p1", 25, 0, false, true);
        Participant failed = new Participant("p2", 25, 0, false, false);
        assertTrue(passed.satisfiesCoursePrerequisite(true));
        assertFalse(failed.satisfiesCoursePrerequisite(true));
    }
}
