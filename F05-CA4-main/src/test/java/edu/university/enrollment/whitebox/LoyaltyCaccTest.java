package edu.university.enrollment.whitebox;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoyaltyCaccTest {
    private final CourseEnrollment course = new CourseEnrollment(1, 1000, false);

    @Test
    void majorACompletedCoursesDeterminesPredicate() {
        assertEquals(950, price(30, 0, true, false)); // F T T F
        assertEquals(750, price(30, 1, true, false)); // T T T F
    }

    @Test
    void majorBPlacementTestDeterminesPredicate() {
        assertEquals(850, price(30, 1, false, false)); // T F T F
        assertEquals(750, price(30, 1, true, false));  // T T T F
    }

    @Test
    void majorCAgeDeterminesPredicateForRegularParticipant() {
        assertEquals(850, price(31, 1, true, false)); // T T F F
        assertEquals(750, price(30, 1, true, false)); // T T T F
    }

    @Test
    void majorDScholarshipTypeDeterminesPredicateForOlderParticipant() {
        assertEquals(850, price(31, 1, true, false)); // T T F F
        assertEquals(750, price(31, 1, true, true));  // T T F T
    }

    private long price(int age, int history, boolean passed, boolean scholar) {
        // A 0% scholarship holds the starting discount equal across participant types.
        Participant participant = scholar
                ? new ScholarshipParticipant("p", age, history, false, passed, 0, false)
                : new Participant("p", age, history, false, passed);
        return course.calculatePayableAmount(participant);
    }
}
