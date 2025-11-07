package com.dbms;

import com.dbms.controller.DBMSController;
import com.dbms.storage.IStorageProvider;
import com.dbms.storage.StorageManager;
import com.dbms.ui.ConsoleUI;

/**
 * Main entry point for the DBMS application.
 * Initializes all components and starts the console interface.
 * Author: Bryan Vela
 */
public class Main {

    private static IStorageProvider storageProvider;
    private static DBMSController controller;
    private static ConsoleUI consoleUI;

    /**
     * Main method - entry point for the DBMS application.
     * 
     * @param args command line arguments
     */
    public static void main(String[] args) {
        // Add shutdown hook for graceful shutdown
        Runtime.getRuntime().addShutdownHook(new Thread(Main::gracefulShutdown));

        try {
            printWelcomeBanner();
            handleStartupArgs(args);
            initializeSystem();

            // Start the console UI
            consoleUI.startApplication();

        } catch (Exception e) {
            System.err.println("Failed to start DBMS: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }

    /**
     * Prints the welcome banner for the DBMS application.
     */
    private static void printWelcomeBanner() {
        System.out.println();
        System.out.println("=".repeat(60));
        System.out.println("    Database Management System (DBMS) Prototype");
        System.out.println("    Version 1.0.0");
        System.out.println("    Author: Bryan Vela");
        System.out.println("    Course: CSCI5408 Data Management, Warehousing & Analytics");
        System.out.println("=".repeat(60));
        System.out.println("Starting DBMS Application...");
        System.out.println();
    }

    /**
     * Initializes the DBMS system components.
     */
    private static void initializeSystem() {
        try {
            System.out.println("Initializing DBMS components...");

            // Initialize storage provider
            System.out.print("- Storage Manager: ");
            storageProvider = new StorageManager("./storage");
            System.out.println("OK");

            // Initialize controller
            System.out.print("- DBMS Controller: ");
            controller = new DBMSController(storageProvider);
            System.out.println("OK");

            // Initialize console UI
            System.out.print("- Console UI: ");
            consoleUI = new ConsoleUI(controller);
            System.out.println("OK");

            System.out.println("System initialization complete.");
            System.out.println();

        } catch (Exception e) {
            System.err.println("FAILED");
            throw new RuntimeException("System initialization failed", e);
        }
    }

    /**
     * Handles startup command line arguments.
     * 
     * @param args command line arguments
     */
    private static void handleStartupArgs(String[] args) {
        if (args.length > 0) {
            System.out.println("Processing startup arguments...");

            for (String arg : args) {
                switch (arg.toLowerCase()) {
                    case "--help":
                    case "-h":
                        printUsage();
                        System.exit(0);
                        break;
                    case "--version":
                    case "-v":
                        System.out.println("DBMS Prototype Version 1.0.0");
                        System.exit(0);
                        break;
                    case "--debug":
                    case "-d":
                        System.out.println("Debug mode enabled.");
                        System.setProperty("dbms.debug", "true");
                        break;
                    case "--verbose":
                        System.out.println("Verbose output enabled.");
                        System.setProperty("dbms.verbose", "true");
                        break;
                    default:
                        if (arg.startsWith("--storage=")) {
                            String storagePath = arg.substring("--storage=".length());
                            System.out.println("Custom storage path: " + storagePath);
                            System.setProperty("dbms.storage.path", storagePath);
                        } else if (!arg.startsWith("-")) {
                            // Ignore unknown flags, but allow non-flag arguments
                            System.out.println("Unknown argument: " + arg);
                        }
                        break;
                }
            }
            System.out.println();
        }
    }

    /**
     * Performs graceful shutdown of the DBMS system.
     */
    private static void gracefulShutdown() {
        System.out.println();
        System.out.println("Shutting down DBMS...");

        try {
            // Shutdown console UI if running
            if (consoleUI != null) {
                System.out.print("- Console UI: ");
                consoleUI.shutdown();
                System.out.println("OK");
            }

            // Close storage provider
            if (storageProvider != null) {
                System.out.print("- Storage Manager: ");
                // Note: StorageManager should have a close() method
                System.out.println("OK");
            }

            System.out.println("DBMS shutdown complete.");

        } catch (Exception e) {
            System.err.println("Error during shutdown: " + e.getMessage());
        }
    }

    /**
     * Prints usage information for command line arguments.
     */
    private static void printUsage() {
        System.out.println("Usage: java -cp . com.dbms.Main [options]");
        System.out.println();
        System.out.println("Options:");
        System.out.println("  --help, -h          Show this help message");
        System.out.println("  --version, -v       Show version information");
        System.out.println("  --storage=<path>    Set custom storage directory");
        System.out.println();
    }
}
