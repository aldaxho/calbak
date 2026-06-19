package com.tecnomail.callback;

public final class Config {
    private final int callbackPort;
    private final String dbHost;
    private final int dbPort;
    private final String dbName;
    private final String dbUser;
    private final String dbPass;

    private Config(int callbackPort, String dbHost, int dbPort, String dbName, String dbUser, String dbPass) {
        this.callbackPort = callbackPort;
        this.dbHost = dbHost;
        this.dbPort = dbPort;
        this.dbName = dbName;
        this.dbUser = dbUser;
        this.dbPass = dbPass;
    }

    public static Config fromEnvironment() {
        return new Config(
                intEnv("CALLBACK_PORT", 8080),
                stringEnv("DB_HOST", "localhost"),
                intEnv("DB_PORT", 5432),
                stringEnv("DB_NAME", "postgres"),
                stringEnv("DB_USER", "postgres"),
                stringEnv("DB_PASS", "")
        );
    }

    public int callbackPort() {
        return callbackPort;
    }

    public String jdbcUrl() {
        return "jdbc:postgresql://" + dbHost + ":" + dbPort + "/" + dbName;
    }

    public String dbUser() {
        return dbUser;
    }

    public String dbPass() {
        return dbPass;
    }

    private static String stringEnv(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private static int intEnv(String name, int defaultValue) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Variable de entorno invalida " + name + ": " + value, e);
        }
    }
}
