package com.jam2in.demo.client;

import net.spy.memcached.ArcusClient;
import net.spy.memcached.ArcusClientPool;
import net.spy.memcached.ConnectionFactoryBuilder;
import net.spy.memcached.auth.AuthDescriptor;
import net.spy.memcached.transcoders.SerializingTranscoder;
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
        // Disable value compression: the threshold is the only gate
        // (data.length > threshold), so Integer.MAX_VALUE means no value ever qualifies.
        SerializingTranscoder transcoder = new SerializingTranscoder();
        transcoder.setCompressionThreshold(Integer.MAX_VALUE);
        cfb.setTranscoder(transcoder);
        return ArcusClient.createArcusClientPool(
                config.getZkAddress(), config.getServiceCode(), cfb, config.getPoolSize());
    }
}
