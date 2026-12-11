package com.ceng454.market.model;

/**
 * Represents a real table discovered live from PostgreSQL's
 * information_schema.tables and information_schema.columns.
 */
public class DatabaseTableInfo {
    private final String tableName;
    private final String columnsSummary;
    private final long rowCount;
    private final String appRoute;
    private final boolean internalRbac;

    public DatabaseTableInfo(String tableName,
                             String columnsSummary,
                             long rowCount,
                             String appRoute,
                             boolean internalRbac) {
        this.tableName = tableName;
        this.columnsSummary = columnsSummary;
        this.rowCount = rowCount;
        this.appRoute = appRoute;
        this.internalRbac = internalRbac;
    }

    public String getTableName() {
        return tableName;
    }

    public String getColumnsSummary() {
        return columnsSummary;
    }

    public long getRowCount() {
        return rowCount;
    }

    public String getAppRoute() {
        return appRoute;
    }

    public boolean isInternalRbac() {
        return internalRbac;
    }
}
