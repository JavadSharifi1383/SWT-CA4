package edu.university.enrollment.baseline_ai;

import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScholarshipParticipantTest {

    @Test
    void constructorStoresScholarshipFields() {
        ScholarshipParticipant s = new ScholarshipParticipant("s1", 20, 1, false, true, 40, true);
        assertEquals("s1", s.getId());
        assertEquals(40, s.getScholarshipPercent());
        assertTrue(s.hasPrerequisiteWaiver());
    }

    @Test
    void maximumDiscountUsesScholarshipWhenHigher() {
        ScholarshipParticipant s = new ScholarshipParticipant("s1", 20, 0, false, false, 50, false);
        assertEquals(50, s.getMaximumDiscountPercent());
    }

    @Test
    void maximumDiscountUsesBaseWhenScholarshipLower() {
        ScholarshipParticipant s = new ScholarshipParticipant("s1", 20, 2, false, false, 10, false);
        assertEquals(15, s.getMaximumDiscountPercent());
    }

    @Test
    void waiverSatisfiesAdvancedPrerequisite() {
        ScholarshipParticipant s = new ScholarshipParticipant("s1", 20, 0, false, false, 30, true);
        assertTrue(s.satisfiesCoursePrerequisite(true));
    }

    @Test
    void noWaiverAndNoPlacementFailsAdvancedPrerequisite() {
        ScholarshipParticipant s = new ScholarshipParticipant("s1", 20, 0, false, false, 30, false);
        assertFalse(s.satisfiesCoursePrerequisite(true));
    }

    @Test
    void placementTestSatisfiesAdvancedPrerequisite() {
        ScholarshipParticipant s = new ScholarshipParticipant("s1", 20, 0, false, true, 30, false);
        assertTrue(s.satisfiesCoursePrerequisite(true));
    }
}
