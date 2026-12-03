package net.mapperzones.zone;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConditionLogicTest {
    @Test
    void orSkipsValueResolutionWhenLeftSideIsTrue() {
        assertFalse(ConditionLogic.shouldEvaluateRightForOr(true));
        assertTrue(ConditionLogic.shouldEvaluateRightForOr(false));
    }

    @Test
    void andSkipsValueResolutionWhenLeftSideIsFalse() {
        assertFalse(ConditionLogic.shouldEvaluateRightForAnd(false));
        assertTrue(ConditionLogic.shouldEvaluateRightForAnd(true));
    }
}
