package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.proxy.HttpProxyHandler;
import io.netty.handler.proxy.ProxyHandler;
import io.netty.handler.proxy.Socks4ProxyHandler;
import io.netty.handler.proxy.Socks5ProxyHandler;

/**
 * The proxy path end to end, outside the game: a Netty client set up the way the mixin does it (proxy
 * handler first in the pipeline) connects through a minimal SOCKS5 server to an echo server, writing
 * before the handshake finishes as Minecraft does right after connect.
 */
class ProxyManagerTest {
    private EventLoopGroup group;

    @AfterEach
    void tearDown() {
        ProxyManager.init(null);
        if (group != null) group.shutdownGracefully(0, 1, TimeUnit.SECONDS);
    }

    private static ProxySettings settings(ProxySettings.Type type, int port, String user, String pass) {
        ProxySettings s = new ProxySettings();
        s.enabled = true;
        s.type = type;
        s.host = "127.0.0.1";
        s.port = port;
        s.username = user;
        s.password = pass;
        return s;
    }

    @Test
    void offOrEmptyHostMeansDirect() {
        ProxyManager.init(null);
        assertNull(ProxyManager.newHandler());
        ProxySettings s = settings(ProxySettings.Type.SOCKS5, 1080, "", "");
        s.enabled = false;
        ProxyManager.init(s);
        assertFalse(ProxyManager.active());
        assertNull(ProxyManager.newHandler());
        s.enabled = true;
        s.host = "";
        assertNull(ProxyManager.newHandler());
    }

    @Test
    void handlerMatchesType() {
        ProxyManager.init(settings(ProxySettings.Type.SOCKS5, 1080, "u", "p"));
        assertInstanceOf(Socks5ProxyHandler.class, ProxyManager.newHandler());
        ProxyManager.init(settings(ProxySettings.Type.SOCKS4, 1080, "u", ""));
        assertInstanceOf(Socks4ProxyHandler.class, ProxyManager.newHandler());
        ProxyManager.init(settings(ProxySettings.Type.HTTP, 8080, "", ""));
        assertInstanceOf(HttpProxyHandler.class, ProxyManager.newHandler());
    }

    @Test
    void portParsing() {
        assertEquals(25565, ProxySettings.parsePort(" 25565 "));
        assertEquals(-1, ProxySettings.parsePort("0"));
        assertEquals(-1, ProxySettings.parsePort("70000"));
        assertEquals(-1, ProxySettings.parsePort("abc"));
    }

    @Test
    void sanitizeTurnsOffWithoutHost() {
        ProxySettings s = new ProxySettings();
        s.enabled = true;
        s.host = "  ";
        s.port = -5;
        s.type = null;
        s.sanitize();
        assertFalse(s.enabled);
        assertEquals(1080, s.port);
        assertEquals(ProxySettings.Type.SOCKS5, s.type);
    }

    @Test
    void socks5WithAuthReachesTheServer() throws Exception {
        try (ServerSocket echo = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
             ServerSocket socks = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            Thread echoThread = serveOnce(echo, ProxyManagerTest::echo);
            AtomicInteger proxiedPort = new AtomicInteger();
            Thread socksThread = serveOnce(socks, client -> socks5(client, "alice", "secret", proxiedPort));

            ProxyManager.init(settings(ProxySettings.Type.SOCKS5, socks.getLocalPort(), "alice", "secret"));
            String reply = connectAndSend(new InetSocketAddress(InetAddress.getLoopbackAddress(), echo.getLocalPort()), "hello");

            assertEquals("hello", reply);
            assertEquals(echo.getLocalPort(), proxiedPort.get(), "the proxy was asked for the real server");
            echoThread.join(2000);
            socksThread.join(2000);
        }
    }

