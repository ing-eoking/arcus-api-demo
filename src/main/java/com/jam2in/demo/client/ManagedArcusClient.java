package com.jam2in.demo.client;

import java.time.Instant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.spy.memcached.ArcusClientPool;

@Getter
@RequiredArgsConstructor
public class ManagedArcusClient {

    private final String id;
    private final ArcusClientConfig config;
    private final ArcusClientPool pool;
    private final Instant createdAt = Instant.now();
}
