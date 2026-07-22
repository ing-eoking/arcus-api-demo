package com.jam2in.demo.client;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArcusClientRegistryTest {

    private ArcusClientRegistry registry;
    private AtomicInteger poolCreations;

    @BeforeEach
    void setUp() {
        // stub factory: no real ZooKeeper connection in unit tests (null pool is fine)
        poolCreations = new AtomicInteger();
        registry = new ArcusClientRegistry(config -> {
            poolCreations.incrementAndGet();
            return null;
        });
    }

    private ArcusClientConfig config(String name) {
        ArcusClientConfig config = new ArcusClientConfig();
        config.setName(name);
        config.setZkAddress("127.0.0.1:2181");
        config.setServiceCode("test");
        config.setUsername("user");
        config.setPassword("pass");
        return config;
    }

    @Test
    void usesNameAsId() {
        ManagedArcusClient client = registry.create(config("my-client"));
        assertEquals("my-client", client.getId());
    }

    @Test
    void trimsNameBeforeUsingAsId() {
        assertEquals("padded", registry.create(config("  padded  ")).getId());
    }

    @Test
    void getReturnsRegisteredClient() {
        ManagedArcusClient created = registry.create(config("alpha"));

        ManagedArcusClient found = registry.get("alpha");

        assertNotNull(found);
        assertEquals("alpha", found.getId());
        assertEquals("test", found.getConfig().getServiceCode());
    }

    @Test
    void getReturnsNullForUnknownId() {
        assertNull(registry.get("nope"));
    }

    @Test
    void listReturnsClientsInCreationOrder() {
        registry.create(config("a"));
        registry.create(config("b"));

        List<ManagedArcusClient> clients = registry.list();

        assertEquals(2, clients.size());
        assertEquals("a", clients.get(0).getId());
        assertEquals("b", clients.get(1).getId());
    }

    @Test
    void removeDeletesClient() {
        registry.create(config("gone"));

        assertTrue(registry.remove("gone"));
        assertNull(registry.get("gone"));
        assertFalse(registry.remove("gone"));
    }

    @Test
    void shutdownAllClearsRegistry() {
        registry.create(config("a"));
        registry.create(config("b"));

        registry.shutdownAll();

        assertTrue(registry.list().isEmpty());
    }

    @Test
    void rejectsBlankNameWithoutCreatingPool() {
        assertThrows(IllegalArgumentException.class, () -> registry.create(config("   ")));
        assertThrows(IllegalArgumentException.class, () -> registry.create(config(null)));
        assertEquals(0, poolCreations.get());
    }

    @Test
    void rejectsInvalidCharsWithoutCreatingPool() {
        assertThrows(IllegalArgumentException.class, () -> registry.create(config("has space")));
        assertThrows(IllegalArgumentException.class, () -> registry.create(config("slash/name")));
        assertEquals(0, poolCreations.get());
    }

    @Test
    void rejectsDuplicateName() {
        registry.create(config("dup"));
        assertThrows(IllegalArgumentException.class, () -> registry.create(config("dup")));
    }
}
