package com.enel.ipscan.service;

import java.util.*;

import javax.servlet.http.HttpServletResponse;

import org.apache.http.HttpResponse;
import org.apache.http.NameValuePair;
import org.apache.http.client.HttpClient;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.util.EntityUtils;

import com.enel.ipscan.constant.Constants;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpDestination;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class PlatformTokenService {

    protected String getPlatformToken () {
        log.info("PlatformTokenService.getPlatformToken - START");

        String token  = "";
        try {
            //String clientId = System.getenv("CLIENT_ID");
            //String clientSecret = System.getenv("CLIENT_SECRET");

            String userNameRap = System.getenv("userNameGridActivity");
            String userPassRap = System.getenv("passwordGridActivity");

            HttpPost requestToken = new HttpPost();
            requestToken.addHeader("content-type", "application/x-www-form-urlencoded");
            //post.addHeader("Authorization", getBasicAuthenticationHeader(clientId, clientSecret));

            ArrayList<NameValuePair> nameValuePairs = new ArrayList<NameValuePair>();
            nameValuePairs.add(new BasicNameValuePair(Constants.USERNAME, userNameRap));
            nameValuePairs.add(new BasicNameValuePair(Constants.PASSWORD, userPassRap));
            nameValuePairs.add(new BasicNameValuePair("grant_type", Constants.PASSWORD));
            //nameValuePairs.add(new BasicNameValuePair("scope", "pod_" + UUID.randomUUID()));
            requestToken.setEntity(new UrlEncodedFormEntity(nameValuePairs));

            // Chiamata per il recupero del Token
            HttpDestination destination = DestinationAccessor.getDestination(Constants.GRID_ACTIVITY_TOKEN).asHttp()
                    .decorate(DefaultErpHttpDestination::new);
            HttpClient client = HttpClientAccessor.getHttpClient(destination);
            HttpResponse response = client.execute(requestToken);

            int statusCode = response.getStatusLine().getStatusCode();
            log.info("ApplicationService.getPlatformToken - statusCode: {}", statusCode);
            if (statusCode == HttpServletResponse.SC_OK) {
                String jsonEntity = EntityUtils.toString(response.getEntity());
                JsonObject jsonObject = new Gson().fromJson(jsonEntity, JsonObject.class);
                token = jsonObject.get("access_token").getAsString();
            }
        } catch (Exception e) {
            log.info("PlatformTokenService.getPlatformToken - ERROR: {} - STACK_TRACE: {}", e.getMessage(), e.getStackTrace());
        }
        log.info("PlatformTokenService.getPlatformToken - END");
        return token;
    }

    public String getBasicAuthenticationHeader(String username, String password) {
        log.info("PlatformTokenService.getBasicAuthenticationHeader - START");

        String result = "";
        String valueToEncode = username.concat(":").concat(password);
        log.info("PlatformTokenService.getBasicAuthenticationHeader - RESULT: {}", valueToEncode);

        result =  "Basic " + Base64.getEncoder().encodeToString(valueToEncode.getBytes());

        log.info("PlatformTokenService.getBasicAuthenticationHeader - RESULT: {}", result);
        log.info("PlatformTokenService.getBasicAuthenticationHeader - END");
        return result;
    }
}
