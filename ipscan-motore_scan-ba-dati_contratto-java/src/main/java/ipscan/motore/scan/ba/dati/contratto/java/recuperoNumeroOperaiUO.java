package ipscan.motore.scan.ba.dati.contratto.java;

import com.google.gson.Gson;
import java.util.List;
import java.io.IOException;

import javax.servlet.annotation.WebServlet;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.ServletException;
import javax.servlet.annotation.HttpConstraint;
import javax.servlet.annotation.ServletSecurity;

import org.apache.http.util.EntityUtils;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.HttpEntity;
import org.apache.http.client.HttpClient;
import org.apache.http.HttpResponse;
import org.apache.http.entity.StringEntity;
import org.apache.http.client.methods.HttpPut;

import ipscan.motore.scan.ba.dati.contratto.java.connection.DestSingleton;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.ErpConfigContext; 
import com.sap.cloud.sdk.odatav2.connectivity.ODataQueryBuilder;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

// MICROSERVIZIO  MOTORE DI CALCOLO 
import vdm.namespaces.inscanmotorecalcolo.NumeroOperativiUO;
import vdm.services.DefaultInSCANMotoreCalcoloService;

// ODATA ECC
import vdm.namespaces.zscasmartcontrolsrv.NumeroOperai; 
import vdm.services.ZSCASMARTCONTROLSRVService;

@WebServlet("/recuperoNumeroOperaiUO")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class recuperoNumeroOperaiUO extends HttpServlet {
	
	private static final long serialVersionUID = 1L;
	private String sJobOutput = "";
	
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		
		// Recupero i parametri di lancio del JOB
		String sJobID			= this.getHeaderParam(request, "x-sap-job-id");
		String sJobScheduleID	= this.getHeaderParam(request, "x-sap-job-schedule-id");
		String sJobRunID		= this.getHeaderParam(request, "x-sap-job-run-id");
		String sSchedulerHost	= this.getHeaderParam(request, "x-sap-scheduler-host");
		String sRunAt			= this.getHeaderParam(request, "x-sap-run-at");
		
		sJobOutput = "";
		
		// LEGGO I DATI DA SAP
		 
		try {
			
			final List<NumeroOperai> UnitaOperativa = 
				ODataQueryBuilder.withEntity("/sap/opu/odata/sap/ZSCA_SMARTCONTROL_SRV", "numeroOperaiSet")
				.build().execute(DestSingleton.getInstance().getErpHttpDestination("IPSCAN_HTTP_sap_contabile_ita_SCM")).asList(NumeroOperai.class);
				// .build().execute(new ErpConfigContext("IPSCAN_HTTP_sap_contabile_ita_SCM")).asList(NumeroOperai.class);

			sJobOutput += "Record estratti: " + String.valueOf( UnitaOperativa.size() ) + "\n";
		
			// Per ogni contratto letto da ECC creo una entry nel DB Hana		
			UnitaOperativa.forEach( listUO -> {
				
				NumeroOperativiUO numeroOperatiDaInserire = new NumeroOperativiUO(); 
                
                try {
                HttpGet httpget = new HttpGet();
                HttpClient httpClient = DestSingleton.getInstance().getHttpClient("getCompanyLangu");
                HttpResponse httpresponse = httpClient.execute(httpget);
                HttpEntity entity = httpresponse.getEntity();

                String sStringaEntity = EntityUtils.toString(entity);
                // Converto in un JSON
                JsonParser parser = new JsonParser();
                JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
                String country = oInfoResult.get("country").getAsString();
                

                numeroOperatiDaInserire.setCompanyCode(country);
				numeroOperatiDaInserire.setUnitaOperativa(listUO.getZzclav());
				numeroOperatiDaInserire.setNumeroOperai(listUO.getCountOperai());

				
				// Provo l'inserimento, in caso di errore faccio update del record
				try {
					new DefaultInSCANMotoreCalcoloService().createNumeroOperativiUO(numeroOperatiDaInserire).execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneMotoreDOM"));
					// new DefaultInSCANMotoreCalcoloService().createNumeroOperativiUO(numeroOperatiDaInserire).execute(new ErpConfigContext("destinazioneMotore"));
					sJobOutput += "UO " + listUO.getZzclav() + "inserita correttamente \n";
				} 
				catch (ODataException erroreCreazione) {
					try {
						new DefaultInSCANMotoreCalcoloService().updateNumeroOperativiUO(numeroOperatiDaInserire).modifyingEntity().execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneMotoreDOM"));
						// new DefaultInSCANMotoreCalcoloService().updateNumeroOperativiUO(numeroOperatiDaInserire).modifyingEntity().execute(new ErpConfigContext("destinazioneMotore"));
						sJobOutput += "UO " + listUO.getZzclav() + "modificata correttamente \n";
					}
					catch (ODataException erroreUpdate) {
						sJobOutput += "Errore creazione modifica";
					}
                }
                
                }

                catch (IOException e) {}
				
			});
			
		}
		catch(ODataException erroreLetturaSAP) {
			sJobOutput += erroreLetturaSAP.getMessage() + "\n";
		}
		
// --- --- --- --- GESTIONE JOB ASINCRONO	

		// Creo la stringa di update
		String jobToUpdate = "/scheduler/jobs/" + sJobID + "/schedules/" + sJobScheduleID + "/runs/" + sJobRunID;
		
		// Preparo il body della chiamata di aggiornamento dello stato del JOB
		JsonObject requestBodyJSON = new JsonObject();
		requestBodyJSON.addProperty("success", true);
		requestBodyJSON.addProperty("message", sJobOutput );
		StringEntity requestBodyToString = new StringEntity(requestBodyJSON.toString());
		
		// Preparo l'header della chimata di aggiornamento dello stato del JOB
		HttpClient httpClient = DestSingleton.getInstance().getHttpClient("destinazioneJobAsync");
		// HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor.getDestination("destinazioneJobAsync"));
		HttpPut putRequest = new HttpPut(jobToUpdate);
		putRequest.addHeader("content-type", "application/json");
		putRequest.setEntity(requestBodyToString);
		
		response.setStatus(202);
		
		// Cambio lo stato della schedulazione al termine del JOB
		HttpResponse postResponse = httpClient.execute(putRequest);
			
// --- --- --- --- FINE GESTIONE JOB ASINCRONO	
		
		
	}
	
// -------------------------------------------------------------------------------------

	private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }

}