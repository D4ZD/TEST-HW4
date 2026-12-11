package edu.university.enrollment.blackbox;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.Participant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static edu.university.enrollment.CourseEnrollment.*;
import static org.junit.jupiter.api.Assertions.*;

class EnrollmentStateTest {
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void pendingWithAnyAttemptCountAcceptsOrCancels(int failures) {
        CourseEnrollment paid = pendingWithFailures(failures);
        assertEquals(PaymentResult.PAID, paid.pay("p", true, 4));
        assertEquals(Status.ENROLLED, paid.getStatus("p"));
        assertEquals(0, paid.getFailedAttempts("p"));

        CourseEnrollment cancelled = pendingWithFailures(failures);
        assertEquals(CancelResult.CANCELLED, cancelled.cancel("p"));
        assertEquals(Status.CANCELLED, cancelled.getStatus("p"));
        assertEquals(failures, cancelled.getFailedAttempts("p"));
    }

    @ParameterizedTest
    @CsvSource({"14,true,LOCKED,3,15", "14,false,LOCKED,3,15",
                "15,true,ENROLLED,0,15", "16,true,ENROLLED,0,15",
                "15,false,LOCKED,4,30", "16,false,LOCKED,4,31"})
    void lockDeadlineAndRetryTransitions(long minute, boolean accepted, Status expectedStatus,
                                         int attempts, long deadline) {
        CourseEnrollment course = lockedCourse();
        int before = course.getAuditLog().size();
        PaymentResult expectedResult = expectedStatus == Status.ENROLLED ? PaymentResult.PAID : PaymentResult.LOCKED;
        assertEquals(expectedResult, course.pay("p", accepted, minute));
        assertEquals(expectedStatus, course.getStatus("p"));
        assertEquals(attempts, course.getFailedAttempts("p"));
        assertEquals(deadline, course.getLockedUntil("p"));

        List<String> newEvents = course.getAuditLog().subList(before, course.getAuditLog().size());
        if (minute < 15) {
            assertEquals(List.of(), newEvents);
        } else if (accepted) {
            assertEquals(List.of("UNLOCKED:p", "PAYMENT_ACCEPTED:p"), newEvents);
        } else {
            assertEquals(List.of("UNLOCKED:p", "PAYMENT_FAILED:p:4", "LOCKED:p:" + deadline), newEvents);
        }
    }

    @Test
    void expiredLockWithDeclinedPaymentRelocksThenAcceptsAtNewDeadline() {
        CourseEnrollment course = lockedCourse();
        assertEquals(PaymentResult.LOCKED, course.pay("p", false, 15));
        assertEquals(PaymentResult.LOCKED, course.pay("p", true, 29));
        assertEquals(PaymentResult.PAID, course.pay("p", true, 30));
        assertEquals(Status.ENROLLED, course.getStatus("p"));
        assertEquals(0, course.getFailedAttempts("p"));
    }

