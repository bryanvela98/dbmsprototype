package com.dbms.query;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Parser for SQL WHERE clauses.
 * Handles condition parsing and evaluation for filtering query results.
 * Author: Bryan Vela
 */
public class WhereClauseParser {

    // Supported opera.
    public enum Operator {
        EQUALS("="),
        NOT_EQUALS("!="),
        GREATER_THAN(">"),
        LESS_THAN("<"),
        GREATER_EQUAL(">="),
        LESS_EQUAL("<="),
        LIKE("LIKE"),
        IN("IN");

        private final String symbol;

        Operator(String symbol) {
            this.symbol = symbol;
        }

        public String getSymbol() {
            return symbol;
        }

        /**
         * Finds operator by symbol string.
         */
        public static Operator fromSymbol(String symbol) {
            for (Operator op : values()) {
                if (op.symbol.equals(symbol)) {
                    return op;
                }
            }
            return null;
        }
    }

    /**
     * Represents a single WHERE condition.
     */
    public static class WhereCondition {
        private String column;
        private Operator operator;
        private Object value;
        private String logicalOperator; // AND, OR

        /**
         * Constructor for WhereCondition.
         */
        public WhereCondition(String column, Operator operator, Object value) {
            this.column = column;
            this.operator = operator;
            this.value = value;
            this.logicalOperator = null;
        }

        /**
         * Constructor with logical operator.
         */
        public WhereCondition(String column, Operator operator, Object value, String logicalOperator) {
            this(column, operator, value);
            this.logicalOperator = logicalOperator;
        }

        // Getters and setters
        public String getColumn() {
            return column;
        }

        public void setColumn(String column) {
            this.column = column;
        }

        public Operator getOperator() {
            return operator;
        }

        public void setOperator(Operator operator) {
            this.operator = operator;
        }

        public Object getValue() {
            return value;
        }

        public void setValue(Object value) {
            this.value = value;
        }

        public String getLogicalOperator() {
            return logicalOperator;
        }

        public void setLogicalOperator(String logicalOperator) {
            this.logicalOperator = logicalOperator;
        }

        @Override
        public String toString() {
            return "WhereCondition{" +
                    "column='" + column + '\'' +
                    ", operator=" + operator +
                    ", value=" + value +
                    ", logicalOperator='" + logicalOperator + '\'' +
                    '}';
        }
    }

    // MAIN METHODS

    /**
     * Parses a WHERE clause string into a list of conditions.
     *
     * @param whereClause the WHERE clause to parse
     * @return list of parsed conditions
     */
    public List<WhereCondition> parseWhereClause(String whereClause) {
        List<WhereCondition> conditions = new ArrayList<>();

        if (whereClause == null || whereClause.trim().isEmpty()) {
            return conditions;
        }

        try {
            // Tokenize the WHERE clause
            List<String> tokens = tokenizeWhereClause(whereClause.trim());

            for (int i = 0; i < tokens.size(); i++) {
                String token = tokens.get(i);

                // Skip logical operators at the beginning
                if (token.equalsIgnoreCase("AND") || token.equalsIgnoreCase("OR")) {
                    continue;
                }

                // Look for column name followed by operator and value
                if (i + 2 < tokens.size()) {
                    String column = token;
                    String operatorStr = tokens.get(i + 1);
                    String valueStr = tokens.get(i + 2);

                    // Handle multi-character operators (>=, <=, !=)
                    if (operatorStr.equals(">") && i + 3 < tokens.size() && tokens.get(i + 2).equals("=")) {
                        operatorStr = ">=";
                        valueStr = tokens.get(i + 3);
                        i++; // Skip the extra token
                    } else if (operatorStr.equals("<") && i + 3 < tokens.size() && tokens.get(i + 2).equals("=")) {
                        operatorStr = "<=";
                        valueStr = tokens.get(i + 3);
                        i++; // Skip the extra token
                    } else if (operatorStr.equals("!") && i + 3 < tokens.size() && tokens.get(i + 2).equals("=")) {
                        operatorStr = "!=";
                        valueStr = tokens.get(i + 3);
                        i++; // Skip the extra token
                    }

                    Operator operator = Operator.fromSymbol(operatorStr);
                    if (operator == null && operatorStr.equalsIgnoreCase("LIKE")) {
                        operator = Operator.LIKE;
                    }

                    if (operator != null) {
                        Object value = parseValue(valueStr);
                        WhereCondition condition = new WhereCondition(column, operator, value);

                        // Check for logical operator after this condition
                        if (i + 3 < tokens.size()) {
                            String nextToken = tokens.get(i + 3);
                            if (nextToken.equalsIgnoreCase("AND") || nextToken.equalsIgnoreCase("OR")) {
                                condition.setLogicalOperator(nextToken.toUpperCase());
                            }
                        }

                        conditions.add(condition);
                        i += 2; // Skip operator and value tokens
                    }
                }
            }

        } catch (Exception e) {
            System.err.println("Error parsing WHERE clause: " + e.getMessage());
        }

        return conditions;
    }

