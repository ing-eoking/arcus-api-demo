package com.jam2in.demo.client;

import net.spy.memcached.ArcusClientPool;

@FunctionalInterface
public interface ArcusPoolFactory {

    ArcusClientPool create(ArcusClientConfig config);
}