    @Test
    void wrongPasswordFailsTheConnect() throws Exception {
        try (ServerSocket socks = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            serveOnce(socks, client -> socks5(client, "alice", "secret", new AtomicInteger()));
            ProxyManager.init(settings(ProxySettings.Type.SOCKS5, socks.getLocalPort(), "alice", "wrong"));
            group = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
            Channel ch = clientBootstrap(new CompletableFuture<>())
                    .connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), 25565)).syncUninterruptibly().channel();
            // Minecraft writes its handshake right away; it must be held, then dropped with the channel.
            ch.writeAndFlush(Unpooled.copiedBuffer("handshake", StandardCharsets.UTF_8));
            ProxyHandler proxy = (ProxyHandler) ch.pipeline().get(ProxyManager.HANDLER_NAME);
            assertTrue(proxy.connectFuture().await(5, TimeUnit.SECONDS), "handshake should finish (fail), not hang");
            assertFalse(proxy.connectFuture().isSuccess(), "a rejected login must not count as connected");
            assertTrue(ch.closeFuture().await(5, TimeUnit.SECONDS), "the channel closes, so the join shows an error");
        }
    }

    @Test
    void reachTestReportsClosedPort() throws IOException {
        int port;
        try (ServerSocket s = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            port = s.getLocalPort();
            assertNull(ProxyManager.testReachable("127.0.0.1", port));
        }
        assertTrue(ProxyManager.testReachable("127.0.0.1", port) != null);
    }

    // ---------------------------------------------------------------- helpers

    private Bootstrap clientBootstrap(CompletableFuture<String> reply) {
        return new Bootstrap().group(group).channel(NioSocketChannel.class).handler(new ChannelInitializer<Channel>() {
            @Override
            protected void initChannel(Channel ch) {
                ch.pipeline().addLast(new SimpleChannelInboundHandler<ByteBuf>() {
                    @Override
                    protected void channelRead0(ChannelHandlerContext ctx, ByteBuf msg) {
                        reply.complete(msg.toString(StandardCharsets.UTF_8));
                    }
                });
                // Same as the mixin: added first, at the end of the initializer.
                ChannelHandler proxy = ProxyManager.newHandler();
                if (proxy != null) ch.pipeline().addFirst(ProxyManager.HANDLER_NAME, proxy);
            }
        });
    }

    private String connectAndSend(InetSocketAddress target, String text) throws Exception {
        group = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
        CompletableFuture<String> reply = new CompletableFuture<>();
        Channel ch = clientBootstrap(reply).connect(target).syncUninterruptibly().channel();
        ch.writeAndFlush(Unpooled.copiedBuffer(text, StandardCharsets.UTF_8)).syncUninterruptibly();
        String r = reply.get(5, TimeUnit.SECONDS);
        ch.close().syncUninterruptibly();
        return r;
    }

    private interface Handler {
        void handle(Socket s) throws IOException;
    }

    private static Thread serveOnce(ServerSocket server, Handler h) {
        Thread t = new Thread(() -> {
            try (Socket s = server.accept()) {
                h.handle(s);
            } catch (IOException ignored) {
                // test server: the client side asserts
            }
        });
        t.setDaemon(true);
        t.start();
        return t;
    }

    private static void echo(Socket s) throws IOException {
        InputStream in = s.getInputStream();
        byte[] buf = new byte[256];
        int n = in.read(buf);
        if (n > 0) s.getOutputStream().write(buf, 0, n);
    }

    /** RFC 1928/1929: username/password auth, IPv4 CONNECT, then relays one exchange to the target. */
    private static void socks5(Socket client, String user, String pass, AtomicInteger targetPort) throws IOException {
        DataInputStream in = new DataInputStream(client.getInputStream());
        OutputStream out = client.getOutputStream();
        in.readUnsignedByte(); // version
        int methods = in.readUnsignedByte();
        in.readNBytes(methods);
        out.write(new byte[] {5, 2}); // username/password
        in.readUnsignedByte(); // auth version
        String u = new String(in.readNBytes(in.readUnsignedByte()), StandardCharsets.UTF_8);
        String p = new String(in.readNBytes(in.readUnsignedByte()), StandardCharsets.UTF_8);
        if (!u.equals(user) || !p.equals(pass)) {
            out.write(new byte[] {1, 1});
            return;
        }
        out.write(new byte[] {1, 0});
        in.readUnsignedByte(); // version
        in.readUnsignedByte(); // CONNECT
        in.readUnsignedByte(); // reserved
        int atyp = in.readUnsignedByte();
        byte[] addr = atyp == 1 ? in.readNBytes(4) : atyp == 4 ? in.readNBytes(16) : in.readNBytes(in.readUnsignedByte());
        int port = in.readUnsignedShort();
        targetPort.set(port);
        try (Socket target = new Socket(atyp == 3 ? InetAddress.getByName(new String(addr, StandardCharsets.US_ASCII))
                : InetAddress.getByAddress(addr), port)) {
            out.write(new byte[] {5, 0, 0, 1, 127, 0, 0, 1, 0, 0});
            out.flush();
            byte[] buf = new byte[256];
            int n = in.read(buf);
            target.getOutputStream().write(buf, 0, n);
            n = target.getInputStream().read(buf);
            out.write(buf, 0, n);
            out.flush();
        }
    }
}
