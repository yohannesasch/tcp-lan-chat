package com.yohannes.chat.client;

import java.time.Instant;

public interface ClientListener {
    void onMessage(Instant timestamp, String sender, String payload);

    void onSystem(Instant timestamp, String payload);

    void onPong(Instant timestamp);

    void onError(String message);

    void onDisconnected(String reason);
}