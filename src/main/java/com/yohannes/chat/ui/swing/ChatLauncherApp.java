package com.yohannes.chat.ui.swing;

import com.yohannes.chat.server.ChatServer;
import com.yohannes.chat.server.ServerConfig;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

public class ChatLauncherApp {
    private record ManagedWindow(String label, JFrame frame) {
        @Override
        public String toString() {
            return label;
        }
    }

    private final LauncherProfileStore profileStore = new LauncherProfileStore();
    private final Map<String, LauncherProfileStore.Profile> profiles = new LinkedHashMap<>();
    private final List<ManagedWindow> openWindows = new CopyOnWriteArrayList<>();

    private final JFrame frame;
    private final JComboBox<String> profileCombo;
    private final JTextField hostField;
    private final JTextField portField;
    private final JTextField nickField;
    private final DefaultListModel<ManagedWindow> windowListModel = new DefaultListModel<>();
    private final JLabel statusLabel;

    private final JTextField serverPortField;
    private final JButton startServerButton;
    private final JButton stopServerButton;
    private final JTextArea serverLogArea;
    private volatile ChatServer localServer;

    public ChatLauncherApp() {
        profiles.putAll(profileStore.load());

        frame = new JFrame("LAN Chat ~ Central Hub");
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setSize(680, 460);
        frame.setLocationRelativeTo(null);

        LauncherProfileStore.Profile initial = profiles.values().iterator().next();
        profileCombo = new JComboBox<>(profiles.keySet().toArray(String[]::new));
        hostField = new JTextField(initial.host(), 14);
        portField = new JTextField(String.valueOf(initial.port()), 6);
        nickField = new JTextField(initial.nickname(), 12);
        statusLabel = new JLabel("LAN IP: " + detectLanIp());

        serverPortField = new JTextField(String.valueOf(ServerConfig.DEFAULT_PORT), 6);
        startServerButton = new JButton("Start Local Server");
        stopServerButton = new JButton("Stop Server");
        stopServerButton.setEnabled(false);
        serverLogArea = new JTextArea();
        serverLogArea.setEditable(false);
        serverLogArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Join Rooms", buildJoinTab());
        tabs.addTab("Local Server (Demo)", buildServerTab());

        frame.setLayout(new BorderLayout());
        frame.add(tabs, BorderLayout.CENTER);
        frame.add(statusLabel, BorderLayout.SOUTH);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 10, 6, 10));

        wireEvents();
        applySelectedProfile();
    }

    private JPanel buildJoinTab() {
        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel form = new JPanel(new GridLayout(4, 2, 8, 8));
        form.add(new JLabel("Saved Profile:"));
        form.add(profileCombo);
        form.add(new JLabel("Host / Server IP:"));
        form.add(hostField);
        form.add(new JLabel("Port:"));
        form.add(portField);
        form.add(new JLabel("Nickname:"));
        form.add(nickField);

        JButton joinButton = new JButton("Join Chat Room");
        JButton saveProfileButton = new JButton("Save Profile");
        JButton testTcpButton = new JButton("Test TCP");
        JButton copyIpButton = new JButton("Copy LAN IP");

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        actions.add(joinButton);
        actions.add(saveProfileButton);
        actions.add(testTcpButton);
        actions.add(copyIpButton);

        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.add(form, BorderLayout.CENTER);
        top.add(actions, BorderLayout.SOUTH);

        JList<ManagedWindow> windowList = new JList<>(windowListModel);
        JButton focusButton = new JButton("Focus Window");
        JButton closeAllButton = new JButton("Close All Windows");

        JPanel listActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        listActions.add(focusButton);
        listActions.add(closeAllButton);

        JPanel center = new JPanel(new BorderLayout(0, 4));
        center.setBorder(BorderFactory.createTitledBorder("Open Chat Windows"));
        center.add(new JScrollPane(windowList), BorderLayout.CENTER);
        center.add(listActions, BorderLayout.SOUTH);

        root.add(top, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);

        joinButton.addActionListener(e -> launchRoomWindow());
        saveProfileButton.addActionListener(e -> saveCurrentProfile());
        testTcpButton.addActionListener(e -> testTcpReachability());
        copyIpButton.addActionListener(e -> copyLanIpToClipboard());

        focusButton.addActionListener(e -> {
            ManagedWindow selected = windowList.getSelectedValue();
            if (selected != null) {
                selected.frame().toFront();
                selected.frame().requestFocus();
            }
        });
        closeAllButton.addActionListener(e -> {
            for (ManagedWindow mw : new ArrayList<>(openWindows)) {
                mw.frame().dispose();
            }
            openWindows.clear();
            windowListModel.clear();
        });

        return root;
    }

    private JPanel buildServerTab() {
        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        controls.add(new JLabel("Listen Port:"));
        controls.add(serverPortField);
        controls.add(startServerButton);
        controls.add(stopServerButton);

        root.add(controls, BorderLayout.NORTH);
        root.add(new JScrollPane(serverLogArea), BorderLayout.CENTER);

        startServerButton.addActionListener(e -> startLocalServer());
        stopServerButton.addActionListener(e -> stopLocalServer());
        return root;
    }

    private void wireEvents() {
        profileCombo.addActionListener(e -> applySelectedProfile());
    }

    private void applySelectedProfile() {
        String selected = (String) profileCombo.getSelectedItem();
        if (selected == null) {
            return;
        }
        LauncherProfileStore.Profile p = profiles.get(selected);
        if (p != null) {
            hostField.setText(p.host());
            portField.setText(String.valueOf(p.port()));
            nickField.setText(p.nickname());
        }
    }

    private void saveCurrentProfile() {
        String name = JOptionPane.showInputDialog(frame, "Profile name:", profileCombo.getSelectedItem());
        if (name == null || name.isBlank()) {
            return;
        }
        String trimmedName = name.trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(frame, "Port must be a valid number.", "Invalid Port", JOptionPane.ERROR_MESSAGE);
            return;
        }
        LauncherProfileStore.Profile profile = new LauncherProfileStore.Profile(
                trimmedName, hostField.getText().trim(), port, nickField.getText().trim()
        );
        profiles.put(trimmedName, profile);
        try {
            profileStore.save(profiles);
            profileCombo.removeAllItems();
            for (String key : profiles.keySet()) {
                profileCombo.addItem(key);
            }
            profileCombo.setSelectedItem(trimmedName);
            statusLabel.setText("Saved profile: " + trimmedName);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(frame, "Failed to save profile: " + ex.getMessage());
        }
    }

    private void launchRoomWindow() {
        String host = hostField.getText().trim();
        String nick = nickField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(frame, "Port must be a valid number.", "Invalid Port", JOptionPane.ERROR_MESSAGE);
            return;
        }
        if (host.isEmpty() || nick.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Host and nickname are required.", "Missing Input", JOptionPane.WARNING_MESSAGE);
            return;
        }

        SwingChatClient client = new SwingChatClient(host, port, nick);
        client.show();
        JFrame roomFrame = getRoomFrame(client);
        if (roomFrame != null) {
            ManagedWindow entry = new ManagedWindow(nick + " @ " + host + ":" + port, roomFrame);
            openWindows.add(entry);
            windowListModel.addElement(entry);
            roomFrame.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosed(java.awt.event.WindowEvent e) {
                    openWindows.remove(entry);
                    SwingUtilities.invokeLater(() -> windowListModel.removeElement(entry));
                }
            });
        }
    }

    private JFrame getRoomFrame(SwingChatClient client) {
        try {
            var field = SwingChatClient.class.getDeclaredField("frame");
            field.setAccessible(true);
            return (JFrame) field.get(client);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private void testTcpReachability() {
        String host = hostField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException ex) {
            statusLabel.setText("Invalid port for TCP test.");
            return;
        }
        statusLabel.setText("Testing " + host + ":" + port + "...");
        Thread.ofVirtual().start(() -> {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(host, port), 1500);
                SwingUtilities.invokeLater(() -> statusLabel.setText("TCP reachable: " + host + ":" + port));
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> statusLabel.setText("TCP unreachable: " + ex.getMessage()));
            }
        });
    }

    private void copyLanIpToClipboard() {
        String ip = detectLanIp();
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(ip), null);
        statusLabel.setText("Copied LAN IP: " + ip);
    }

    private void startLocalServer() {
        int port;
        try {
            port = Integer.parseInt(serverPortField.getText().trim());
        } catch (NumberFormatException ex) {
            appendServerLog("[error] Invalid port");
            return;
        }
        startServerButton.setEnabled(false);
        stopServerButton.setEnabled(true);
        appendServerLog("Starting local ChatServer on port " + port + "...");

        Thread.ofVirtual().name("hub-local-server").start(() -> {
            try {
                int historyLimit = 100;
                ServerConfig config = new ServerConfig(port, 32, historyLimit, 16_384, historyLimit);
                ChatServer server = new ChatServer(config);
                localServer = server;
                server.start();
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    appendServerLog("[error] " + ex.getMessage());
                    startServerButton.setEnabled(true);
                    stopServerButton.setEnabled(false);
                });
            }
        });
    }

    private void stopLocalServer() {
        ChatServer current = localServer;
        if (current != null) {
            current.close();
            localServer = null;
            appendServerLog("Local server stopped.");
        }
        startServerButton.setEnabled(true);
        stopServerButton.setEnabled(false);
    }

    private void appendServerLog(String line) {
        SwingUtilities.invokeLater(() -> {
            serverLogArea.append(line + "\n");
            serverLogArea.setCaretPosition(serverLogArea.getDocument().getLength());
        });
    }

    private static String detectLanIp() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                    continue;
                }
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (IOException ignored) {
        }
        return "127.0.0.1";
    }

    public void show() {
        frame.setVisible(true);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ChatLauncherApp().show());
    }
}