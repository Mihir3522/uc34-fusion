package com.amnex.uc34.equipment.approval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amnex.uc34.equipment.approval.ApprovalRules.Status;
import org.junit.jupiter.api.Test;

class ApprovalRulesTest {

    @Test
    void differentPersonMayDecide() {
        assertEquals(null, ApprovalRules.refusal(Status.PENDING, "engineer", "admin"));
    }

    @Test
    void requesterCannotDecideOwnRequest() {
        assertTrue(ApprovalRules.refusal(Status.PENDING, "engineer", "Engineer").startsWith("maker-checker"));
    }

    @Test
    void decidedRequestCannotBeDecidedAgain() {
        assertTrue(ApprovalRules.refusal(Status.APPROVED, "engineer", "admin").contains("already approved"));
        assertTrue(ApprovalRules.refusal(Status.REJECTED, "engineer", "admin").contains("already rejected"));
    }
}
