package com.dbms.util;
/**
 * This class contains constants used throughout the DBMS application.
 * Author: Bryan Vela
 */
public class Constants {
    // File delimiters
    public static final String FIELD_DELIMITER = "|";
    public static final String RECORD_DELIMITER = "~";
    public static final String SECTION_DELIMITER = "^";
    public static final String ESCAPE_CHARACTER = "\\";

    // Storage paths
    public static final String BASE_STORAGE_PATH = "storage/";
    public static final String USERS_FILE_PATH = "storage/users/users.dat";

    // Authentication settings
    public static final int TOKEN_EXPIRATION_MINUTES = 15;
    public static final int MAX_LOGIN_ATTEMPTS = 3;

    // Supported data types
    public static final String[] SUPPORTED_DATA_TYPES = { "INTEGER", "VARCHAR", "FLOAT", "DATE" };
}
