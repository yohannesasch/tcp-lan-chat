package com.yohannes.chat.client;

import com.yohannes.chat.protocol.ChatMessage;
import com.yohannes.chat.protocol.MessageCodec;
import com.yohannes.chat.protocol.MessageType;
import com.yohannes.chat.protocol.ProtocolException;
import com.yohannes.chat.server.ServerConfig;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicBoolean;

public class ChatClient implements AutoCloseable {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private final String host;
    private final int port;
    private final String nickname;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private Socket socket;
    private BufferedReader in;
    private BufferedWriter out;

    public ChatClient(String host, int port, String nickname) {
        this.host = host;
        this.port = port;
        this.nickname = nickname;
    }

    public void start() throws IOException {
        socket = new Socket(host, port);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        running.set(true);


        send(new ChatMessage(MessageType.JOIN, nickname, "join", Instant.now()));


        Thread.ofVirtual().name("client-reader-" + nickname).start(this::readLoop);

        System.out.println("Connected to " + host + ":" + port + " as " + nickname);
        System.out.println("Commands: /ping (health check), /quit (disconnect)");

        ConsoleInputLoop inputLoop = new ConsoleInputLoop(
                text -> sendSafe(ChatMessage.text(nickname, text)),
                () -> sendSafe(new ChatMessage(MessageType.PING, nickname, "ping", Instant.now())),
                this::disconnectCleanly
        );
        inputLoop.run();
    }

    private void readLoop() {
        try {
            String line;
            while (running.get() && (line = in.readLine()) != null) {
                ChatMessage msg;
                try {
                    msg = MessageCodec.decode(line);
                } catch (ProtocolException ex) {
                    System.err.println("[protocol error] " + ex.getMessage());
                    continue;
                }
                printMessage(msg);
            }
        } catch (IOException ex) {
            if (running.get()) {
                System.err.println("Disconnected from server: " + ex.getMessage());
            }
        } finally {
            running.set(false);
            close();
        }
    }

    private void printMessage(ChatMessage msg) {
        String ts = TIME_FMT.format(msg.timestamp());
        switch (msg.type()) {
            case SYS -> System.out.println("[" + ts + "] * " + msg.payload());
            case MSG -> System.out.println("[" + ts + "] " + msg.sender() + ": " + msg.payload());
            case PONG -> System.out.println("[" + ts + "] * server pong");
            default -> System.out.println("[" + ts + "] [" + msg.type() + "] " + msg.sender() + ": " + msg.payload());
        }
    }

    private synchronized void send(ChatMessage msg) throws IOException {
        out.write(MessageCodec.encode(msg));
        out.newLine();
        out.flush();
    }

    private void sendSafe(ChatMessage msg) {
        if (!running.get()) {
            return;
        }
        try {
            send(msg);
        } catch (IOException ex) {
            System.err.println("Failed to send message: " + ex.getMessage());
            close();
        }
    }

    private void disconnectCleanly() {
        if (running.get()) {
            sendSafe(new ChatMessage(MessageType.LEAVE, nickname, "bye", Instant.now()));
        }
        close();
    }

    @Override
    public void close() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ex) {
                System.err.println("Error closing client socket: " + ex.getMessage());
            }
        }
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