package com.jam2in.demo.client;

import lombok.Data;

@Data
public class ArcusClientConfig {

    private String name;
    private String zkAddress;
    private String serviceCode;
    private String username;
    private String password;
    private String saslMechanism = "SCRAM-SHA-256"; // SCRAM-SHA-256 | NONE
    private int poolSize = 4;
    private boolean frontCacheEnabled;
    private int frontCacheMaxElements = 10000;
    private int frontCacheExpireTime = 5;
}
