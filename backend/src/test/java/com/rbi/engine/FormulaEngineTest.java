package com.rbi.engine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FormulaEngineTest {

    @Test
    void sumIfAndPlugin() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("region", "华北", "amount", 10));
        rows.add(row("region", "华东", "amount", 20));
        rows.add(row("region", "华北", "amount", 5));
        FormulaEngine.Context ctx = new FormulaEngine.Context().rows(rows);
        assertEquals(15.0, ((Number) FormulaEngine.eval("SUMIF(\"region\",\"华北\",\"amount\")", ctx)).doubleValue());
        assertEquals(2.0, ((Number) FormulaEngine.eval("COUNTIF(\"region\",\"华北\")", ctx)).doubleValue());
        FormulaEngine.PLUGINS.put("GROWTH", "ROUND(($1-$2)/$2*100,2)");
        assertEquals(100.0, ((Number) FormulaEngine.eval("GROWTH(20,10)", ctx)).doubleValue());
        FormulaEngine.PLUGINS.remove("GROWTH");
    }

    private Map<String, Object> row(Object... kv) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) row.put(String.valueOf(kv[i]), kv[i + 1]);
        return row;
    }
}