    /**
     * Evaluates a single condition against a data row.
     *
     * @param row       the data row to evaluate
     * @param condition the condition to check
     * @return true if condition is met, false otherwise
     */
    public boolean evaluateCondition(Map<String, Object> row, WhereCondition condition) {
        if (row == null || condition == null) {
            return false;
        }

        Object rowValue = row.get(condition.getColumn());
        Object conditionValue = condition.getValue();
        Operator operator = condition.getOperator();

        return compareValues(rowValue, conditionValue, operator);
    }

    /**
     * Evaluates all conditions against a data row using logical operators.
     *
     * @param row        the data row to evaluate
     * @param conditions the list of conditions to check
     * @return true if all conditions are met, false otherwise
     */
    public boolean evaluateAllConditions(Map<String, Object> row, List<WhereCondition> conditions) {
        if (conditions == null || conditions.isEmpty()) {
            return true; // No conditions means all rows match
        }

        if (row == null) {
            return false;
        }

        boolean result = true;
        boolean firstCondition = true;

        for (WhereCondition condition : conditions) {
            boolean conditionResult = evaluateCondition(row, condition);

            if (firstCondition) {
                result = conditionResult;
                firstCondition = false;
            } else {
                // Apply logical operator from previous condition
                WhereCondition prevCondition = conditions.get(conditions.indexOf(condition) - 1);
                String logicalOp = prevCondition.getLogicalOperator();

                if ("AND".equalsIgnoreCase(logicalOp)) {
                    result = result && conditionResult;
                } else if ("OR".equalsIgnoreCase(logicalOp)) {
                    result = result || conditionResult;
                } else {
                    // Default to AND if no logical operator specified
                    result = result && conditionResult;
                }
            }
        }

        return result;
    }

    // HELPER METHODS

    /**
     * Tokenizes a WHERE clause string.
     */
    private List<String> tokenizeWhereClause(String whereClause) {
        List<String> tokens = new ArrayList<>();
        StringBuilder currentToken = new StringBuilder();
        boolean inQuotes = false;
        char quoteChar = '\0';

        for (int i = 0; i < whereClause.length(); i++) {
            char ch = whereClause.charAt(i);

            if (!inQuotes && (ch == '\'' || ch == '"')) {
                // Start of quoted string
                inQuotes = true;
                quoteChar = ch;
                currentToken.append(ch);
            } else if (inQuotes && ch == quoteChar) {
                // End of quoted string
                inQuotes = false;
                currentToken.append(ch);
                tokens.add(currentToken.toString());
                currentToken.setLength(0);
            } else if (!inQuotes && Character.isWhitespace(ch)) {
                // Whitespace outside quotes
                if (currentToken.length() > 0) {
                    tokens.add(currentToken.toString());
                    currentToken.setLength(0);
                }
            } else if (!inQuotes && (ch == '=' || ch == '!' || ch == '>' || ch == '<')) {
                // Operators
                if (currentToken.length() > 0) {
                    tokens.add(currentToken.toString());
                    currentToken.setLength(0);
                }
                tokens.add(String.valueOf(ch));
            } else {
                currentToken.append(ch);
            }
        }

        // Add final token
        if (currentToken.length() > 0) {
            tokens.add(currentToken.toString());
        }

        return tokens;
    }

