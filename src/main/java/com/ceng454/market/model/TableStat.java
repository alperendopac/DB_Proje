package com.ceng454.market.model;

public class TableStat {
    private String tableName;
    private long rowCount;

    public TableStat() {}

    public TableStat(String tableName, long rowCount) {
        this.tableName = tableName;
        this.rowCount = rowCount;
    }

    public String getTableName() { return tableName; }
    public void setTableName(String tableName) { this.tableName = tableName; }

    public long getRowCount() { return rowCount; }
    public void setRowCount(long rowCount) { this.rowCount = rowCount; }
}
