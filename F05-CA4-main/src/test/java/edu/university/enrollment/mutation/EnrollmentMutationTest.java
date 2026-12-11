package edu.university.enrollment.mutation;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static edu.university.enrollment.CourseEnrollment.*;
import static org.junit.jupiter.api.Assertions.*;

class EnrollmentMutationTest {
    @Test
    void waitlistedRegistrationAuditsExactlyOneEvent() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(person("p"), 0);
        assertEquals(RegistrationResult.WAITLISTED, course.register(person("q"), 1));
        assertEquals(List.of("PAYMENT_REQUIRED:p:950:0", "WAITLISTED:q"), course.getAuditLog());
    }

    @Test
    void refundAndCancellationRecordCorrectAuditMessages() {
        CourseEnrollment course = new CourseEnrollment(2, 1000, false);
        course.register(person("p"), 0);
        course.register(person("q"), 0);
        assertEquals(PaymentResult.PAID, course.pay("p", true, 1));
        assertEquals(CancelResult.REFUNDED, course.cancel("p"));
        assertEquals(CancelResult.CANCELLED, course.cancel("q"));
        assertEquals(List.of("PAYMENT_REQUIRED:p:950:0", "PAYMENT_REQUIRED:q:950:0",
                "PAYMENT_ACCEPTED:p", "REFUNDED:p", "CANCELLED:q"), course.getAuditLog());
    }

    @Test
    void pendingPaymentDoesNotRunUnlockLogic() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(person("p"), -2);
        assertEquals(PaymentResult.PAID, course.pay("p", true, -1));
        assertEquals(Status.ENROLLED, course.getStatus("p"));
        assertEquals(List.of("PAYMENT_REQUIRED:p:950:-2", "PAYMENT_ACCEPTED:p"), course.getAuditLog());
    }

    @Test
    void scholarshipOverrideReturnsHigherOfBaseDiscountAndScholarship() {
        Participant discounted = new ScholarshipParticipant("s", 31, 0, false, false, 60, true);
        Participant experienced = new ScholarshipParticipant("e", 31, 1, false, false, 4, false);
        assertEquals(60, discounted.getMaximumDiscountPercent());
        assertEquals(15, experienced.getMaximumDiscountPercent());
    }

    @Test
    void promotionAppearsAfterRefundInAuditLog() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(person("p"), 0);
        course.pay("p", true, 1);
        course.register(person("q"), 2);
        assertEquals(CancelResult.REFUNDED, course.cancel("p"));
        assertEquals(List.of("PAYMENT_REQUIRED:p:950:0", "PAYMENT_ACCEPTED:p", "WAITLISTED:q",
                "REFUNDED:p", "PROMOTED:q"), course.getAuditLog());
    }

    @Test
    void waiverGetterExposesBothValues() {
        ScholarshipParticipant granted = new ScholarshipParticipant("s", 25, 0, false, false, 0, true);
        ScholarshipParticipant denied = new ScholarshipParticipant("n", 25, 0, false, false, 0, false);
        assertTrue(granted.hasPrerequisiteWaiver());
        assertFalse(denied.hasPrerequisiteWaiver());
    }

    private static Participant person(String id) {
        return new Participant(id, 24, 0, false, false);
    }
}
