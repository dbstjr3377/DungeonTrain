package io.github.dbstjr3377.dungeontrain.pack;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** jar에 든 리소스팩을 직접 내려받게 해 준다. config에 url이 있으면 그 주소를 대신 보낸다. */
public final class PackServer {
    private static final String RESOURCE = "resourcepack.zip";
    private static final int THREADS = 4;

    private static HttpServer server;
    private static ExecutorService executor;

    private PackServer() {}

    public static void start(JavaPlugin plugin) {
        stop();
        ConfigurationSection config = plugin.getConfig();
        ResourcePackSender sender = config.getString("resource-pack.url", "").isBlank()
                ? serve(plugin, config)
                : ResourcePackSender.fromConfig(config, plugin.getLogger());
        if (sender != null) {
            plugin.getServer().getPluginManager().registerEvents(sender, plugin);
        }
    }

    public static void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    /** 실패하면 이유를 로그에 남기고 null을 돌려준다. 서버는 팩 없이 계속 돈다. */
    private static ResourcePackSender serve(JavaPlugin plugin, ConfigurationSection config) {
        int port = config.getInt("resource-pack.port");
        if (port <= 0) {
            plugin.getLogger().info("resource-pack.url이 비어 있고 port가 0이라 리소스팩을 보내지 않습니다.");
            return null;
        }

        byte[] zip;
        try (InputStream in = plugin.getResource(RESOURCE)) {
            if (in == null) {
                plugin.getLogger().warning("jar에 " + RESOURCE + "이 없어 리소스팩을 보내지 않습니다.");
                return null;
            }
            zip = in.readAllBytes();
        } catch (IOException e) {
            plugin.getLogger().warning("jar의 " + RESOURCE + "을 읽지 못해 리소스팩을 보내지 않습니다: " + e);
            return null;
        }
        String sha1 = sha1(zip);
        String path = "/pack-" + sha1.substring(0, 8) + ".zip";

        String publicHost = config.getString("resource-pack.public-host", "").trim();
        if (!publicHost.isEmpty() && uri(publicHost, port, path) == null) {
            plugin.getLogger().warning("resource-pack.public-host는 http://와 포트를 뺀 주소여야 합니다. 무시합니다: " + publicHost);
            publicHost = "";
        }

        try {
            open(port, path, zip);
        } catch (IOException | IllegalArgumentException e) {
            plugin.getLogger().warning("포트 " + port + "을(를) 열지 못해 리소스팩을 보내지 않습니다: " + e.getMessage());
            return null;
        }
        plugin.getLogger().info("리소스팩을 TCP 포트 " + port + "에서 제공합니다: " + path + " (" + zip.length / 1024 + "KB)");

        String fixedHost = publicHost;
        return new ResourcePackSender(player -> uriFor(plugin, player, fixedHost, port, path), sha1);
    }

    static void open(int port, String path, byte[] zip) throws IOException {
        // 요청을 보내다 마는 연결이 몇 개 없는 스레드를 붙잡지 못하게 한다(초). 첫 HttpServer가 만들어질 때 읽힌다.
        setDefault("sun.net.httpserver.maxReqTime", "30");
        setDefault("sun.net.httpserver.maxRspTime", "300");

        server = HttpServer.create(new InetSocketAddress(port), 0);
        executor = Executors.newFixedThreadPool(THREADS,
                Thread.ofPlatform().daemon().name("dungeontrain-pack-", 1).factory());
        server.setExecutor(executor);
        server.createContext("/", exchange -> handle(exchange, path, zip));
        server.start();
    }

    private static void setDefault(String key, String value) {
        if (System.getProperty(key) == null) {
            System.setProperty(key, value);
        }
    }

    private static void handle(HttpExchange exchange, String path, byte[] zip) throws IOException {
        try (exchange) {
            boolean get = exchange.getRequestMethod().equals("GET");
            if (!get && !exchange.getRequestMethod().equals("HEAD")) {
                exchange.getResponseHeaders().set("Allow", "GET, HEAD");
                exchange.sendResponseHeaders(405, -1);
            } else if (!path.equals(exchange.getRequestURI().getPath())) {
                exchange.sendResponseHeaders(404, -1);
            } else {
                exchange.getResponseHeaders().set("Content-Type", "application/zip");
                if (get) {
                    exchange.sendResponseHeaders(200, zip.length);
                    exchange.getResponseBody().write(zip);
                } else {
                    exchange.getResponseHeaders().set("Content-Length", String.valueOf(zip.length));
                    exchange.sendResponseHeaders(200, -1);
                }
            }
        }
    }

    /** 플레이어가 실제로 접속에 쓴 주소라야 그 플레이어의 컴퓨터에서 닿는다. */
    private static URI uriFor(JavaPlugin plugin, Player player, String publicHost, int port, String path) {
        InetSocketAddress virtual = player.getVirtualHost();
        String[] hosts = {publicHost, virtual == null ? "" : virtual.getHostString(), plugin.getServer().getIp()};
        for (String host : hosts) {
            URI uri = uri(host, port, path);
            if (uri != null) {
                return uri;
            }
        }
        plugin.getLogger().warning(player.getName() + "에게 보낼 리소스팩 주소를 알 수 없습니다. "
                + "config.yml의 resource-pack.public-host에 서버 주소를 적어 주세요.");
        return null;
    }

    /** 주소로 쓸 수 없는 호스트면 null. */
    static URI uri(String host, int port, String path) {
        String name = cleanHost(host);
        if (name.isEmpty()) {
            return null;
        }
        boolean ipv6 = name.indexOf(':') >= 0;
        if (!ipv6 && !name.matches("[A-Za-z0-9._-]+")) {
            return null;
        }
        try {
            return URI.create("http://" + (ipv6 ? "[" + name + "]" : name) + ":" + port + path);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 프록시, 포지, SRV 레코드가 주소 뒤에 붙인 것을 잘라낸다. */
    private static String cleanHost(String host) {
        if (host == null) {
            return "";
        }
        String name = host.strip();
        for (String mark : new String[] {"\0", "/"}) {
            int cut = name.indexOf(mark);
            if (cut >= 0) {
                name = name.substring(0, cut);
            }
        }
        while (name.endsWith(".")) {
            name = name.substring(0, name.length() - 1);
        }
        if (name.startsWith("[") && name.endsWith("]")) {
            name = name.substring(1, name.length() - 1);
        }
        return name;
    }

    private static String sha1(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
