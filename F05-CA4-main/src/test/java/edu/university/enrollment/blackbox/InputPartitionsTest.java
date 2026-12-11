package edu.university.enrollment.blackbox;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static edu.university.enrollment.CourseEnrollment.RegistrationResult.*;
import static org.junit.jupiter.api.Assertions.*;

class InputPartitionsTest {
    @ParameterizedTest
    @CsvSource({"0,0,false", "1,0,true", "2,0,true", "1,-1,false", "1,1,true", "-1,0,false"})
    void constructorBoundaries(int capacity, long price, boolean valid) {
        if (valid) {
            CourseEnrollment course = new CourseEnrollment(capacity, price, false);
            assertEquals(capacity, course.getCapacity());
            assertEquals(price, course.calculatePayableAmount(person("p", 24, 0, false, false)));
        } else {
            assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(capacity, price, false));
        }
    }

    @ParameterizedTest
    @CsvSource(value = {"15|AGE_OUT_OF_RANGE", "16|OK", "17|OK", "99|OK", "100|OK", "101|AGE_OUT_OF_RANGE"},
            delimiter = '|')
    void ageBoundaries(int age, String outcome) {
        assertRegistration(new CourseEnrollment(1, 1000, false), person("p", age, 0, false, false), outcome);
    }

    @ParameterizedTest
    @CsvSource({"-1,INVALID_HISTORY,950", "0,OK,950", "1,OK,750", "2,OK,750"})
    void historyBoundaries(int history, String outcome, long price) {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        Participant participant = person("p", 30, history, false, true);
        assertRegistration(course, participant, outcome);
        assertEquals(price, course.calculatePayableAmount(participant));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "\u2003"})
    void blankIdsAreRejected(String id) {
        assertRegistration(new CourseEnrollment(1, 1000, false), person(id, 20, 0, false, false), "EMPTY_ID");
    }

    @Test
    void nullAndNormalizedIds() {
        CourseEnrollment course = new CourseEnrollment(2, 1000, false);
        assertThrows(NullPointerException.class, () -> person(null, 20, 0, false, false));
        assertThrows(NullPointerException.class, () -> course.register(null, 0));
        assertThrows(NullPointerException.class, () -> course.calculatePayableAmount(null));
        assertEquals(PAYMENT_REQUIRED, course.register(person("  p  ", 20, 0, false, false), 0));
        assertEquals(ALREADY_PROCESSED, course.register(person("p", 20, 0, false, false), 0));
        assertEquals(List.of("PAYMENT_REQUIRED:p:950:0"), course.getAuditLog());
    }

    @ParameterizedTest
    @CsvSource({
        "false,false,false,regular,OK", "false,true,false,regular,OK",
        "true,false,false,regular,PREREQUISITE", "true,true,false,regular,OK",
        "false,false,false,scholar,OK", "false,false,true,scholar,OK",
        "false,true,false,scholar,OK", "false,true,true,scholar,OK",
        "true,false,false,scholar,PREREQUISITE", "true,false,true,scholar,OK",
        "true,true,false,scholar,OK", "true,true,true,scholar,OK"
    })
    void prerequisitesByCourseTypeAndWaiver(boolean advanced, boolean passed, boolean waiver,
                                          String type, String outcome) {
        Participant participant = type.equals("regular")
                ? person("p", 20, 0, false, passed)
                : new ScholarshipParticipant("p", 20, 0, false, passed, 40, waiver);
        assertRegistration(new CourseEnrollment(1, 1000, advanced), participant, outcome);
    }

    @Test
    void blacklistTakesPriorityOverInvalidHistoryAndPrerequisite() {
        assertRegistration(new CourseEnrollment(1, 1000, true), person("p", 20, -1, true, false), "BLACKLISTED");
    }

    @ParameterizedTest
    @CsvSource({"-1,INVALID_SCHOLARSHIP", "0,OK", "1,OK", "99,OK", "100,OK", "101,INVALID_SCHOLARSHIP"})
    void scholarshipValidationBoundaries(int percent, String outcome) {
        Participant scholar = new ScholarshipParticipant("s", 30, 0, false, false, percent, false);
        assertRegistration(new CourseEnrollment(1, 1000, false), scholar, outcome);
    }

    @ParameterizedTest
    @CsvSource({"29,750,500", "30,750,500", "31,850,500"})
    void loyaltyAgeDependsOnParticipantType(int age, long regularPrice, long scholarPrice) {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        assertEquals(regularPrice, course.calculatePayableAmount(person("p", age, 1, false, true)));
        assertEquals(scholarPrice, course.calculatePayableAmount(
                new ScholarshipParticipant("s", age, 1, false, true, 40, false)));
    }

    @ParameterizedTest
    @CsvSource({
        "4,0,false,950", "5,0,false,950", "6,0,false,940",
        "14,1,false,850", "15,1,false,850", "16,1,false,840",
        "89,1,true,10", "90,1,true,0", "91,1,true,0", "101,1,true,0"
    })
    void scholarshipPricingBoundaries(int percent, int history, boolean passed, long expected) {
        Participant scholar = new ScholarshipParticipant("s", 40, history, false, passed, percent, false);
        assertEquals(expected, new CourseEnrollment(1, 1000, false).calculatePayableAmount(scholar));
    }

    @Test
    void discountsUseIntegerDivision() {
        assertEquals(96, new CourseEnrollment(1, 101, false)
                .calculatePayableAmount(person("p", 30, 0, false, false)));
    }

    private static void assertRegistration(CourseEnrollment course, Participant participant, String outcome) {
        String id = participant.getId();
        if (outcome.equals("OK")) {
            assertEquals(PAYMENT_REQUIRED, course.register(participant, 10));
            return;
        }

        assertEquals(REJECTED, course.register(participant, 10));
        assertEquals(CourseEnrollment.Status.REJECTED, course.getStatus(id));
        assertEquals(0, course.getPayableAmount(id));
        assertEquals(List.of("REJECTED:" + id + ":" + outcome), course.getAuditLog());
    }

    private static Participant person(String id, int age, int history, boolean blacklisted, boolean passed) {
        return new Participant(id, age, history, blacklisted, passed);
    }
}
