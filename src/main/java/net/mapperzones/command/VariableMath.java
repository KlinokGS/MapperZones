package net.mapperzones.command;

/** Validated arithmetic for player/global numeric variables. */
public final class VariableMath {
    private VariableMath() { }

    public static String add(String currentValue, double amount) {
        if (!Double.isFinite(amount)) throw new IllegalArgumentException("Amount must be finite");
        final double current;
        try {
            current = currentValue == null || currentValue.isBlank() ? 0.0 : Double.parseDouble(currentValue);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Current value is not numeric", ex);
        }
        double result = current + amount;
        if (!Double.isFinite(current) || !Double.isFinite(result))
            throw new IllegalArgumentException("Variable arithmetic must remain finite");
        return Double.toString(result);
    }
}
