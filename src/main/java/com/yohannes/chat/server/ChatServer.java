package com.yohannes.chat.server;

import com.yohannes.chat.domain.ChatRoom;
import com.yohannes.chat.infra.InMemoryMessageRepository;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

public class ChatServer implements AutoCloseable {
    private final ServerConfig config;
    private final ChatRoom room;
    private final Semaphore capacity;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private ServerSocket serverSocket;

    public ChatServer(ServerConfig config) {
        this.config = config;
        this.room = new ChatRoom(new InMemoryMessageRepository(config.historySize()));
        this.capacity = new Semaphore(config.maxClients());
    }

    public void start() throws IOException {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        serverSocket = new ServerSocket(config.port());
        System.out.println("ChatServer listening on port " + serverSocket.getLocalPort());
        Thread.ofVirtual().name("tcp-accept-loop").start(this::acceptLoop);
    }

    public int boundPort() {
        if (serverSocket == null) {
            throw new IllegalStateException("Server not started");
        }
        return serverSocket.getLocalPort();
    }

    public int activeClientCount() {
        return room.activeClientCount();
    }

    private void acceptLoop() {
        while (running.get()) {
            try {
                Socket clientSocket = serverSocket.accept();
                if (!capacity.tryAcquire()) {
                    clientSocket.close();
                    continue;
                }
                ClientHandler handler = new ClientHandler(clientSocket, room, config, capacity::release);
                Thread.ofVirtual().name("client-handler").start(handler);
            } catch (SocketException closed) {
                if (!running.get()) {
                    break;
                }
            } catch (IOException ex) {
                if (running.get()) {
                    System.err.println("Accept error: " + ex.getMessage());
                }
            }
        }
    }

    @Override
    public void close() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ex) {
                System.err.println("Error closing server socket: " + ex.getMessage());
            }
        }
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        int port = ServerConfig.DEFAULT_PORT;
        if (args.length > 0) {
            port = Integer.parseInt(args[0]);
        }
        try (ChatServer server = new ChatServer(ServerConfig.defaults().withPort(port))) {
            server.start();
            Thread.currentThread().join();
        }
    }
}