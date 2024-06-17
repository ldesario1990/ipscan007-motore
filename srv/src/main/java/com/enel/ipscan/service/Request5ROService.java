package com.enel.ipscan.service;

import java.nio.charset.StandardCharsets;
import java.util.*;

import javax.servlet.http.HttpServletResponse;

import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.util.EntityUtils;

import com.enel.ipscan.constant.Constants;
import com.enel.ipscan.dto.PayloadDTO;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpDestination;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.mesafwfactors.FinalizarActuacionStaging;

@Slf4j
public class Request5ROService {
    
    public void executeRequest(PayloadDTO dto, String idWorksite, FinalizarActuacionStaging finalizarActuacion) {
        log.info("Request5ROService.executeRequest - START");
        log.info("Request5ROService.executeRequest - idWorksite: {}", idWorksite);

        String token = new PlatformTokenService().getPlatformToken();
        String endpoint = ((String)dto.get("endpoint"));
        dto.remove("endpoint");
        log.info("Request5ROService.executeRequest - endpoint: {}", endpoint);
        
        Gson newGson = new Gson();
        
        String newJson = newGson.toJson(dto.getPayload());
        if (!endpoint.equals(Constants.SAVE_IMAGE_ENDPOINT)) {
            log.info("Request5ROService.executeRequest - newJson: {}", newJson);
        }
        
        StringEntity entity = new StringEntity(newJson, StandardCharsets.UTF_8);
        
        HttpPost request = new HttpPost(endpoint);
        request.setEntity(entity);
        request.addHeader("Authorization", "Bearer ".concat(token));
        request.addHeader("Accept", "*/*");
        request.addHeader("Content-Type", "application/json");
            
        HttpDestination destination = DestinationAccessor.getDestination(Constants.DEST_WEB_5RO).asHttp()
            .decorate(DefaultErpHttpDestination::new);
        HttpClient client = HttpClientAccessor.getHttpClient(destination);
        HttpResponse response = null;

        try {
            response = client.execute(request);

            int statusCode = response.getStatusLine().getStatusCode();
            log.info("Request5ROService.executeRequest - statusCode: {}", statusCode);

            if (statusCode == HttpServletResponse.SC_OK) {
                HttpEntity responseEntity = response.getEntity();
                String entityContent = EntityUtils.toString(responseEntity);
                log.info("Request5ROService.executeRequest - responseEntity: {}", entityContent);
                Gson gsonEntity = new Gson();
                JsonObject jsonObjectEntity = gsonEntity.fromJson(entityContent, JsonObject.class);
                if (jsonObjectEntity.has("output") && endpoint.equals(Constants.FINALIZAR_ACTUATION_ENDPOINT) && jsonObjectEntity.getAsJsonObject("output").has("idActuacion")) {
                    log.info("Request5ROService.executeRequest - Response has output and idActuacion");
                    JsonObject outpuJsonObject = jsonObjectEntity.getAsJsonObject("output");
                    if (null != outpuJsonObject.get("idActuacion")) {
                        int idActuacion = outpuJsonObject.get("idActuacion").getAsInt();
                        log.info("Request5ROService.executeRequest - idWorksite: {} - idActuacion: {}", idWorksite, idActuacion);
                        if (null != finalizarActuacion) {
                            FinalizarActuacionStagingService.updateFinalizarActuacionStaging(finalizarActuacion);
                        }
                    } else {
                        log.info("Request5ROService.executeRequest - idWorksite: {} - idActuacion is NULL", idWorksite);
                    }
                }
            } else {
                log.info("Request5ROService.executeRequest - idWorksite: {} - Request5RO Error", idWorksite);
            }

        } catch (Exception e) {
            log.info("Request5ROService.executeRequest - ERROR: {} - STACK_TRACE: {}", e.getMessage(), e.getStackTrace());
        } finally {
            if (response instanceof AutoCloseable) {
                try {
                    ((AutoCloseable) response).close();
                    log.info("Request5ROService.executeRequest - Close Response");
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }

            if (client instanceof AutoCloseable) {
                try {
                    ((AutoCloseable) client).close();
                    log.info("Request5ROService.executeRequest - Close Client");
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }

        log.info("Request5ROService.executeRequest - END");
    }
}
