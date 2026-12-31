package com.rbi.engine;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class FormulaEvaluationTest {
    @ParameterizedTest
    @CsvSource({"SUM,6,4", "AVG,3,4", "COUNT,2,1", "MAX,4,4", "MIN,2,4"})
    void aggregates(String function, double expected, double single) {
        String expression = function + "(amount)";
        var context = new FormulaEngine.Context();

        context.rows(List.of(Map.of("amount",4)));
        assertEquals(single, number(expression,context));
        context.rows(List.of(Map.of("amount",4), Map.of("amount",2)));
        assertEquals(expected, number(expression,context));
    }

    private double number(String expression, FormulaEngine.Context context) {
        return ((Number) FormulaEngine.eval(expression,context)).doubleValue();
    }

    @ParameterizedTest
    @CsvSource(delimiter='|', value={"A1+B1|8","A1+B1*2|10","(A1+B1)/2-1|3","ROUND(2.375,2)|2.38"})
    void arithmetic(String expression, double expected) {
        assertEquals(expected,number(expression,new FormulaEngine.Context().cell("A1",6).cell("B1",2)));
    }

    @ParameterizedTest
    @CsvSource(delimiter='|', value={"IF(2>1,\"yes\",\"no\")|yes","IF(2<1,\"yes\",\"no\")|no","CONCAT(\"a\",\"b\")|ab"})
    void textResults(String expression, String expected) {
        assertEquals(expected,FormulaEngine.eval(expression,new FormulaEngine.Context()));
    }

    @ParameterizedTest
    @CsvSource({"SUM,0","AVG,0","MAX,0","MIN,0"})
    void emptyAggregate(String function, double expected) {
        assertEquals(expected,number(function + "(amount)",new FormulaEngine.Context()));
    }

    @Test
    void emptyCount() {
        assertEquals(0,number("COUNT(amount)",new FormulaEngine.Context()));
    }

    @Test
    void unknownFunction() {
        assertFormulaError("UNKNOWN(7)");
    }

    @Test
    void missingParenthesis() {
        assertFormulaError("(2+3");
    }

    @Test
    void divisionByZero() {
        assertFormulaError("1/0");
    }

    @Test
    void extraParenthesis() {
        assertFormulaError("2+3)");
    }

    @Test
    void countRetainsScalarAndCellArguments() {
        assertEquals(2,number("COUNT(amount,0,A1)",new FormulaEngine.Context().cell("A1",4)));
    }

    private void assertFormulaError(String expression) {
        Object result = FormulaEngine.eval(expression,new FormulaEngine.Context());
        assertTrue(result instanceof String && !((String) result).isBlank(),
                "Expected a formula error message for " + expression + ", got " + result);
    }
}
