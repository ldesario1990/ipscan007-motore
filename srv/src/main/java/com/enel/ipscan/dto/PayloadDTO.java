package com.enel.ipscan.dto;

import java.util.HashMap;
import java.util.Map;

import lombok.Getter;

@Getter
public class PayloadDTO {

    private Map<String, Object> payload = new HashMap<>();

    public PayloadDTO(String endpoint, String companyCode, String mkey, String md5) {
        payload.put("endpoint", endpoint);
        payload.put("companyCode", companyCode);
        payload.put("mkey", mkey);
        payload.put("md5", md5);
        payload.put("usuario", "");
        payload.put("token", "");
    }

    public PayloadDTO add(String key, String value) {
        payload.put(key, value);
        return this;
    }

    public PayloadDTO remove(Object obj) {
        payload.remove(obj);
        return this;
    }

    public Object get(String field) {
        return this.payload.get(field);
    }
}
