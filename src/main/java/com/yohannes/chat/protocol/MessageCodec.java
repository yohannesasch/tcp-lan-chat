package com.yohannes.chat.protocol;

import java.time.Instant;

public final class MessageCodec {
    private static final int MAX_LINE_LENGTH = 8192;

    private MessageCodec() {
    }

    public static String encode(ChatMessage msg) {
        String sender = escape(msg.sender());
        String payload = escape(msg.payload());
        return msg.type().name() + "|" + sender + "|" + msg.timestamp().toEpochMilli() + "|" + payload;
    }

    public static ChatMessage decode(String line) {
        if (line == null || line.isBlank()) {
            throw new ProtocolException("Empty protocol frame");
        }
        if (line.length() > MAX_LINE_LENGTH) {
            throw new ProtocolException("Frame exceeds max length");
        }

        String[] parts = line.split("\\|", 4);
        if (parts.length < 4) {
            throw new ProtocolException("Expected 4 fields in frame: " + line);
        }

        MessageType type;
        try {
            type = MessageType.valueOf(parts[0].trim());
        } catch (IllegalArgumentException ex) {
            throw new ProtocolException("Unknown message type: " + parts[0]);
        }

        long epochMillis;
        try {
            epochMillis = Long.parseLong(parts[2].trim());
        } catch (NumberFormatException ex) {
            throw new ProtocolException("Invalid timestamp: " + parts[2]);
        }

        String sender = unescape(parts[1]);
        String payload = unescape(parts[3]);
        return new ChatMessage(type, sender, payload, Instant.ofEpochMilli(epochMillis));
    }

    private static String escape(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '%' -> sb.append("%25");
                case '|' -> sb.append("%7C");
                case '\n' -> sb.append("%0A");
                case '\r' -> sb.append("%0D");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String unescape(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '%' && i + 2 < value.length()) {
                String hex = value.substring(i + 1, i + 3);
                switch (hex) {
                    case "25" -> { sb.append('%'); i += 2; }
                    case "7C" -> { sb.append('|'); i += 2; }
                    case "0A" -> { sb.append('\n'); i += 2; }
                    case "0D" -> { sb.append('\r'); i += 2; }
                    default -> sb.append(c);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}