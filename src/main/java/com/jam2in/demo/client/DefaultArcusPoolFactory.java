package com.jam2in.demo.client;

import net.spy.memcached.ArcusClient;
import net.spy.memcached.ArcusClientPool;
import net.spy.memcached.ConnectionFactoryBuilder;
import net.spy.memcached.auth.AuthDescriptor;
import org.springframework.stereotype.Component;

@Component
public class DefaultArcusPoolFactory implements ArcusPoolFactory {

    @Override
    public ArcusClientPool create(ArcusClientConfig config) {
        ConnectionFactoryBuilder cfb = new ConnectionFactoryBuilder();
        switch (config.getSaslMechanism()) {
            case "NONE" -> { /* no auth */ }
            default -> cfb.setAuthDescriptor(
                    AuthDescriptor.scramSha256(config.getUsername(), config.getPassword()));
        }
        if (config.isFrontCacheEnabled()) {
            cfb.setMaxFrontCacheElements(config.getFrontCacheMaxElements());
            cfb.setFrontCacheExpireTime(config.getFrontCacheExpireTime());
        }
        return ArcusClient.createArcusClientPool(
                config.getZkAddress(), config.getServiceCode(), cfb, config.getPoolSize());
    }
}
