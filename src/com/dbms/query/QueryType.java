package com.dbms.query;

public enum QueryType {
    SHOW_DATABASES,
    SHOW_TABLES,
    USE_DATABASE,
    CREATE_DATABASE,
    CREATE_TABLE,
    DESCRIBE_TABLE,
    SELECT,
    INSERT,
    UPDATE,
    DELETE,
    BEGIN_TRANSACTION,
    COMMIT,
    ROLLBACK,
    UNKNOWN
}
