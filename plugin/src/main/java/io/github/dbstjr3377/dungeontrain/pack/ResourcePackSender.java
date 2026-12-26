package io.github.dbstjr3377.dungeontrain.pack;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** 접속한 플레이어에게 config.yml에 적힌 리소스팩을 보낸다. */
public final class ResourcePackSender implements Listener {
    // 팩이 갱신되어도 같은 id를 써야 클라이언트가 이전 팩을 교체한다.
    private static final UUID PACK_ID =
            UUID.nameUUIDFromBytes("dungeontrain".getBytes(StandardCharsets.UTF_8));

    private final ResourcePackRequest request;

    private ResourcePackSender(ResourcePackRequest request) {
        this.request = request;
    }

    /** 설정이 비어 있거나 잘못되었으면 이유를 로그에 남기고 null을 돌려준다. */
    public static ResourcePackSender fromConfig(ConfigurationSection config, Logger logger) {
        String url = config.getString("resource-pack.url", "").trim();
        String sha1 = config.getString("resource-pack.sha1", "").trim().toLowerCase(Locale.ROOT);

        if (url.isEmpty() || sha1.isEmpty()) {
            logger.info("리소스팩 url 또는 sha1이 비어 있어 리소스팩을 보내지 않습니다.");
            return null;
        }
        if (!sha1.matches("[0-9a-f]{40}")) {
            logger.warning("resource-pack.sha1이 16진수 40자가 아니어서 리소스팩을 보내지 않습니다: " + sha1);
            return null;
        }
        URI uri = parseHttpUri(url);
        if (uri == null) {
            logger.warning("resource-pack.url이 올바른 http(s) 주소가 아니어서 리소스팩을 보내지 않습니다: " + url);
            return null;
        }

        logger.info("접속한 플레이어에게 리소스팩을 보냅니다: " + uri);
        return new ResourcePackSender(ResourcePackRequest.resourcePackRequest()
                .packs(ResourcePackInfo.resourcePackInfo(PACK_ID, uri, sha1))
                .build());
    }

    private static URI parseHttpUri(String url) {
        try {
            URI uri = URI.create(url);
            boolean http = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
            return http && uri.getHost() != null ? uri : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @EventHandler
    void onJoin(PlayerJoinEvent event) {
        event.getPlayer().sendResourcePacks(request);
    }
}
