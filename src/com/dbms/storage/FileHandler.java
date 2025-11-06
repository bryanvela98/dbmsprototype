package com.dbms.storage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import com.dbms.util.Constants;

/** This class handles file operations for the DBMS application.
 * Author: Bryan Vela
 */
public class FileHandler {

    // File locking for concurrency
    private static final Map<String, ReentrantLock> fileLocks = new ConcurrentHashMap<>();

    // CORE FILE OPS.

    /**
     * Writes data to a specified file, creating the file if it does not exist.
     *
     * @param filePath the path to the file where data should be written
     * @param data     the data to write to the file
     * @return true if the write operation was successful, false otherwise
     */
    public boolean writeToFile(String filePath, String data) {
        try {
            Path path = Paths.get(filePath);
            // Ensure parent directories exist
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Files.write(path, data.getBytes(), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            return true;
        } catch (IOException e) {
            System.err.println("Error writing to file: " + filePath + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Reads data from a specified file.
     *
     * @param filePath the path to the file from which data should be read
     * @return the contents of the file as a String, or null if an error occurs
     */
    public String readFromFile(String filePath) {
        try {
            Path path = Paths.get(filePath);
            if (!Files.exists(path)) {
                return null;
            }
            List<String> lines = Files.readAllLines(path);
            return String.join("\n", lines);
        } catch (IOException e) {
            System.err.println("Error reading from file: " + filePath + " - " + e.getMessage());
            return null;
        }
    }

    /**
     * Appends data to a specified file, creating the file if it does not exist.
     *
     * @param filePath the path to the file to which data should be appended
     * @param data     the data to append to the file
     * @return true if the append operation was successful, false otherwise
     */
    public boolean appendToFile(String filePath, String data) {
        try {
            Path path = Paths.get(filePath);
            // Ensure parent directories exist
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Files.write(path, data.getBytes(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            return true;
        } catch (IOException e) {
            System.err.println("Error appending to file: " + filePath + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Deletes a specified file.
     *
     * @param filePath the path to the file to delete
     * @return true if the delete operation was successful, false otherwise
     */
    public boolean deleteFile(String filePath) {
        try {
            Path path = Paths.get(filePath);
            return Files.deleteIfExists(path);
        } catch (IOException e) {
            System.err.println("Error deleting file: " + filePath + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Verifies if a specified file exists.
     *
     * @param filePath the path to the file to verify
     * @return true if the file exists, false otherwise
     */
    public boolean fileExists(String filePath) {
        return Files.exists(Paths.get(filePath));
    }

    /**
     * Creates a directory at the specified path, including any necessary but nonexistent parent directories.
     * @param dirPath the path to the directory to create
     * @return true if the directory creation was successful, false otherwise
     */
    public boolean createDirectory(String dirPath) {
        try {
            Files.createDirectories(Paths.get(dirPath));
            return true;
        } catch (IOException e) {
            System.err.println("Error creating directory: " + dirPath + " - " + e.getMessage());
            return false;
        }
    }

    // CUSTOM DELIMITER OPS.

    /**
     * Encodes a list of fields into a single record string using custom delimiters.
     *
     * @param fields the list of fields to encode
     * @return the encoded record string
     */
    public String encodeRecord(List<String> fields) {
        if (fields == null || fields.isEmpty()) {
            return "";
        }

        List<String> escapedFields = new ArrayList<>();
        for (String field : fields) {
            escapedFields.add(escapeSpecialChars(field == null ? "" : field));
        }

        return String.join(Constants.FIELD_DELIMITER, escapedFields) + Constants.RECORD_DELIMITER;
    }

    /**
     * Decodes a record string into a list of fields using custom delimiters.
     *
     * @param record the record string to decode
     * @return a list of decoded fields
     */
    public List<String> decodeRecord(String record) {
        if (record == null || record.isEmpty()) {
            return new ArrayList<>();
        }

        // Remove record delimiter if present
        String cleanRecord = record.endsWith(Constants.RECORD_DELIMITER)
                ? record.substring(0, record.length() - Constants.RECORD_DELIMITER.length())
                : record;

        if (cleanRecord.isEmpty()) {
            return new ArrayList<>();
        }

        List<String> fields = splitByDelimiter(cleanRecord, Constants.FIELD_DELIMITER);
        List<String> unescapedFields = new ArrayList<>();

        for (String field : fields) {
            unescapedFields.add(unescapeSpecialChars(field));
        }

        return unescapedFields;
    }

    /**
     * Escapes special characters in a string to ensure proper delimiter handling.
     *
     * @param input the string to escape
     * @return the escaped string
     */
    public String escapeSpecialChars(String input) {
        if (input == null) {
            return "";
        }

        return input.replace(Constants.ESCAPE_CHARACTER, Constants.ESCAPE_CHARACTER + Constants.ESCAPE_CHARACTER)
                .replace(Constants.FIELD_DELIMITER, Constants.ESCAPE_CHARACTER + Constants.FIELD_DELIMITER)
                .replace(Constants.RECORD_DELIMITER, Constants.ESCAPE_CHARACTER + Constants.RECORD_DELIMITER)
                .replace(Constants.SECTION_DELIMITER, Constants.ESCAPE_CHARACTER + Constants.SECTION_DELIMITER);
    }

    /**
     * Unescapes special characters in a string to retrieve the original content.
     *
     * @param input the string to unescape
     * @return the unescaped string
     */
    public String unescapeSpecialChars(String input) {
        if (input == null) {
            return "";
        }

        return input.replace(Constants.ESCAPE_CHARACTER + Constants.SECTION_DELIMITER, Constants.SECTION_DELIMITER)
                .replace(Constants.ESCAPE_CHARACTER + Constants.RECORD_DELIMITER, Constants.RECORD_DELIMITER)
                .replace(Constants.ESCAPE_CHARACTER + Constants.FIELD_DELIMITER, Constants.FIELD_DELIMITER)
                .replace(Constants.ESCAPE_CHARACTER + Constants.ESCAPE_CHARACTER, Constants.ESCAPE_CHARACTER);
    }

    // Helper method to split by delimiter while respecting escapes

    /**
     * Splits a string by a specified delimiter while respecting escape characters.
     *
     * @param input the string to split
     * @param delimiter the delimiter to split by
     * @return a list of split strings
     */
    private List<String> splitByDelimiter(String input, String delimiter) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (int i = 0; i < input.length(); i++) {
            if (i < input.length() - delimiter.length() + 1 &&
                    input.substring(i, i + delimiter.length()).equals(delimiter)) {
                // Check if this delimiter is escaped
                if (i > 0 && input.charAt(i - 1) == Constants.ESCAPE_CHARACTER.charAt(0)) {
                    current.append(input.charAt(i));
                } else {
                    result.add(current.toString());
                    current = new StringBuilder();
                    i += delimiter.length() - 1; // Skip the delimiter
                }
            } else {
                current.append(input.charAt(i));
            }
        }

        result.add(current.toString());
        return result;
    }

    // FILE LOCKING FOR CONCURRENCY OPS.

    /**
     * Acquires a lock for a specified file to ensure thread-safe operations.
     *
     * @param filePath the path to the file to lock
     * @return true if the lock was acquired, false otherwise
     */
    public boolean acquireFileLock(String filePath) {
        try {
            ReentrantLock lock = fileLocks.computeIfAbsent(filePath, k -> new ReentrantLock());
            lock.lock();
            return true;
        } catch (Exception e) {
            System.err.println("Error acquiring file lock for: " + filePath + " - " + e.getMessage());
            return false;
        }
    }

    /**
     * Releases the lock for a specified file.
     *
     * @param filePath the path to the file to unlock
     */
    public void releaseFileLock(String filePath) {
        ReentrantLock lock = fileLocks.get(filePath);
        if (lock != null && lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }
}