    /**
     * Parses a string value into the appropriate Java type.
     *
     * @param valueStr the string value to parse
     * @return parsed value object
     */
    private Object parseValue(String valueStr) {
        if (valueStr == null) {
            return null;
        }

        // Remove quotes if present
        if ((valueStr.startsWith("'") && valueStr.endsWith("'")) ||
                (valueStr.startsWith("\"") && valueStr.endsWith("\""))) {
            return valueStr.substring(1, valueStr.length() - 1);
        }

        // Try to parse as number
        try {
            if (valueStr.contains(".")) {
                return Double.parseDouble(valueStr);
            } else {
                return Integer.parseInt(valueStr);
            }
        } catch (NumberFormatException e) {
            // Not a number, return as string
            return valueStr;
        }
    }

    /**
     * Compares two values using the specified operator.
     *
     * @param rowValue       the value from the data row
     * @param conditionValue the value from the condition
     * @param operator       the comparison operator
     * @return true if comparison is true, false otherwise
     */
    private boolean compareValues(Object rowValue, Object conditionValue, Operator operator) {
        if (rowValue == null && conditionValue == null) {
            return operator == Operator.EQUALS;
        }

        if (rowValue == null || conditionValue == null) {
            return operator == Operator.NOT_EQUALS;
        }

        try {
            switch (operator) {
                case EQUALS:
                    return compareForEquality(rowValue, conditionValue);

                case NOT_EQUALS:
                    return !compareForEquality(rowValue, conditionValue);

                case GREATER_THAN:
                    return compareNumerically(rowValue, conditionValue) > 0;

                case LESS_THAN:
                    return compareNumerically(rowValue, conditionValue) < 0;

                case GREATER_EQUAL:
                    return compareNumerically(rowValue, conditionValue) >= 0;

                case LESS_EQUAL:
                    return compareNumerically(rowValue, conditionValue) <= 0;

                case LIKE:
                    return evaluateLikeOperator(rowValue.toString(), conditionValue.toString());

                case IN:
                    return evaluateInOperator(rowValue, conditionValue);

                default:
                    return false;
            }
        } catch (Exception e) {
            System.err.println("Error comparing values: " + e.getMessage());
            return false;
        }
    }

    /**
     * Compares values for equality, handling different types.
     */
    private boolean compareForEquality(Object rowValue, Object conditionValue) {
        // Convert both to strings for comparison if types differ
        if (rowValue.getClass() != conditionValue.getClass()) {
            return rowValue.toString().equals(conditionValue.toString());
        }
        return rowValue.equals(conditionValue);
    }

    /**
     * Compares values numerically.
     */
    private int compareNumerically(Object rowValue, Object conditionValue) {
        Double rowNum = convertToNumber(rowValue);
        Double conditionNum = convertToNumber(conditionValue);

        if (rowNum == null || conditionNum == null) {
            // Fall back to string comparison
            return rowValue.toString().compareTo(conditionValue.toString());
        }

        return rowNum.compareTo(conditionNum);
    }

    /**
     * Converts an object to a number if possible.
     */
    private Double convertToNumber(Object value) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }

        try {
            return Double.parseDouble(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Evaluates LIKE operator with basic wildcard support.
     */
    private boolean evaluateLikeOperator(String rowValue, String pattern) {
        // Convert SQL LIKE pattern to regex
        // % matches any sequence of characters
        // _ matches any single character
        String regexPattern = pattern
                .replace("%", ".*")
                .replace("_", ".");

        return Pattern.matches(regexPattern, rowValue);
    }

    /**
     * Evaluates IN operator (simplified implementation).
     */
    private boolean evaluateInOperator(Object rowValue, Object conditionValue) {
        // Simplified IN operator - assumes comma-separated values in parentheses
        String inValues = conditionValue.toString();
        if (inValues.startsWith("(") && inValues.endsWith(")")) {
            inValues = inValues.substring(1, inValues.length() - 1);
            String[] values = inValues.split(",");

            for (String value : values) {
                if (compareForEquality(rowValue, parseValue(value.trim()))) {
                    return true;
                }
            }
        }

        return false;
    }
}