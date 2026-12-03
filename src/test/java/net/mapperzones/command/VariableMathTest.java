package net.mapperzones.command;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VariableMathTest {
    @Test
    void addsToExistingValue() {
        assertEquals("7.5", VariableMath.add("2.5", 5.0));
    }

    @Test
    void missingValueStartsAtZero() {
        assertEquals("3.0", VariableMath.add(null, 3.0));
        assertEquals("3.0", VariableMath.add("", 3.0));
    }

    @Test
    void rejectsNonNumericExistingValue() {
        assertThrows(IllegalArgumentException.class, () -> VariableMath.add("hello", 1.0));
    }

    @Test
    void rejectsNonFiniteNumbers() {
        assertThrows(IllegalArgumentException.class, () -> VariableMath.add("1", Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> VariableMath.add("1", Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> VariableMath.add("1e308", 1e308));
    }
}
