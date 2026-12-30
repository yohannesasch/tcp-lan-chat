package com.yohannes.chat.ui.swing;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

public class LauncherProfileStore {
    public record Profile(String name, String host, int port, String nickname) {}

    private final Path filePath;

    public LauncherProfileStore() {
        String home = System.getProperty("user.home");
        this.filePath = Path.of(home, ".config", "tcp-lan-chat", "profiles.properties");
    }

    public Map<String, Profile> load() {
        Map<String, Profile> profiles = new LinkedHashMap<>();
        if (!Files.exists(filePath)) {
            profiles.put("Local-Default", new Profile("Local-Default", "127.0.0.1", 5555, "yohannes"));
            return profiles;
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(filePath)) {
            props.load(in);
            for (String key : props.stringPropertyNames()) {
                if (!key.endsWith(".host")) {
                    continue;
                }
                String name = key.substring(0, key.length() - ".host".length());
                String host = props.getProperty(name + ".host", "127.0.0.1");
                int port = Integer.parseInt(props.getProperty(name + ".port", "5555"));
                String nick = props.getProperty(name + ".nickname", "employee");
                profiles.put(name, new Profile(name, host, port, nick));
            }
        } catch (IOException | NumberFormatException ignored) {
            profiles.put("Local-Default", new Profile("Local-Default", "127.0.0.1", 5555, "yohannes"));
        }
        return profiles;
    }

    public void save(Map<String, Profile> profiles) throws IOException {
        Files.createDirectories(filePath.getParent());
        Properties props = new Properties();
        for (Profile p : profiles.values()) {
            props.setProperty(p.name() + ".host", p.host());
            props.setProperty(p.name() + ".port", String.valueOf(p.port()));
            props.setProperty(p.name() + ".nickname", p.nickname());
        }
        try (OutputStream out = Files.newOutputStream(filePath)) {
            props.store(out, "tcp-lan-chat launcher profiles");
        }
    }
}