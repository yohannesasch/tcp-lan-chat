package com.yohannes.chat.domain;

import com.yohannes.chat.protocol.ChatMessage;

import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

public class ClientSession {
    private final String sessionId;
    private final BlockingQueue<ChatMessage> outboundQueue;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private volatile String nickname;

    public ClientSession(String sessionId, int queueCapacity) {
        this.sessionId = Objects.requireNonNull(sessionId, "sessionId must not be null");
        if (queueCapacity <= 0) {
            throw new IllegalArgumentException("queueCapacity must be positive");
        }
        this.outboundQueue = new ArrayBlockingQueue<>(queueCapacity);
    }

    public String sessionId() {
        return sessionId;
    }

    public String nickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public boolean isClosed() {
        return closed.get();
    }

    public boolean tryEnqueue(ChatMessage message) {
        if (closed.get()) {
            return false;
        }
        return outboundQueue.offer(message);
    }

    public ChatMessage takeOutbound() throws InterruptedException {
        return outboundQueue.take();
    }

    public int pendingCount() {
        return outboundQueue.size();
    }

    public void close() {
        closed.set(true);
        outboundQueue.clear();
    }
}