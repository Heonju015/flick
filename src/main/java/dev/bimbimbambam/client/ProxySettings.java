package dev.bimbimbambam.client;

/**
 * Proxy for server connections, set from the Multiplayer screen. Unlike the combat modules this stays on
 * across restarts once you turn it on: the server list would otherwise ping without it.
 *
 * <p>The password is stored in plain text in the mod's config file, like every other setting.
 */
public final class ProxySettings {
    public enum Type {
        SOCKS5, SOCKS4, HTTP;

        public Type next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public boolean enabled = false;
    public Type type = Type.SOCKS5;
    public String host = "";
    public int port = 1080;
    /** SOCKS5 / HTTP basic auth; SOCKS4 sends only the username (as its user id). Empty = none. */
    public String username = "";
    public String password = "";

    void sanitize() {
        if (type == null) type = Type.SOCKS5;
        host = host == null ? "" : host.trim();
        if (username == null) username = "";
        if (password == null) password = "";
        if (!validPort(port)) port = 1080;
        if (host.isEmpty()) enabled = false;
    }

    /** On and pointing somewhere. */
    public boolean active() {
        return enabled && !host.isEmpty() && validPort(port);
    }

    public static boolean validPort(int port) {
        return port >= 1 && port <= 65535;
    }

    /** Parses a port field; -1 when it isn't a valid port. */
    public static int parsePort(String text) {
        try {
            int p = Integer.parseInt(text.trim());
            return validPort(p) ? p : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
