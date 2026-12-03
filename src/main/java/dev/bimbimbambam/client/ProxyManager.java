package dev.bimbimbambam.client;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

import io.netty.channel.ChannelHandler;
import io.netty.handler.proxy.HttpProxyHandler;
import io.netty.handler.proxy.ProxyHandler;
import io.netty.handler.proxy.Socks4ProxyHandler;
import io.netty.handler.proxy.Socks5ProxyHandler;

/**
 * Builds the Netty proxy handler that {@code ClientConnectionProxyMixin} puts first in every outgoing
 * server connection (joins and server-list pings). The handler redirects the TCP connect to the proxy,
 * runs the SOCKS/HTTP CONNECT handshake for the real server address, and buffers Minecraft's packets until
 * it succeeds. If the handshake fails (bad login, proxy refuses the target, timeout) the buffered packets
 * are dropped and the channel is closed with the proxy's error, so the join screen shows that error;
 * nothing is ever sent to the server directly.
 */
public final class ProxyManager {
    public static final String HANDLER_NAME = "bimbimbambam_proxy";
    private static final long CONNECT_TIMEOUT_MS = 10_000;

    private static volatile ProxySettings settings;

    private ProxyManager() {}

    /** Called once at startup with the live settings object (edited by the proxy screen). */
    public static void init(ProxySettings s) {
        settings = s;
    }

    public static boolean active() {
        ProxySettings s = settings;
        return s != null && s.active();
    }

    /** The handler for a new connection, or null to connect directly. Runs on the Netty thread. */
    public static ChannelHandler newHandler() {
        ProxySettings s = settings;
        if (s == null || !s.active()) return null;
        // Resolved here: the handler connects to this address itself, past Bootstrap's resolver.
        InetSocketAddress proxy = new InetSocketAddress(s.host, s.port);
        String user = s.username.isEmpty() ? null : s.username;
        String pass = s.password.isEmpty() ? null : s.password;
        ProxyHandler handler = switch (s.type) {
            case SOCKS5 -> new Socks5ProxyHandler(proxy, user, pass);
            case SOCKS4 -> new Socks4ProxyHandler(proxy, user);
            case HTTP -> user == null ? new HttpProxyHandler(proxy) : new HttpProxyHandler(proxy, user, pass == null ? "" : pass);
        };
        handler.setConnectTimeoutMillis(CONNECT_TIMEOUT_MS);
        return handler;
    }

    /** Opens a plain TCP connection to the proxy (no handshake). Blocking; call off the render thread. */
    public static String testReachable(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 5000);
            return null;
        } catch (IOException | IllegalArgumentException | SecurityException e) {
            return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
        }
    }
}
