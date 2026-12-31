package com.rbi.datasource;

import java.util.Map;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.rbi.datasource.SqlSafeBuilder.Param;

class SqlSafeBuilderTest {
    private String build(Param param) {
        return SqlSafeBuilder.build("SELECT ${p}", Map.of("p",param),null);
    }

    @Test
    void quote() {
        assertEquals("SELECT " + "'O''Brien'",build(Param.val("O'Brien")));
    }

    @Test
    void backslash() {
        assertEquals("SELECT " + "'c:\\\\data'",build(Param.val("c:\\data")));
    }

    @Test
    void comment() {
        assertEquals("SELECT " + "'a--b'",build(Param.val("a--b")));
    }

    @Test
    void semicolon() {
        assertEquals("SELECT " + "'a;b'",build(Param.val("a;b")));
    }

    @Test
    void quotedCondition() {
        assertEquals("SELECT " + "''' OR ''1''=''1'",build(Param.val("' OR '1'='1")));
    }

    @Test
    void quotedStatement() {
        assertEquals("SELECT " + "'''; DROP TABLE--'",build(Param.val("'; DROP TABLE--")));
    }

    @Test
    void number() {
        assertEquals("SELECT " + "-10.25",build(Param.num("-10.25")));
    }

    @Test
    void date() {
        assertEquals("SELECT " + "'2024-02-29'",build(new Param("2024-02-29","date")));
    }

    @Test
    void multiSelect() {
        assertEquals("SELECT " + "'red','O''Brien','blue'",build(Param.in(" red, ,O'Brien,blue ")));
    }

    @Test
    void invalidNumberRejected() {
        assertThrows(IllegalArgumentException.class, () -> build(Param.num("abc")));
    }

    @Test
    void invalidDateRejected() {
        assertThrows(IllegalArgumentException.class, () -> build(new Param("2025-02-30","date")));
    }

    @Test
    void emptyTypedParametersRemainEmptyLiterals() {
        for (String type : new String[]{"number", "date"}) {
            assertEquals("SELECT ''", build(new Param(null,type)));
            assertEquals("SELECT ''", build(new Param("  ",type)));
            assertEquals("SELECT ''", build(new Param("",type)));
        }
    }
}