    @Test
    void activeCountBoundariesIncludeLockedSeats() {
        CourseEnrollment course = new CourseEnrollment(2, 1000, false);
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(person("p"), 0));
        assertEquals(PaymentResult.FAILED, course.pay("p", false, 0));
        assertEquals(PaymentResult.FAILED, course.pay("p", false, 0));
        assertEquals(PaymentResult.LOCKED, course.pay("p", false, 0));
        // One active seat is capacity - 1. Two active seats is capacity.
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(person("q"), 0));
        assertEquals(RegistrationResult.WAITLISTED, course.register(person("r"), 0));
        assertEquals(RegistrationResult.WAITLISTED, course.register(person("s"), 0));
        assertEquals(List.of("r", "s"), course.getWaitlistSnapshot());
    }

    @Test
    void refundedSeatPromotesInFifoOrderAndPromotedParticipantCanPay() {
        CourseEnrollment course = pendingWithFailures(0);
        course.pay("p", true, 0);
        course.register(person("q"), 1);
        course.register(person("r"), 1);
        assertEquals(List.of("q", "r"), course.getWaitlistSnapshot());
        assertEquals(CancelResult.REFUNDED, course.cancel("p"));
        assertEquals(Status.CANCELLED, course.getStatus("p"));
        assertEquals(Status.PENDING_PAYMENT, course.getStatus("q"));
        assertEquals(Status.WAITLISTED, course.getStatus("r"));
        assertEquals(950, course.getPayableAmount("q"));
        assertEquals(List.of("r"), course.getWaitlistSnapshot());
        assertEquals(PaymentResult.PAID, course.pay("q", true, 2));
        assertEquals(CancelResult.REFUNDED, course.cancel("q"));
        assertEquals(Status.PENDING_PAYMENT, course.getStatus("r"));
        assertEquals(List.of(), course.getWaitlistSnapshot());
    }

    @Test
    void cancellingWaitlistedParticipantRemovesItBeforeRefund() {
        CourseEnrollment course = pendingWithFailures(0);
        course.pay("p", true, 0);
        course.register(person("q"), 1);
        course.register(person("r"), 1);
        assertEquals(CancelResult.CANCELLED, course.cancel("q"));
        assertEquals(Status.CANCELLED, course.getStatus("q"));
        assertEquals(List.of("r"), course.getWaitlistSnapshot());
        assertEquals(CancelResult.REFUNDED, course.cancel("p"));
        assertEquals(Status.PENDING_PAYMENT, course.getStatus("r"));
    }

    @Test
    void cancellingPendingSeatLeavesQueueUnchanged() {
        CourseEnrollment course = pendingWithFailures(0);
        course.register(person("q"), 1);
        assertEquals(CancelResult.CANCELLED, course.cancel("p"));
        assertEquals(Status.WAITLISTED, course.getStatus("q"));
        assertEquals(List.of("q"), course.getWaitlistSnapshot());
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(person("r"), 2));
    }

    @Test
    void invalidOperationsOnUnknownIdsLeaveNoSideEffects() {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        for (String id : new String[] {"missing", null}) {
            assertEquals(PaymentResult.NOT_PAYABLE, course.pay(id, true, 0));
            assertEquals(PaymentResult.NOT_PAYABLE, course.pay(id, false, 0));
            assertEquals(CancelResult.NOT_CANCELLABLE, course.cancel(id));
            assertNull(course.getStatus(id));
            assertThrows(IllegalArgumentException.class, () -> course.getPayableAmount(id));
            assertEquals(0, course.getFailedAttempts(id));
            assertEquals(0, course.getLockedUntil(id));
        }
        assertEquals(List.of(), course.getAuditLog());
        assertEquals(List.of(), course.getWaitlistSnapshot());
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"PENDING_PAYMENT", "ENROLLED", "WAITLISTED",
                                               "LOCKED", "CANCELLED", "REJECTED"})
    void duplicateRegistrationPreservesEveryRecordedState(Status state) {
        CourseEnrollment course = courseInState(state);
        List<String> events = List.copyOf(course.getAuditLog());
        List<String> queue = course.getWaitlistSnapshot();
        assertEquals(RegistrationResult.ALREADY_PROCESSED, course.register(person("p"), 99));
        assertEquals(state, course.getStatus("p"));
        assertEquals(events, course.getAuditLog());
        assertEquals(queue, course.getWaitlistSnapshot());
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"ENROLLED", "WAITLISTED", "CANCELLED", "REJECTED"})
    void payIsRejectedOutsidePendingOrLocked(Status state) {
        CourseEnrollment course = courseInState(state);
        List<String> events = List.copyOf(course.getAuditLog());
        assertEquals(PaymentResult.NOT_PAYABLE, course.pay("p", true, 99));
        assertEquals(PaymentResult.NOT_PAYABLE, course.pay("p", false, 99));
        assertEquals(state, course.getStatus("p"));
        assertEquals(events, course.getAuditLog());
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"LOCKED", "CANCELLED", "REJECTED"})
    void cancelIsRejectedInStoredNonCancellableStates(Status state) {
        CourseEnrollment course = courseInState(state);
        List<String> events = List.copyOf(course.getAuditLog());
        assertEquals(CancelResult.NOT_CANCELLABLE, course.cancel("p"));
        assertEquals(state, course.getStatus("p"));
        assertEquals(events, course.getAuditLog());
    }

    private static Participant person(String id) {
        return new Participant(id, 24, 0, false, false);
    }

    private static CourseEnrollment pendingWithFailures(int failures) {
        CourseEnrollment course = new CourseEnrollment(1, 1000, false);
        course.register(person("p"), 0);
        for (int attempt = 1; attempt <= failures; attempt++) {
            assertEquals(PaymentResult.FAILED, course.pay("p", false, 0));
            assertEquals(attempt, course.getFailedAttempts("p"));
        }
        return course;
    }

    private static CourseEnrollment lockedCourse() {
        CourseEnrollment course = pendingWithFailures(2);
        assertEquals(PaymentResult.LOCKED, course.pay("p", false, 0));
        assertEquals(3, course.getFailedAttempts("p"));
        return course;
    }

    private static CourseEnrollment courseInState(Status state) {
        switch (state) {
            case PENDING_PAYMENT:
                return pendingWithFailures(0);
            case LOCKED:
                return lockedCourse();
            case ENROLLED:
                CourseEnrollment enrolled = pendingWithFailures(0);
                enrolled.pay("p", true, 0);
                return enrolled;
            case CANCELLED:
                CourseEnrollment cancelled = pendingWithFailures(0);
                cancelled.cancel("p");
                return cancelled;
            case WAITLISTED:
                CourseEnrollment waitlisted = new CourseEnrollment(1, 1000, false);
                waitlisted.register(person("other"), 0);
                waitlisted.register(person("p"), 0);
                return waitlisted;
            case REJECTED:
                CourseEnrollment rejected = new CourseEnrollment(1, 1000, false);
                rejected.register(new Participant("p", 15, 0, false, false), 0);
                return rejected;
            default:
                throw new IllegalArgumentException("Unreachable stored status: " + state);
        }
    }
}
