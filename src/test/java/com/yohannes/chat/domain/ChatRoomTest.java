package com.yohannes.chat.domain;

import com.yohannes.chat.infra.InMemoryMessageRepository;
import com.yohannes.chat.protocol.ChatMessage;
import com.yohannes.chat.protocol.MessageType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatRoomTest {

    @Test
    void rejectsDuplicateNicknameCaseInsensitive() {
        ChatRoom room = new ChatRoom(new InMemoryMessageRepository(50));
        ClientSession s1 = new ClientSession("id-1", 16);
        ClientSession s2 = new ClientSession("id-2", 16);

        assertTrue(room.join(s1, "Yohannes", 10).accepted());
        ChatRoom.JoinResult dup = room.join(s2, "yohannes", 10);

        assertFalse(dup.accepted());
        assertEquals(1, room.activeClientCount());
    }

    @Test
    void replaysHistoryAndBroadcastsMessages() throws InterruptedException {
        MessageRepository repo = new InMemoryMessageRepository(50);
        ChatRoom room = new ChatRoom(repo);

        ClientSession alice = new ClientSession("a", 16);
        ClientSession bob = new ClientSession("b", 16);

        room.join(alice, "alice", 10);
        room.postMessage(alice, "hello room");

        ChatRoom.JoinResult bobJoin = room.join(bob, "bob", 10);
        assertTrue(bobJoin.accepted());
        assertEquals(2, bobJoin.history().size());

        ChatMessage firstAliceMsg = alice.takeOutbound();
        assertEquals(MessageType.MSG, firstAliceMsg.type());
    }

    @Test
    void evictsSlowConsumerWhenOutboundQueueIsFull() throws InterruptedException {
        ChatRoom room = new ChatRoom(new InMemoryMessageRepository(50));
        ClientSession slow = new ClientSession("slow", 1);
        ClientSession fast = new ClientSession("fast", 16);

        room.join(slow, "slow", 0);
        room.join(fast, "fast", 0);

        room.postMessage(fast, "msg-1");
        room.postMessage(fast, "msg-2");

        assertTrue(slow.isClosed());
        assertEquals(1, room.activeClientCount());
        assertEquals("msg-1", fast.takeOutbound().payload());
    }
}