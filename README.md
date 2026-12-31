# 💬 TCP LAN Chat

A real-time, multi-client desktop chat application for local networks, built with **Java 25**, **TCP sockets**, and **Swing**.

A central hub manages connections and can host a local server, while each chat window shows color-coded messages and a live list of online users.

![Multi-client chat with synchronized online users](screenshots/multi-client-chat-and-roster.png)

## 📑 Contents

- [Objectives](#-objectives)
- [Features](#-features)
- [Technologies](#-technologies)
- [Architecture](#-architecture)
- [Installation and Setup](#-installation-and-setup)
- [Apache Tomcat](#-apache-tomcat)
- [Screenshots](#-screenshots)
- [Troubleshooting](#-troubleshooting)
- [Author](#-author)

## 🎯 Objectives

- Build a concurrent LAN chat system over TCP/IP, with an isolated outbound queue for each client.
- Provide one desktop hub for connection profiles, server control, and chat windows.
- Keep the online user list synchronized across all connected clients.
- Verify behavior with unit, protocol, and load tests.

## ✨ Features

**Central Hub (`ChatLauncherApp`)**
- Saved connection profiles, TCP reachability test, and LAN IP copy
- Focus or close open chat windows
- Start and stop an embedded server, with live logs

**Chat Client (`SwingChatClient`)**
- Timestamped, color-coded messages
- Live **Online Users** sidebar
- Connect, Disconnect, Send, Ping, and Clear actions

**Server**
- Multiple simultaneous clients using multithreading and virtual threads
- Unique, case-insensitive nicknames (1–24 non-whitespace characters)
- Recent message history replayed to new users
- Slow clients evicted when their bounded queue overflows

A command-line client (`ChatClient`) is also included.

## 🛠 Technologies

| Area | Tools |
|---|---|
| Language | Java 25 |
| Networking | `ServerSocket`, `Socket`, custom line-based protocol |
| Concurrency | Virtual threads, bounded queues, `ConcurrentHashMap` |
| User interface | Java Swing |
| Storage | In-memory message history (no database required) |
| Build and testing | Maven, JUnit 5, Mockito |
| Environment | Ubuntu Linux, IntelliJ IDEA, Git and GitHub |

## 🏗 Architecture

```text
tcp-lan-chat/
├── screenshots/
└── src/
    ├── main/java/com/yohannes/chat/
    │   ├── client/      # CLI client and connection handling
    │   ├── domain/      # Chat room, sessions, repository interface
    │   ├── infra/       # In-memory message repository
    │   ├── protocol/    # Message types and codec
    │   ├── server/      # Server, client handler, configuration
    │   └── ui/swing/    # Launcher hub and chat window
    └── test/java/com/yohannes/chat/
```

**How a session works**

1. The client sends `JOIN` with a nickname.
2. The server replies with `WELCOME` and recent history.
3. All clients receive an updated `USERS:` list.
4. `MSG` frames are broadcast to the room, and `PING` is answered with `PONG`.
5. On `LEAVE` or disconnect, the session is removed and the user list is updated.

## 🚀 Installation and Setup

**Prerequisites:** JDK 25, Maven, and Git

```bash
# 1. Clone the repository
git clone https://github.com/yohannesasch/tcp-lan-chat.git
cd tcp-lan-chat

# 2. Check versions
java -version
mvn -version

# 3. Build and test
mvn clean package

# 4. Start the launcher hub
mvn exec:java -Dexec.mainClass="com.yohannes.chat.ui.swing.ChatLauncherApp"
```

**Start chatting**

1. Open the **Local Server (Demo)** tab and click **Start Local Server** (default port `5555`).
2. Open the **Join Rooms** tab and enter the host and a nickname.
3. Open a chat window and click **Connect**.
4. Repeat with different nicknames to add more users.

To join from another computer on the same network, enter the server's LAN IP instead of `127.0.0.1`, and make sure the firewall allows port `5555`.

## 🐱 Apache Tomcat

This project **does not currently run on Apache Tomcat**. It is a standalone TCP and Swing application that builds without a web module or WAR file.

- Tomcat runs web applications, so it cannot host the Swing desktop windows.
- The chat server listens on its own TCP socket (`5555`), separate from Tomcat's HTTP port (`8080`).
- Run the project with the launcher hub as described above.

A Tomcat deployment would require adding a WAR module with a `ServletContextListener` that starts and stops `ChatServer`. Desktop clients would still connect on port `5555`.

## 📸 Screenshots

### Central Hub: Join Rooms
Connection profiles, TCP test, and open chat windows.

![Central hub Join Rooms tab](screenshots/central-hub-join-rooms.png)

### Local Server: Stopped
The server tab before the port is bound.

![Local server stopped](screenshots/central-hub-server-stopped.png)

### Local Server: Running
The embedded server listening on port 5555.

![Local server running](screenshots/central-hub-server-running.png)

### Chat Client: Disconnected
The initial window before connecting.

![Disconnected chat client](screenshots/client-disconnected-initial.png)

### Chat Client: Connected
A single user in the online list.

![Connected client with one user](screenshots/client-single-user-roster.png)

### Multi-Client Chat
Three users chatting with synchronized online lists.

![Three clients chatting](screenshots/multi-client-chat-and-roster.png)

## 🔧 Troubleshooting

| Problem | Solution |
|---|---|
| Port `5555` already in use | Stop the old server process or choose another port. |
| Online Users stays at `0` | Confirm the client is connected and no outdated server is still running. |
| Nickname rejected | Choose a name that is not in use, with no spaces and at most 24 characters. |

**Tests:** run `mvn test` for `ChatRoomTest` and `MessageCodecTest`. `ChatServerLoadIT` is an integration test, which Maven runs with `mvn verify` when the Failsafe plugin is configured.

## 👤 Author

**Yohannes Aschalew**, third-year Software Engineering student at Adama Science and Technology University (ASTU).