package com.ceng454.market.model;

/**
 * Represents a row from PostgreSQL's Data Dictionary view
 * information_schema.role_table_grants (analogous to Oracle's ROLE_TAB_PRIVS).
 */
public class RoleTableGrant {
    private final String grantee;
    private final String tableSchema;
    private final String tableName;
    private final String privilegeType;
    private final String grantable;

    public RoleTableGrant(String grantee, String tableSchema, String tableName, String privilegeType, String grantable) {
        this.grantee = grantee;
        this.tableSchema = tableSchema;
        this.tableName = tableName;
        this.privilegeType = privilegeType;
        this.grantable = grantable;
    }

    public String getGrantee() {
        return grantee;
    }

    public String getTableSchema() {
        return tableSchema;
    }

    public String getTableName() {
        return tableName;
    }

    public String getPrivilegeType() {
        return privilegeType;
    }

    public String getGrantable() {
        return grantable;
    }
}
