package com.yohannes.chat.server;

public record ServerConfig(
        int port,
        int maxClients,
        int historySize,
        int historyReplayLimit,
        int clientQueueCapacity
) {
    public static final int DEFAULT_PORT = 5555;

    public ServerConfig {
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("port must be between 0 and 65535");
        }
        if (maxClients <= 0) {
            throw new IllegalArgumentException("maxClients must be positive");
        }
        if (historySize <= 0) {
            throw new IllegalArgumentException("historySize must be positive");
        }
        if (historyReplayLimit < 0) {
            throw new IllegalArgumentException("historyReplayLimit must be non-negative");
        }
        if (clientQueueCapacity <= 0) {
            throw new IllegalArgumentException("clientQueueCapacity must be positive");
        }
    }

    public static ServerConfig defaults() {
        return new ServerConfig(DEFAULT_PORT, 100, 500, 20, 64);
    }

    public ServerConfig withPort(int newPort) {
        return new ServerConfig(newPort, maxClients, historySize, historyReplayLimit, clientQueueCapacity);
    }
}