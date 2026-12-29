package com.yohannes.chat.domain;

import com.yohannes.chat.protocol.ChatMessage;

import java.util.List;

public interface MessageRepository {
    void save(ChatMessage message);

    List<ChatMessage> recent(int limit);
}