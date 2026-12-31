package com.rbi.engine;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExpandLayoutTest {
    private final List<Map<String,Object>> rows = List.of(
        Map.of("area","B","city","X","item","i"),
        Map.of("area","A","city","X","item","j"),
        Map.of("area","B","city","Y","item","k"),
        Map.of("area","B","city","X","item","l"));

    private CellModel field(String ref, String name, String direction, String parent) {
        CellModel cell = new CellModel();
        cell.setRef(ref);
        cell.setType("dataset");
        cell.setField(name);
        cell.setExpand(direction);
        cell.setParent(parent);
        return cell;
    }

    private final CellModel area = field("A1","area","v",null);
    private final CellModel city = field("B1","city","v","A1");

    private ExpandEngine.Result render(List<Map<String,Object>> data, CellModel... cells) {
        LayoutModel layout = new LayoutModel();
        layout.getCells().addAll(Arrays.asList(cells));
        return new ExpandEngine().expand(layout,data);
    }

    private void checkColumn(ExpandEngine.Result grid, int column, String... expected) {
        assertEquals(expected.length,grid.rows);
        for (int row = 0; row < expected.length; row++) {
            assertEquals(expected[row],grid.at(row,column).value);
        }
    }

    @Test
    void stableDistinct() {
        checkColumn(render(rows,area),0,"B","A");
    }

    @Test
    void twoLevels() {
        var grid = render(rows,area,city);
        checkColumn(grid,0,"B","B","A");
        checkColumn(grid,1,"X","Y","X");
    }

    @Test
    void threeLevels() {
        var grid = render(rows,area,city,field("C1","item","v","B1"));
        checkColumn(grid,0,"B","B","B","A");
        checkColumn(grid,1,"X","X","Y","X");
        checkColumn(grid,2,"i","l","k","j");
    }

    @Test
    void horizontalWithinVertical() {
        var grid = render(rows,area,field("B1","city","h","A1"));
        checkColumn(grid,1,"X","X");
        assertEquals(3,grid.cols);
        assertEquals("Y",grid.at(0,2).value);
        assertNull(grid.at(1,2));
    }

    @Test
    void emptyData() {
        checkColumn(render(List.of(),area),0,"");
    }

    @Test
    void singleRow() {
        checkColumn(render(rows.subList(0,1),area),0,"B");
    }

    @Test
    void nullField() {
        Map<String,Object> row = Collections.singletonMap("area",null);
        checkColumn(render(List.of(row,row),area),0,"");
    }

    @Test
    void childDeclaredFirst() {
        var grid = render(rows,city,area);
        checkColumn(grid,0,"B","B","A");
        checkColumn(grid,1,"X","Y","X");
    }
}
