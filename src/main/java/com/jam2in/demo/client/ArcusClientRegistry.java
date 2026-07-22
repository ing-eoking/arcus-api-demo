package com.jam2in.demo.client;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import jakarta.annotation.PreDestroy;
import net.spy.memcached.ArcusClientPool;
import org.springframework.stereotype.Component;

@Component
public class ArcusClientRegistry {

    /** id is used verbatim in URL paths (/clients/{id}), so restrict to URL-safe chars. */
    private static final Pattern NAME_PATTERN = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private final Map<String, ManagedArcusClient> clients = new ConcurrentHashMap<>();
    private final ArcusPoolFactory poolFactory;

    public ArcusClientRegistry(ArcusPoolFactory poolFactory) {
        this.poolFactory = poolFactory;
    }

    public ManagedArcusClient create(ArcusClientConfig config) {
        String id = validateName(config.getName());
        if (clients.containsKey(id)) {
            throw new IllegalArgumentException("이미 존재하는 클라이언트 이름입니다: " + id);
        }
        ArcusClientPool pool = poolFactory.create(config);
        ManagedArcusClient client = new ManagedArcusClient(id, config, pool);
        // Re-check atomically so two concurrent creates can't both win the same name.
        if (clients.putIfAbsent(id, client) != null) {
            shutdownQuietly(client);
            throw new IllegalArgumentException("이미 존재하는 클라이언트 이름입니다: " + id);
        }
        return client;
    }

    private static String validateName(String name) {
        String id = name == null ? "" : name.trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("이름을 입력하세요");
        }
        if (!NAME_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException("이름은 영문/숫자/._- 문자만, 1~64자여야 합니다: " + id);
        }
        return id;
    }

    public List<ManagedArcusClient> list() {
        return clients.values().stream()
                .sorted(Comparator.comparing(ManagedArcusClient::getCreatedAt))
                .toList();
    }

    public ManagedArcusClient get(String id) {
        return clients.get(id);
    }

    public boolean remove(String id) {
        ManagedArcusClient client = clients.remove(id);
        if (client == null) {
            return false;
        }
        shutdownQuietly(client);
        return true;
    }

    @PreDestroy
    public void shutdownAll() {
        clients.values().forEach(this::shutdownQuietly);
        clients.clear();
    }

    private void shutdownQuietly(ManagedArcusClient client) {
        try {
            if (client.getPool() != null) {
                client.getPool().shutdown();
            }
        } catch (RuntimeException ignored) {
            // best-effort cleanup; a client that failed mid-creation may not shut down cleanly
        }
    }
}
