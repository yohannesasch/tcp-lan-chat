package com.yohannes.chat.protocol;

import org.junit.jupiter.api.Test;

import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MessageCodecTest {

    @Test
    void roundTripsMessageWithPipesAndNewlines() {
        ChatMessage original = ChatMessage.text("yohannes", "hello | world\nline2%done");
        String wire = MessageCodec.encode(original);
        ChatMessage decoded = MessageCodec.decode(wire);

        assertEquals(original.type(), decoded.type());
        assertEquals(original.sender(), decoded.sender());
        assertEquals(original.payload(), decoded.payload());
        assertEquals(
                original.timestamp().truncatedTo(ChronoUnit.MILLIS),
                decoded.timestamp()
        );
    }

    @Test
    void rejectsMalformedFrame() {
        assertThrows(ProtocolException.class, () -> MessageCodec.decode("BAD_FRAME"));
        assertThrows(ProtocolException.class, () -> MessageCodec.decode("NOPE|a|123|hi"));
    }
}