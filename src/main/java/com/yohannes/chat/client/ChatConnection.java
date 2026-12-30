package com.yohannes.chat.client;

import com.yohannes.chat.protocol.ChatMessage;
import com.yohannes.chat.protocol.MessageCodec;
import com.yohannes.chat.protocol.MessageType;
import com.yohannes.chat.protocol.ProtocolException;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

public class ChatConnection implements AutoCloseable {
    private final String host;
    private final int port;
    private final String nickname;
    private final ClientListener listener;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean disconnectNotified = new AtomicBoolean(false);

    private Socket socket;
    private BufferedReader in;
    private BufferedWriter out;

    public ChatConnection(String host, int port, String nickname, ClientListener listener) {
        this.host = Objects.requireNonNull(host, "host");
        this.port = port;
        this.nickname = Objects.requireNonNull(nickname, "nickname");
        this.listener = Objects.requireNonNull(listener, "listener");
    }

    public String nickname() {
        return nickname;
    }

    public boolean isConnected() {
        return running.get();
    }

    public void connect() throws IOException {
        socket = new Socket(host, port);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        running.set(true);
        disconnectNotified.set(false);

        send(new ChatMessage(MessageType.JOIN, nickname, "join", Instant.now()));
        Thread.ofVirtual().name("client-reader-" + nickname).start(this::readLoop); //
    }

    public void sendText(String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        sendSafe(ChatMessage.text(nickname, text));
    }

    public void sendPing() {
        sendSafe(new ChatMessage(MessageType.PING, nickname, "ping", Instant.now()));
    }

    public void disconnectCleanly() {
        if (running.get()) {
            sendSafe(new ChatMessage(MessageType.LEAVE, nickname, "bye", Instant.now()));
        }
        closeWithReason("Disconnected");
    }

    private void readLoop() {
        String reason = "Connection closed";
        try {
            String line;
            while (running.get() && (line = in.readLine()) != null) {
                ChatMessage msg;
                try {
                    msg = MessageCodec.decode(line);
                } catch (ProtocolException ex) {
                    listener.onError("[protocol error] " + ex.getMessage());
                    continue;
                }
                dispatch(msg);
            }
        } catch (IOException ex) {
            if (running.get()) {
                reason = "Disconnected from server: " + ex.getMessage();
            }
        } finally {
            closeWithReason(reason);
        }
    }

    private void dispatch(ChatMessage msg) {
        switch (msg.type()) {
            case SYS -> listener.onSystem(msg.timestamp(), msg.payload());
            case MSG -> listener.onMessage(msg.timestamp(), msg.sender(), msg.payload());
            case PONG -> listener.onPong(msg.timestamp());
            default -> listener.onSystem(
                    msg.timestamp(),
                    "[" + msg.type() + "] " + msg.sender() + ": " + msg.payload()
            );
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
            listener.onError("Failed to send message: " + ex.getMessage());
            closeWithReason("Send error: " + ex.getMessage());
        }
    }

    private void closeWithReason(String reason) {
        boolean wasRunning = running.getAndSet(false);
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ex) {
                listener.onError("Error closing socket: " + ex.getMessage());
            }
        }
        if ((wasRunning || running.get() == false) && disconnectNotified.compareAndSet(false, true)) {
            listener.onDisconnected(reason);
        }
    }

    @Override
    public void close() {
        disconnectCleanly();
    }
}