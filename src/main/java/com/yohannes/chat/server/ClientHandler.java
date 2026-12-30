package com.yohannes.chat.server;

import com.yohannes.chat.domain.ChatRoom;
import com.yohannes.chat.domain.ClientSession;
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
import java.util.UUID;

public class ClientHandler implements Runnable {
    private final Socket socket;
    private final ChatRoom room;
    private final ServerConfig config;
    private final ClientSession session;
    private final Runnable onClose;

    public ClientHandler(Socket socket, ChatRoom room, ServerConfig config, Runnable onClose) {
        this.socket = Objects.requireNonNull(socket, "socket must not be null");
        this.room = Objects.requireNonNull(room, "room must not be null");
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.onClose = onClose == null ? () -> {} : onClose;
        this.session = new ClientSession(UUID.randomUUID().toString(), config.clientQueueCapacity());
    }

    @Override
    public void run() {
        Thread writerThread = null;
        try (socket;
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter out = new BufferedWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {

            if (!handleHandshake(in, out)) {
                return;
            }

            writerThread = Thread.ofVirtual().name("writer-" + session.nickname()).start(() -> writeLoop(out));
            room.broadcastUserRoster();

            String line;
            while (!session.isClosed() && (line = in.readLine()) != null) {
                ChatMessage message;
                try {
                    message = MessageCodec.decode(line);
                } catch (ProtocolException ex) {
                    sendImmediate(out, ChatMessage.system("ERROR: " + ex.getMessage()));
                    continue;
                }

                switch (message.type()) {
                    case MSG -> room.postMessage(session, message.payload());
                    case PING -> session.tryEnqueue(
                            new ChatMessage(MessageType.PONG, "server", "pong", Instant.now())
                    );
                    case LEAVE -> {
                        return;
                    }
                    default -> sendImmediate(out, ChatMessage.system("ERROR: unexpected " + message.type()));
                }
            }
        } catch (IOException ignored) {
        } finally {
            room.leave(session.sessionId());
            try {
                room.broadcastUserRoster();
            } catch (Exception ignored) {
            }
            session.close();
            if (writerThread != null) {
                writerThread.interrupt();
            }
            onClose.run();
        }
    }

    private boolean handleHandshake(BufferedReader in, BufferedWriter out) throws IOException {
        String firstLine = in.readLine();
        if (firstLine == null) {
            return false;
        }
        ChatMessage joinMsg;
        try {
            joinMsg = MessageCodec.decode(firstLine);
        } catch (ProtocolException ex) {
            sendImmediate(out, ChatMessage.system("ERROR: " + ex.getMessage()));
            return false;
        }
        if (joinMsg.type() != MessageType.JOIN) {
            sendImmediate(out, ChatMessage.system("ERROR: expected JOIN frame first"));
            return false;
        }

        ChatRoom.JoinResult result = room.join(session, joinMsg.sender(), config.historyReplayLimit());
        if (!result.accepted()) {
            sendImmediate(out, ChatMessage.system("ERROR: " + result.reason()));
            return false;
        }

        sendImmediate(out, ChatMessage.system("WELCOME " + session.nickname()));
        for (ChatMessage historical : result.history()) {
            sendImmediate(out, historical);
        }
        return true;
    }

    private void writeLoop(BufferedWriter out) {
        try {
            while (!session.isClosed()) {
                ChatMessage msg = session.takeOutbound();
                sendImmediate(out, msg);
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (IOException ignored) {
            session.close();
        }
    }

    private static synchronized void sendImmediate(BufferedWriter out, ChatMessage msg) throws IOException {
        out.write(MessageCodec.encode(msg));
        out.newLine();
        out.flush();
    }
}