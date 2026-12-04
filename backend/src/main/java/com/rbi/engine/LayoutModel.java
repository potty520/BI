package com.rbi.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * 报表布局模型 = 单元格集合 + 网格尺寸
 */
public class LayoutModel {
    private int cols = 10;
    private int rows = 20;
    private List<CellModel> cells = new ArrayList<>();
    /** 分页：每页重复的表头行数（0 表示不重复） */
    private int headerRows = 0;
    /** 每页最大数据行数（0 表示按纸张自动分页） */
    private int pageSize = 0;
    /** 页脚文字，支持占位符 {page} {pages} */
    private String footerText = "";
    /** 纸张：A4 / A3 / LETTER */
    private String pageSizeName = "A4";
    /** 按该字段分组换页（字段值变化时重新起页），空表示不分组分页 */
    private String breakOn = "";
    /** 套打边距（磅）。0 表示贴边，负数才回退到 36 */
    private float marginTop = 36;
    private float marginLeft = 36;
    /** 在边距之外再平移，单位毫米。正数向右、向下 */
    private float offsetXmm = 0;
    private float offsetYmm = 0;
    /** 冻结表头行数，0 表示不冻结 */
    private int freezeRows = 0;

    public String getBreakOn() { return breakOn == null ? "" : breakOn; }
    public void setBreakOn(String breakOn) { this.breakOn = breakOn; }
    public float getMarginTop() { return marginTop < 0 ? 36 : marginTop; }
    public void setMarginTop(float marginTop) { this.marginTop = marginTop; }
    public float getMarginLeft() { return marginLeft < 0 ? 36 : marginLeft; }
    public void setMarginLeft(float marginLeft) { this.marginLeft = marginLeft; }
    public float getOffsetXmm() { return offsetXmm; }
    public void setOffsetXmm(float offsetXmm) { this.offsetXmm = offsetXmm; }
    public float getOffsetYmm() { return offsetYmm; }
    public void setOffsetYmm(float offsetYmm) { this.offsetYmm = offsetYmm; }
    public int getFreezeRows() { return Math.max(0, freezeRows); }
    public void setFreezeRows(int freezeRows) { this.freezeRows = freezeRows; }

    public int getCols() { return cols; }
    public void setCols(int cols) { this.cols = cols; }
    public int getRows() { return rows; }
    public void setRows(int rows) { this.rows = rows; }
    public List<CellModel> getCells() { return cells == null ? (cells = new ArrayList<>()) : cells; }
    public void setCells(List<CellModel> cells) { this.cells = cells; }

    public int getHeaderRows() { return headerRows; }
    public void setHeaderRows(int headerRows) { this.headerRows = headerRows; }
    public int getPageSize() { return pageSize; }
    public void setPageSize(int pageSize) { this.pageSize = pageSize; }
    public String getFooterText() { return footerText == null ? "" : footerText; }
    public void setFooterText(String footerText) { this.footerText = footerText; }
    public String getPageSizeName() { return pageSizeName == null ? "A4" : pageSizeName; }
    public void setPageSizeName(String pageSizeName) { this.pageSizeName = pageSizeName; }

    public CellModel cell(String ref) {
        for (CellModel c : cells) {
            if (ref.equalsIgnoreCase(c.getRef())) return c;
        }
        return null;
    }
}
