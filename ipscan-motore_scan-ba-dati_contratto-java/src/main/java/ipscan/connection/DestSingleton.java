package ipscan.motore.scan.ba.dati.contratto.java.connection;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.exception.DestinationAccessException;
import com.sap.cloud.sdk.cloudplatform.connectivity.exception.DestinationNotFoundException;
import com.sap.cloud.sdk.cloudplatform.connectivity.exception.HttpClientInstantiationException;
import com.sap.cloud.sdk.s4hana.connectivity.ErpConfigContext;

import org.apache.http.client.HttpClient;

public class DestSingleton {

	private static DestSingleton _instance;
	
	public static synchronized DestSingleton getInstance() 
	{
		if (_instance == null)
		{
			_instance = new DestSingleton();
		}
		return _instance;
	}
	
    private static Map<String, HttpClient> mapHttpClient;
    private static Map<String, ErpConfigContext> mapErpHttpDestination;
    
    private DestSingleton(){
    	mapHttpClient = new ConcurrentHashMap<>();
    	mapErpHttpDestination = new ConcurrentHashMap<>();
    }
	
	/*
     * 
     * This method create or return an existing ErpHttpDestination based on
     * Destination Name.
     * 
     */
    public ErpConfigContext getErpHttpDestination(String destinationName) {
        if (!mapErpHttpDestination.containsKey(destinationName)) {
            try {
                mapErpHttpDestination.put(destinationName,
                        new ErpConfigContext(destinationName));
                System.out.println("class instanced");
            } 
            catch (DestinationAccessException errorForDestinationAccess) {
                errorForDestinationAccess.printStackTrace();
                throw errorForDestinationAccess;
            } 
            catch (IllegalArgumentException errorForArgument) {
                errorForArgument.printStackTrace();
                throw errorForArgument;
            }
        }
        return mapErpHttpDestination.get(destinationName);
    }
    
    /*
     * 
     * This method create or return an existing HttpClient based on
     * Destination Name.
     * 
     */
    public HttpClient getHttpClient(String destinationName) {
        
        if (!mapHttpClient.containsKey(destinationName)) {
            try {
                mapHttpClient.put(
                    destinationName,
                    HttpClientAccessor.getHttpClient( DestinationAccessor.getDestination(destinationName) )
                );
            } 
            catch (DestinationNotFoundException destinationNotFoundException) {
                destinationNotFoundException.printStackTrace();
                throw destinationNotFoundException;
            } 
            catch (DestinationAccessException destinationAccessException) {
                destinationAccessException.printStackTrace();
                throw destinationAccessException;
            }
            catch (HttpClientInstantiationException httpClientInstantiationException) {
                httpClientInstantiationException.printStackTrace();
                throw httpClientInstantiationException;
            }
        }
        
        return mapHttpClient.get(destinationName);
        
    }



}