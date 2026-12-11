package edu.university.enrollment.baseline_ai;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;

import static edu.university.enrollment.CourseEnrollment.*;
import static org.junit.jupiter.api.Assertions.*;

class EnrollmentBaselineTest {
    @Test
    void eligibleParticipantCanRegisterAndPay() {
        CourseEnrollment course = new CourseEnrollment(2, 1000, false);
        Participant participant = new Participant("alice", 25, 1, false, true);
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(participant, 10));
        assertEquals(750, course.getPayableAmount("alice"));
        assertEquals(PaymentResult.PAID, course.pay("alice", true, 11));
        assertEquals(Status.ENROLLED, course.getStatus("alice"));
    }

    @Test
    void invalidAgeAndBlacklistAreRejected() {
        CourseEnrollment course = new CourseEnrollment(2, 1000, false);
        assertEquals(RegistrationResult.REJECTED,
                course.register(new Participant("young", 15, 0, false, false), 0));
        assertEquals(RegistrationResult.REJECTED,
                course.register(new Participant("banned", 22, 0, true, true), 0));
    }

    @Test
    void duplicateRegistrationIsRejectedAndFullCourseUsesWaitlist() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        Participant first = new Participant("first", 30, 0, false, false);
        Participant second = new Participant("second", 31, 0, false, false);
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(first, 0));
        assertEquals(RegistrationResult.ALREADY_PROCESSED, course.register(first, 1));
        assertEquals(RegistrationResult.WAITLISTED, course.register(second, 2));
    }

    @Test
    void threeFailedPaymentsLockTheParticipant() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(new Participant("p", 24, 0, false, false), 0);
        assertEquals(PaymentResult.FAILED, course.pay("p", false, 1));
        assertEquals(PaymentResult.FAILED, course.pay("p", false, 2));
        assertEquals(PaymentResult.LOCKED, course.pay("p", false, 3));
        assertEquals(Status.LOCKED, course.getStatus("p"));
    }

    @Test
    void scholarshipWaiverPermitsAdvancedEnrollment() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, true);
        Participant scholar = new ScholarshipParticipant("s", 27, 0, false, false, 60, true);
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(scholar, 0));
        assertEquals(400, course.getPayableAmount("s"));
    }

    @Test
    void cancellationRefundsPaidParticipant() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(new Participant("p", 24, 0, false, false), 0);
        course.pay("p", true, 1);
        assertEquals(CancelResult.REFUNDED, course.cancel("p"));
        assertEquals(Status.CANCELLED, course.getStatus("p"));
    }
}
