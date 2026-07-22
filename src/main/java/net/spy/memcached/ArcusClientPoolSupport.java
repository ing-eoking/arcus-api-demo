package net.spy.memcached;

/**
 * Friend accessor: {@link ArcusClientPool#getAllClients()} is package-private, but the front
 * cache lives on each individual {@link ArcusClient}. Placed in the {@code net.spy.memcached}
 * package so it can reach that accessor without changing how the pool is created.
 */
public final class ArcusClientPoolSupport {

    private ArcusClientPoolSupport() {
    }

    public static ArcusClient[] clients(ArcusClientPool pool) {
        return pool.getAllClients();
    }
}
