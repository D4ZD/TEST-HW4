package edu.university.enrollment.whitebox;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static edu.university.enrollment.CourseEnrollment.RegistrationResult.*;
import static org.junit.jupiter.api.Assertions.*;

class ValidationEdgePairTest {
    @ParameterizedTest(name = "{0}: {8}")
    @CsvSource(value = {
        "P01| |20|0|false|true|regular|0|EMPTY_ID",
        "P02|p|15|0|false|true|regular|0|AGE_OUT_OF_RANGE",
        "P03|p|101|0|false|true|regular|0|AGE_OUT_OF_RANGE",
        "P04|p|20|0|true|true|regular|0|BLACKLISTED",
        "P05|p|20|-1|false|true|regular|0|INVALID_HISTORY",
        "P06|p|20|0|false|false|regular|0|PREREQUISITE",
        "P07|p|20|0|false|true|regular|0|OK",
        "P08|s|20|0|false|true|scholar|-1|INVALID_SCHOLARSHIP",
        "P09|s|20|0|false|true|scholar|101|INVALID_SCHOLARSHIP",
        "P10|s|20|0|false|true|scholar|40|OK"
    }, delimiter = '|', emptyValue = "")
    void coversValidationPath(String path, String id, int age, int history, boolean blacklisted,
                             boolean passed, String type, int scholarship, String outcome) {
        String participantId = id == null ? "" : id;
        Participant participant = type.equals("regular")
                ? new Participant(participantId, age, history, blacklisted, passed)
                : new ScholarshipParticipant(participantId, age, history, blacklisted, passed, scholarship, false);
        CourseEnrollment course = new CourseEnrollment(1, 1000, true);

        if (outcome.equals("OK")) {
            assertEquals(PAYMENT_REQUIRED, course.register(participant, 0), path);
        } else {
            assertEquals(REJECTED, course.register(participant, 0), path);
            assertEquals("REJECTED:" + participantId + ":" + outcome, course.getAuditLog().get(0), path);
        }
    }
}
