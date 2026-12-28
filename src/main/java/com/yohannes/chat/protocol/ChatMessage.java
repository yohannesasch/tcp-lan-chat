package com.yohannes.chat.protocol;

import java.time.Instant;
import java.util.Objects;

public record ChatMessage(
        MessageType type,
        String sender,
        String payload,
        Instant timestamp
) {
    public ChatMessage {
        Objects.requireNonNull(type, "type must not be null");
        sender = sender == null ? "" : sender.trim();
        payload = payload == null ? "" : payload;
        timestamp = timestamp == null ? Instant.now() : timestamp;
    }

    public static ChatMessage join(String nick) {
        return new ChatMessage(MessageType.JOIN, nick, "", Instant.now());
    }

    public static ChatMessage text(String sender, String body) {
        return new ChatMessage(MessageType.MSG, sender, body, Instant.now());
    }

    public static ChatMessage system(String body) {
        return new ChatMessage(MessageType.SYS, "SERVER", body, Instant.now());
    }

    public static ChatMessage leave(String nick) {
        return new ChatMessage(MessageType.LEAVE, nick, "", Instant.now());
    }
}