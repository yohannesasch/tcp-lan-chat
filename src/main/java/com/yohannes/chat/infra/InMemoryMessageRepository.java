package com.yohannes.chat.infra;

import com.yohannes.chat.domain.MessageRepository;
import com.yohannes.chat.protocol.ChatMessage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class InMemoryMessageRepository implements MessageRepository {
    private final int maxSize;
    private final Deque<ChatMessage> buffer = new ArrayDeque<>();

    public InMemoryMessageRepository(int maxSize) {
        if (maxSize <= 0) {
            throw new IllegalArgumentException("maxSize must be positive");
        }
        this.maxSize = maxSize;
    }

    @Override
    public synchronized void save(ChatMessage message) {
        if (buffer.size() == maxSize) {
            buffer.pollFirst();
        }
        buffer.addLast(message);
    }

    @Override
    public synchronized List<ChatMessage> recent(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        List<ChatMessage> all = new ArrayList<>(buffer);
        int fromIndex = Math.max(0, all.size() - limit);
        return List.copyOf(all.subList(fromIndex, all.size()));
    }
}