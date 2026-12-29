package com.yohannes.chat.server;

import com.yohannes.chat.protocol.ChatMessage;
import com.yohannes.chat.protocol.MessageCodec;
import com.yohannes.chat.protocol.MessageType;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatServerLoadIT {

    @Test
    void broadcastsAcrossMultipleConcurrentClientsAndCleansUp() throws Exception {
        ServerConfig config = ServerConfig.defaults().withPort(0);
        try (ChatServer server = new ChatServer(config)) {
            server.start();
            int port = server.boundPort();
            int clientCount = 10;

            List<Socket> sockets = new ArrayList<>();
            List<BufferedReader> readers = new ArrayList<>();
            List<BufferedWriter> writers = new ArrayList<>();

            try {
                for (int i = 0; i < clientCount; i++) {
                    Socket socket = new Socket("127.0.0.1", port);
                    BufferedReader in = new BufferedReader(
                            new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                    BufferedWriter out = new BufferedWriter(
                            new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
                    sockets.add(socket);
                    readers.add(in);
                    writers.add(out);

                    String nick = "user" + i;
                    out.write(MessageCodec.encode(new ChatMessage(MessageType.JOIN, nick, "hi", Instant.now())));
                    out.newLine();
                    out.flush();

                    String welcome = in.readLine();
                    assertTrue(welcome != null && welcome.contains("WELCOME " + nick));
                }


                Thread.sleep(150);
                assertEquals(clientCount, server.activeClientCount());


                String payload = "hello | world\nline2";
                writers.get(0).write(MessageCodec.encode(ChatMessage.text("user0", payload)));
                writers.get(0).newLine();
                writers.get(0).flush();


                boolean received = false;
                for (int attempt = 0; attempt < 25; attempt++) {
                    String line = readers.get(1).readLine();
                    if (line == null) {
                        break;
                    }
                    ChatMessage msg = MessageCodec.decode(line);
                    if (msg.type() == MessageType.MSG && "user0".equals(msg.sender())) {
                        assertEquals(payload, msg.payload());
                        received = true;
                        break;
                    }
                }
                assertTrue(received, "user1 should receive escaped message from user0");


                writers.get(0).write(MessageCodec.encode(new ChatMessage(MessageType.LEAVE, "user0", "bye", Instant.now())));
                writers.get(0).newLine();
                writers.get(0).flush();
                sockets.get(0).close();

                Thread.sleep(150);
                assertEquals(clientCount - 1, server.activeClientCount());
            } finally {
                for (Socket s : sockets) {
                    try {
                        s.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        }
    }
}