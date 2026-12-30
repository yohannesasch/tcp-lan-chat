package com.yohannes.chat.ui.swing;

import com.yohannes.chat.client.ChatConnection;
import com.yohannes.chat.client.ClientListener;
import com.yohannes.chat.server.ServerConfig;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class SwingChatClient implements ClientListener {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private final JFrame frame;
    private final JTextField hostField;
    private final JTextField portField;
    private final JTextField nickField;
    private final JButton connectButton;
    private final JButton disconnectButton;
    private final JTextArea chatArea;
    private final JScrollPane scrollPane;
    private final JTextField inputField;
    private final JButton sendButton;
    private final JButton pingButton;
    private final JButton clearButton;
    private final JLabel statusLabel;

    private volatile ChatConnection connection;

    public SwingChatClient(String defaultHost, int defaultPort, String defaultNick) {
        frame = new JFrame("LAN Chat ~ Employee Desktop Client");
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.setSize(760, 520);
        frame.setLocationRelativeTo(null);

        hostField = new JTextField(defaultHost, 12);
        portField = new JTextField(String.valueOf(defaultPort), 6);
        nickField = new JTextField(defaultNick, 12);
        connectButton = new JButton("Connect");
        disconnectButton = new JButton("Disconnect");
        disconnectButton.setEnabled(false);

        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        topBar.setBorder(BorderFactory.createEtchedBorder());
        topBar.add(new JLabel("Host:"));
        topBar.add(hostField);
        topBar.add(new JLabel("Port:"));
        topBar.add(portField);
        topBar.add(new JLabel("Nickname:"));
        topBar.add(nickField);
        topBar.add(connectButton);
        topBar.add(disconnectButton);

        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        scrollPane = new JScrollPane(chatArea);

        inputField = new JTextField();
        inputField.setEnabled(false);
        sendButton = new JButton("Send");
        sendButton.setEnabled(false);
        pingButton = new JButton("Ping");
        pingButton.setEnabled(false);
        clearButton = new JButton("Clear");

        JPanel composer = new JPanel(new BorderLayout(8, 0));
        composer.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        composer.add(inputField, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.add(sendButton);
        actions.add(pingButton);
        actions.add(clearButton);
        composer.add(actions, BorderLayout.EAST);

        statusLabel = new JLabel("Disconnected");
        statusLabel.setBorder(BorderFactory.createEmptyBorder(2, 10, 6, 10));

        JPanel bottomPanel = new JPanel(new BorderLayout());
        bottomPanel.add(composer, BorderLayout.CENTER);
        bottomPanel.add(statusLabel, BorderLayout.SOUTH);

        frame.setLayout(new BorderLayout());
        frame.add(topBar, BorderLayout.NORTH);
        frame.add(scrollPane, BorderLayout.CENTER);
        frame.add(bottomPanel, BorderLayout.SOUTH);

        wireEvents();
    }

    private void wireEvents() {
        connectButton.addActionListener(e -> connect());
        disconnectButton.addActionListener(e -> disconnect());
        sendButton.addActionListener(e -> sendCurrentInput());
        inputField.addActionListener(e -> sendCurrentInput());
        pingButton.addActionListener(e -> {
            ChatConnection active = connection;
            if (active != null && active.isConnected()) {
                active.sendPing();
            }
        });
        clearButton.addActionListener(e -> chatArea.setText(""));

        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                ChatConnection active = connection;
                if (active != null) {
                    active.disconnectCleanly();
                }
                frame.dispose();
            }
        });
    }

    private void connect() {
        String host = hostField.getText().trim();
        String nick = nickField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException ex) {
            appendLine("[error] Invalid port number");
            return;
        }
        if (host.isEmpty() || nick.isEmpty()) {
            appendLine("[error] Host and nickname are required");
            return;
        }

        setConnectedState(true);
        statusLabel.setText("Connecting to " + host + ":" + port + "...");

        Thread.ofVirtual().name("swing-connect").start(() -> {
            ChatConnection conn = new ChatConnection(host, port, nick, this);
            try {
                conn.connect();
                connection = conn;
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Connected as " + nick + " (" + host + ":" + port + ")");
                    inputField.requestFocusInWindow();
                });
            } catch (IOException ex) {
                connection = null;
                SwingUtilities.invokeLater(() -> {
                    setConnectedState(false);
                    statusLabel.setText("Connection failed");
                    appendLine("[error] " + ex.getMessage());
                });
            }
        });
    }

    private void disconnect() {
        ChatConnection active = connection;
        if (active != null) {
            Thread.ofVirtual().name("swing-disconnect").start(active::disconnectCleanly); //
        }
    }

    private void sendCurrentInput() {
        String text = inputField.getText().trim();
        if (text.isEmpty()) {
            return;
        }
        inputField.setText("");
        if ("/quit".equalsIgnoreCase(text) || "/exit".equalsIgnoreCase(text)) {
            disconnect();
            return;
        }
        if ("/ping".equalsIgnoreCase(text)) {
            ChatConnection active = connection;
            if (active != null && active.isConnected()) {
                active.sendPing();
            }
            return;
        }
        ChatConnection active = connection;
        if (active != null && active.isConnected()) {
            active.sendText(text);
        }
    }

    private void setConnectedState(boolean connected) {
        hostField.setEnabled(!connected);
        portField.setEnabled(!connected);
        nickField.setEnabled(!connected);
        connectButton.setEnabled(!connected);
        disconnectButton.setEnabled(connected);
        inputField.setEnabled(connected);
        sendButton.setEnabled(connected);
        pingButton.setEnabled(connected);
    }

    private void appendLine(String line) {
        SwingUtilities.invokeLater(() -> { //
            chatArea.append(line + "\n");
            chatArea.setCaretPosition(chatArea.getDocument().getLength());
        });
    }

    @Override
    public void onMessage(Instant timestamp, String sender, String payload) {
        appendLine("[" + TIME_FMT.format(timestamp) + "] " + sender + ": " + payload);
    }

    @Override
    public void onSystem(Instant timestamp, String payload) {
        appendLine("[" + TIME_FMT.format(timestamp) + "] * " + payload);
    }

    @Override
    public void onPong(Instant timestamp) {
        appendLine("[" + TIME_FMT.format(timestamp) + "] * server pong");
    }

    @Override
    public void onError(String message) {
        appendLine("[error] " + message);
    }

    @Override
    public void onDisconnected(String reason) {
        connection = null;
        SwingUtilities.invokeLater(() -> {
            setConnectedState(false);
            statusLabel.setText(reason);
            appendLine("* " + reason);
        });
    }

    public void show() {
        frame.setVisible(true);
    }

    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : ServerConfig.DEFAULT_PORT;
        String nick = args.length > 2 ? args[2] : "emp-" + (System.currentTimeMillis() % 1000);

        SwingUtilities.invokeLater(() -> new SwingChatClient(host, port, nick).show()); //
    }
}