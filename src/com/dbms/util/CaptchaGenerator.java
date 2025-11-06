package com.dbms.util;

import java.util.Random;

/**
 * CAPTCHA generator for additional security verification in the DBMS.
 * Provides various types of challenges including math problems and pattern
 * recognition.
 * Author: Bryan Vela
 */
public class CaptchaGenerator {

    private static final Random random = new Random();
    private String currentAnswer;
    private String currentChallenge;

    // CHALLENGE TYPES
    public enum ChallengeType {
        MATH_ADDITION,
        MATH_SUBTRACTION,
        MATH_MULTIPLICATION,
        PATTERN_SEQUENCE,
        COLOR_PATTERN
    }

    // Arrays for pattern challenges
    private static final String[] COLORS = { "RED", "BLUE", "GREEN", "YELLOW", "PURPLE", "ORANGE" };
    //private static final String[] SHAPES = { "CIRCLE", "SQUARE", "TRIANGLE", "DIAMOND" };
    //private static final String[] NUMBERS = { "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE" };

    // PUBLIC METHODS

    /**
     * Generates a random challenge of any type.
     *
     * @return the challenge string
     */
    public String generateChallenge() {
        ChallengeType[] types = ChallengeType.values();
        ChallengeType randomType = types[random.nextInt(types.length)];
        return generateChallenge(randomType);
    }

    /**
     * Generates a challenge of the specified type.
     *
     * @param type the type of challenge to generate
     * @return the challenge string
     */
    public String generateChallenge(ChallengeType type) {
        switch (type) {
            case MATH_ADDITION:
            case MATH_SUBTRACTION:
            case MATH_MULTIPLICATION:
                return generateMathChallenge();

            case PATTERN_SEQUENCE:
                return generatePatternChallenge();

            case COLOR_PATTERN:
                return generateColorPatternChallenge();

            default:
                return generateMathChallenge();
        }
    }

    /**
     * Validates the user's answer against the current challenge.
     *
     * @param userAnswer the user's answer
     * @return true if the answer is correct, false otherwise
     */
    public boolean validateAnswer(String userAnswer) {
        if (userAnswer == null || currentAnswer == null) {
            return false;
        }

        if (currentChallenge.contains("+") || currentChallenge.contains("-") || currentChallenge.contains("×")) {
            return isValidMathAnswer(userAnswer);
        } else {
            return isValidPatternAnswer(userAnswer);
        }
    }

    /**
     * Gets the current challenge string.
     *
     * @return the current challenge, or null if none generated
     */
    public String getCurrentChallenge() {
        return currentChallenge;
    }

    // CHALLENGE GENERATION METHODS

    /**
     * Generates a math challenge.
     *
     * @return the math challenge string
     */
    private String generateMathChallenge() {
        int num1 = random.nextInt(20) + 1;
        int num2 = random.nextInt(20) + 1;
        int result;
        String operator;

        int operation = random.nextInt(3);
        switch (operation) {
            case 0:
                result = num1 + num2;
                operator = "+";
                break;
            case 1:
                if (num1 < num2) {
                    int temp = num1;
                    num1 = num2;
                    num2 = temp;
                }
                result = num1 - num2;
                operator = "-";
                break;
            case 2:
                result = num1 * num2;
                operator = "×";
                break;
            default:
                result = num1 + num2;
                operator = "+";
        }

        this.currentAnswer = String.valueOf(result);
        this.currentChallenge = String.format("What is %d %s %d?", num1, operator, num2);
        return currentChallenge;
    }

    /**
     * Generates a pattern challenge.
     *
     * @return the pattern challenge string
     */
    private String generatePatternChallenge() {
        int start = random.nextInt(10) + 1;
        int step = random.nextInt(5) + 2;

        int next = start + (4 * step);
        this.currentAnswer = String.valueOf(next);
        this.currentChallenge = String.format("Complete the sequence: %d, %d, %d, %d, ?",
                start, start + step, start + (2 * step), start + (3 * step));
        return currentChallenge;
    }

    /**
     * Generates a color pattern challenge.
     *
     * @return the color pattern challenge string
     */
    private String generateColorPatternChallenge() {
        String color1 = COLORS[random.nextInt(COLORS.length)];
        String color2 = COLORS[random.nextInt(COLORS.length)];

        this.currentAnswer = color1;
        this.currentChallenge = String.format("What comes next in this pattern: %s, %s, %s, %s, ?",
                color1, color2, color1, color2);
        return currentChallenge;
    }

    // VALIDATION METHODS

    /**
     * Validates math answer.
     *
     * @param answer the user's answer
     * @return true if math answer is correct
     */
    private boolean isValidMathAnswer(String answer) {
        try {
            int userAnswer = Integer.parseInt(answer.trim());
            int correctAnswer = Integer.parseInt(currentAnswer);
            return userAnswer == correctAnswer;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Validates pattern answer.
     *
     * @param answer the user's answer
     * @return true if pattern answer is correct
     */
    private boolean isValidPatternAnswer(String answer) {
        return answer.trim().equalsIgnoreCase(currentAnswer.trim());
    }
}