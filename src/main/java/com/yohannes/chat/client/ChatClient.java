package com.yohannes.chat.client;

import com.yohannes.chat.server.ServerConfig;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CountDownLatch;

public class ChatClient implements AutoCloseable, ClientListener {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private final ChatConnection connection;
    private final CountDownLatch disconnectedLatch = new CountDownLatch(1);

    public ChatClient(String host, int port, String nickname) {
        this.connection = new ChatConnection(host, port, nickname, this);
    }

    public void start() throws IOException {
        connection.connect();
        System.out.println("Connected to " + connection.nickname() + " session");
        System.out.println("Commands: /ping (health check), /quit (disconnect)");

        ConsoleInputLoop inputLoop = new ConsoleInputLoop(
                connection::sendText,
                connection::sendPing,
                connection::disconnectCleanly
        );
        inputLoop.run();
    }

    @Override
    public void onMessage(Instant timestamp, String sender, String payload) {
        System.out.println("[" + TIME_FMT.format(timestamp) + "] " + sender + ": " + payload);
    }

    @Override
    public void onSystem(Instant timestamp, String payload) {
        System.out.println("[" + TIME_FMT.format(timestamp) + "] * " + payload);
    }

    @Override
    public void onPong(Instant timestamp) {
        System.out.println("[" + TIME_FMT.format(timestamp) + "] * server pong");
    }

    @Override
    public void onError(String message) {
        System.err.println(message);
    }

    @Override
    public void onDisconnected(String reason) {
        disconnectedLatch.countDown();
    }

    @Override
    public void close() {
        connection.close();
    }

    public static void main(String[] args) throws IOException {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : ServerConfig.DEFAULT_PORT;
        String nickname = args.length > 2 ? args[2] : "guest-" + (System.currentTimeMillis() % 1000);

        try (ChatClient client = new ChatClient(host, port, nickname)) {
            client.start();
        }
    }
}