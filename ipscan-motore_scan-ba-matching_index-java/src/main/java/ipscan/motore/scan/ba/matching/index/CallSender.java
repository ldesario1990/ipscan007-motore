package ipscan.motore.scan.ba.matching.index;

import org.apache.http.client.HttpClient;
import org.apache.http.HttpResponse;
import org.apache.http.entity.StringEntity;
import org.apache.http.client.methods.HttpPost;
import ipscan.motore.scan.ba.matching.index.connection.DestSingleton;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;

import com.google.gson.JsonObject;
import com.google.gson.JsonArray;

import java.io.UnsupportedEncodingException;

import com.google.gson.Gson;

public class CallSender {
	
	/*
	* COSA FA QUESTA FUNZIONE
		* Input : JSONObject fatto così:
		oggettoPerNotifica = {
					oggettoPerNotifica: [{
								controllore: controllo.controllore,
								tipo: controllo.tipo,
								ragioneSociale: controllo.ragione_sociale,
								uoperDescr: controllo.descrizione_unita_operativa,
								indirizzo: controllo.indirizzo
							}],
					fonte: "assegnazioneControllo"
				};
		1) piglia il JSONObject e lo adegua per la chiamata
		2) fa una chiamata POST alla servlet /SendNotificaServlet e invia il body
		* Output: void
	*/
	public static void sendNotifica (JsonObject jsonInput) {
		//Preparo la chiamata alla servlet che gestisce l'invio
	 	//Recupero l'uri su cui fare la post
	 	String url = "/v1/in_SCAN_Solution_SendNotificaServlet";
	 	
	 	//recupero il client e la destinazione
		HttpClient httpClient = DestSingleton.getInstance().getHttpClient("destinazioneMotore");
		// HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor.getDestination("destinazioneCantieri"));
		
		//Converto il body nel formato corretto
		StringEntity requestBodyToString = null;
		try {
			requestBodyToString = new StringEntity(jsonInput.toString());
		} catch (UnsupportedEncodingException e1) {
			// TODO Auto-generated catch block
			e1.printStackTrace();
		}
		
		//preparo la request
		HttpPost postRequest = new HttpPost(url);
		postRequest.setEntity(requestBodyToString);
		postRequest.addHeader("content-type", "application/json");
		postRequest.addHeader("accept", "application/json");
		
		try {
			//Faccio partire la chiamata ed imposto la risposta
			HttpResponse postResponse = httpClient.execute(postRequest);
			//response.setStatus(postResponse.getStatusLine().getStatusCode(), postResponse.getStatusLine().getReasonPhrase());
			System.out.println("OK: " + postResponse);
		} catch (Exception e) {
		 	//response.setStatus(500, e.getMessage());
		 	System.out.println("ERRORE");
		}
	}
	
	
}