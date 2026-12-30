package com.yohannes.chat.ui.swing;

import com.yohannes.chat.client.ChatConnection;
import com.yohannes.chat.client.ClientListener;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicReference;

public class SwingChatClient {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private static final Color ERROR_COLOR = new Color(165, 38, 38);
    private static final Color[] USER_COLORS = {
            new Color(12, 69, 206),   // blue
            new Color(5, 150, 105),   // emerald
            new Color(147, 51, 234),  // purple
            new Color(217, 119, 6),   // amber
            new Color(220, 38, 38),   // red
            new Color(8, 145, 178)    // cyan
    };

    private final JFrame frame;
    private final JTextField hostField;
    private final JTextField portField;
    private final JTextField nickField;
    private final JButton connectButton;
    private final JButton disconnectButton;
    private final JTextPane chatPane;
    private final StyledDocument chatDoc;
    private final DefaultListModel<String> usersModel = new DefaultListModel<>();
    private final JLabel usersHeaderLabel = new JLabel("Online Users (0)");
    private final JTextField inputField;
    private final JButton sendButton;
    private final JButton pingButton;
    private final JButton clearButton;
    private final JLabel statusLabel;

    private final AtomicReference<ChatConnection> connectionRef = new AtomicReference<>();

    public SwingChatClient(String defaultHost, int defaultPort, String defaultNickname) {
        frame = new JFrame("LAN Chat ~ Employee Desktop Client");
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.setSize(820, 520);
        frame.setLocationRelativeTo(null);

        hostField = new JTextField(defaultHost, 12);
        portField = new JTextField(String.valueOf(defaultPort), 6);
        nickField = new JTextField(defaultNickname, 12);
        connectButton = new JButton("Connect");
        disconnectButton = new JButton("Disconnect");
        disconnectButton.setEnabled(false);

        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        topBar.add(new JLabel("Host:"));
        topBar.add(hostField);
        topBar.add(new JLabel("Port:"));
        topBar.add(portField);
        topBar.add(new JLabel("Nickname:"));
        topBar.add(nickField);
        topBar.add(connectButton);
        topBar.add(disconnectButton);

        chatPane = new JTextPane();
        chatPane.setEditable(false);
        chatPane.setBackground(new Color(248, 250, 252));
        chatPane.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        chatDoc = chatPane.getStyledDocument();
        JScrollPane chatScroll = new JScrollPane(chatPane);

        JList<String> usersList = new JList<>(usersModel);
        usersList.setBackground(new Color(241, 245, 249));
        usersList.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));

        usersHeaderLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        usersHeaderLabel.setForeground(new Color(83, 246, 6));
        usersHeaderLabel.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));

        JPanel usersPanel = new JPanel(new BorderLayout());
        usersPanel.setPreferredSize(new Dimension(180, 0));
        usersPanel.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, new Color(203, 213, 225)));
        usersPanel.add(usersHeaderLabel, BorderLayout.NORTH);
        usersPanel.add(new JScrollPane(usersList), BorderLayout.CENTER);

        inputField = new JTextField();
        sendButton = new JButton("Send");
        pingButton = new JButton("Ping");
        clearButton = new JButton("Clear");
        setChatControlsEnabled(false);

        JPanel inputRow = new JPanel(new BorderLayout(6, 0));
        inputRow.add(inputField, BorderLayout.CENTER);

        JPanel actionButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        actionButtons.add(sendButton);
        actionButtons.add(pingButton);
        actionButtons.add(clearButton);
        inputRow.add(actionButtons, BorderLayout.EAST);

        statusLabel = new JLabel("Disconnected");
        statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 10, 6, 10));

        JPanel bottomPanel = new JPanel(new BorderLayout(0, 6));
        bottomPanel.setBorder(BorderFactory.createEmptyBorder(6, 8, 4, 8));
        bottomPanel.add(inputRow, BorderLayout.CENTER);
        bottomPanel.add(statusLabel, BorderLayout.SOUTH);

        frame.setLayout(new BorderLayout());
        frame.add(topBar, BorderLayout.NORTH);
        frame.add(chatScroll, BorderLayout.CENTER);
        frame.add(usersPanel, BorderLayout.EAST);
        frame.add(bottomPanel, BorderLayout.SOUTH);

        wireActions();
    }

    private void wireActions() {
        connectButton.addActionListener(e -> connect());
        disconnectButton.addActionListener(e -> disconnect());
        sendButton.addActionListener(e -> sendCurrentInput());
        inputField.addActionListener(e -> sendCurrentInput());
        pingButton.addActionListener(e -> sendCommand("/ping"));
        clearButton.addActionListener(e -> chatPane.setText(""));

        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                disconnect();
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
            appendStyled("[error] Invalid port number\n", ERROR_COLOR, true);
            return;
        }

        if (host.isEmpty() || nick.isEmpty()) {
            appendStyled("[error] Host and nickname are required\n", ERROR_COLOR, true);
            return;
        }

        connectButton.setEnabled(false);
        statusLabel.setText("Connecting to " + host + ":" + port + "...");

        Thread.ofVirtual().name("swing-connect").start(() -> {
            try {
                ClientListener listener = new ClientListener() {
                    @Override
                    public void onMessage(Instant timestamp, String sender, String payload) {
                        appendStyled("[" + TIME_FMT.format(timestamp) + "] ", new Color(100, 116, 139), false);
                        appendStyled(sender + ": ", colorForUser(sender), true);
                        appendStyled(payload + "\n", new Color(15, 23, 42), false);
                    }

                    @Override
                    public void onSystem(Instant timestamp, String payload) {
                        if (payload.startsWith("USERS:")) {
                            updateOnlineUsers(payload.substring("USERS:".length()));
                            return;
                        }
                        appendStyled("[" + TIME_FMT.format(timestamp) + "] * " + payload + "\n",
                                new Color(71, 85, 105), true);
                    }

                    @Override
                    public void onPong(Instant timestamp) {
                        appendStyled("[" + TIME_FMT.format(timestamp) + "] * server pong\n",
                                new Color(22, 163, 74), true);
                    }

                    @Override
                    public void onError(String message) {
                        appendStyled("[error] " + message + "\n", ERROR_COLOR, true);
                    }

                    @Override
                    public void onDisconnected(String reason) {
                        connectionRef.set(null);
                        SwingUtilities.invokeLater(() -> {
                            setConnectionFieldsEnabled(true);
                            setChatControlsEnabled(false);
                            connectButton.setEnabled(true);
                            disconnectButton.setEnabled(false);
                            statusLabel.setText("Disconnected"
                                    + (reason != null && !reason.isBlank() ? " (" + reason + ")" : ""));
                            usersModel.clear();
                            usersHeaderLabel.setText("Online Users (0)");
                        });
                    }
                };

                ChatConnection conn = openConnection(host, port, nick, listener);
                connectionRef.set(conn);

                SwingUtilities.invokeLater(() -> {
                    setConnectionFieldsEnabled(false);
                    setChatControlsEnabled(true);
                    connectButton.setEnabled(false);
                    disconnectButton.setEnabled(true);
                    statusLabel.setText("Connected as " + nick + " (" + host + ":" + port + ")");
                    frame.setTitle("LAN Chat — " + nick + " (" + host + ":" + port + ")");
                    inputField.requestFocusInWindow();
                });
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> {
                    connectButton.setEnabled(true);
                    disconnectButton.setEnabled(false);
                    statusLabel.setText("Connection failed");
                    appendStyled("[error] " + host + ":" + port + " — " + ex.getMessage() + "\n",
                            ERROR_COLOR, true);
                });
            }
        });
    }

    private ChatConnection openConnection(String host, int port, String nick, ClientListener listener)
            throws IOException {
        ChatConnection conn = new ChatConnection(host, port, nick, listener);
        conn.connect();
        return conn;
    }

    private void disconnect() {
        ChatConnection conn = connectionRef.getAndSet(null);
        if (conn != null) {
            conn.close();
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
        sendCommand(text);
    }

    private void sendCommand(String text) {
        ChatConnection conn = connectionRef.get();
        if (conn == null) {
            appendStyled("[error] Not connected\n", ERROR_COLOR, true);
            return;
        }
        if ("/ping".equalsIgnoreCase(text)) {
            conn.sendPing();
        } else {
            conn.sendText(text);
        }
    }

    private void updateOnlineUsers(String csvNames) {
        SwingUtilities.invokeLater(() -> {
            usersModel.clear();
            int count = 0;
            if (csvNames != null && !csvNames.isBlank()) {
                for (String name : csvNames.split(",")) {
                    String trimmed = name.trim();
                    if (!trimmed.isEmpty()) {
                        usersModel.addElement("● " + trimmed);
                        count++;
                    }
                }
            }
            usersHeaderLabel.setText("Online Users (" + count + ")");
        });
    }

    private void appendStyled(String text, Color color, boolean bold) {
        SwingUtilities.invokeLater(() -> {
            SimpleAttributeSet attrs = new SimpleAttributeSet();
            StyleConstants.setForeground(attrs, color);
            StyleConstants.setBold(attrs, bold);
            try {
                chatDoc.insertString(chatDoc.getLength(), text, attrs);
                chatPane.setCaretPosition(chatDoc.getLength());
            } catch (BadLocationException ignored) {
            }
        });
    }

    private Color colorForUser(String sender) {
        if (sender == null || sender.isEmpty()) {
            return USER_COLORS[0];
        }
        return USER_COLORS[Math.floorMod(sender.hashCode(), USER_COLORS.length)];
    }

    private void setConnectionFieldsEnabled(boolean enabled) {
        hostField.setEnabled(enabled);
        portField.setEnabled(enabled);
        nickField.setEnabled(enabled);
    }

    private void setChatControlsEnabled(boolean enabled) {
        inputField.setEnabled(enabled);
        sendButton.setEnabled(enabled);
        pingButton.setEnabled(enabled);
    }

    public void show() {
        frame.setVisible(true);
    }

    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 5555;
        String nick = args.length > 2 ? args[2] : "employee";
        SwingUtilities.invokeLater(() -> new SwingChatClient(host, port, nick).show());
    }
}