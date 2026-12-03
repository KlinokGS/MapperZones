package net.mapperzones.zone;

/** Pure boolean evaluation helpers shared by the condition parser and its tests. */
public final class ConditionLogic {
    private ConditionLogic() { }

    public static boolean shouldEvaluateRightForOr(boolean left) {
        return !left;
    }

    public static boolean shouldEvaluateRightForAnd(boolean left) {
        return left;
    }
}
