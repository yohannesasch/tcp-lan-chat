package com.yohannes.chat.domain;

import com.yohannes.chat.protocol.ChatMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ChatRoom {
    private final MessageRepository repository;
    private final ConcurrentHashMap<String, ClientSession> sessionsById = new ConcurrentHashMap<>();
    private final Set<String> activeNicknames = ConcurrentHashMap.newKeySet();

    public ChatRoom(MessageRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
    }

    public record JoinResult(boolean accepted, String reason, List<ChatMessage> history) {
    }

    public JoinResult join(ClientSession session, String requestedNick, int historyLimit) {
        Objects.requireNonNull(session, "session must not be null");
        String nick = requestedNick == null ? "" : requestedNick.trim();
        if (nick.isEmpty() || nick.length() > 24 || nick.matches(".*\\s+.*")) {
            return new JoinResult(false, "Invalid nickname (1-24 non-whitespace chars)", List.of());
        }

        String normalized = nick.toLowerCase(Locale.ROOT);
        if (!activeNicknames.add(normalized)) {
            return new JoinResult(false, "Nickname already in use", List.of());
        }

        session.setNickname(nick);
        sessionsById.put(session.sessionId(), session);

        List<ChatMessage> history = repository.recent(historyLimit);
        ChatMessage sysJoin = ChatMessage.system(nick + " joined the room");
        repository.save(sysJoin);
        broadcast(sysJoin, session.sessionId());

        return new JoinResult(true, "OK", history);
    }

    public void postMessage(ClientSession senderSession, String rawText) {
        if (senderSession == null || senderSession.isClosed() || senderSession.nickname() == null) {
            return;
        }
        String text = rawText == null ? "" : rawText.trim();
        if (text.isEmpty()) {
            return;
        }
        ChatMessage msg = ChatMessage.text(senderSession.nickname(), text);
        repository.save(msg);
        broadcast(msg, null);
    }

    public List<ClientSession> broadcast(ChatMessage message, String excludeSessionId) {
        List<ClientSession> slowOrDead = new ArrayList<>();
        for (ClientSession session : sessionsById.values()) {
            if (session.sessionId().equals(excludeSessionId)) {
                continue;
            }
            if (!session.tryEnqueue(message)) {
                slowOrDead.add(session);
            }
        }
        for (ClientSession bad : slowOrDead) {
            leave(bad.sessionId());
            bad.close();
        }
        return slowOrDead;
    }

    public void leave(String sessionId) {
        ClientSession removed = sessionsById.remove(sessionId);
        if (removed == null) {
            return;
        }
        String nick = removed.nickname();
        if (nick != null) {
            activeNicknames.remove(nick.toLowerCase(Locale.ROOT));
            ChatMessage sysLeave = ChatMessage.system(nick + " left the room");
            repository.save(sysLeave);
            broadcast(sysLeave, sessionId);
        }
        removed.close();
    }

    public List<String> activeNicknames() {
        return sessionsById.values().stream()
                .map(ClientSession::nickname)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    public void broadcastUserRoster() {
        String payload = "USERS:" + String.join(",", activeNicknames());
        ChatMessage rosterMsg = ChatMessage.system(payload);
        for (ClientSession session : sessionsById.values()) {
            if (!session.isClosed()) {
                session.tryEnqueue(rosterMsg);
            }
        }
    }

    public int activeClientCount() {
        return sessionsById.size();
    }

    public List<ChatMessage> recentHistory(int limit) {
        return repository.recent(limit);
    }
}