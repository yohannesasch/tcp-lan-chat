package com.yohannes.chat.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

public class ConsoleInputLoop {
    private final Consumer<String> onMessage;
    private final Runnable onPing;
    private final Runnable onQuit;

    public ConsoleInputLoop(Consumer<String> onMessage, Runnable onPing, Runnable onQuit) {
        this.onMessage = onMessage;
        this.onPing = onPing;
        this.onQuit = onQuit;
    }

    public void run() {
        try (BufferedReader console = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = console.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if ("/quit".equalsIgnoreCase(trimmed) || "/exit".equalsIgnoreCase(trimmed)) {
                    onQuit.run();
                    return;
                }
                if ("/ping".equalsIgnoreCase(trimmed)) {
                    onPing.run();
                    continue;
                }
                onMessage.accept(line);
            }
            onQuit.run();
        } catch (IOException ex) {
            System.err.println("Console input error: " + ex.getMessage());
            onQuit.run();
        }
    }
}