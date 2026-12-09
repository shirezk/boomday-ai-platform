package com.marketing.generator.dto;

import lombok.Data;

@Data
public class StoredObject {

    private String storageType;

    private String objectKey;

    private String url;

    private Long size;

    public StoredObject() {
    }

    public StoredObject(String storageType, String objectKey, String url, Long size) {
        this.storageType = storageType;
        this.objectKey = objectKey;
        this.url = url;
        this.size = size;
    }
}
