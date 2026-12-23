package com.ttrp.manager.config;


import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.live-state")
public record LiveStateStoreProperties(
        StoreType store,
        String keyPrefix
) {

    private enum StoreType{
        MEMORY,
        REDIS
    }

    public LiveStateStoreProperties {
        if(store == null){
            store = StoreType.MEMORY;
        }
        if(keyPrefix == null || keyPrefix.isBlank()){
            keyPrefix = "ttrp:dev";
        }
    }

}
