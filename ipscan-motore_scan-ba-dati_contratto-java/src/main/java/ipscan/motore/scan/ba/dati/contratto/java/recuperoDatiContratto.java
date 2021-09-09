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

// MICROSERVIZIO DEI CONTRATTI
import vdm.namespaces.inscancontratti.DatiCalcControlli; 
import vdm.services.DefaultInSCANContrattiService;

// ODATA ECC
import vdm.namespaces.zscanpunticonsuntivatisrv.PuntiConsuntivatiPreventivati; 
import vdm.services.DefaultZSCANPUNTICONSUNTIVATISRVService;

@WebServlet("/datiContratto")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class recuperoDatiContratto extends HttpServlet {
	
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
			
			sJobOutput = "";
		
			final List<PuntiConsuntivatiPreventivati> contrattiECC = 
				ODataQueryBuilder.withEntity("/sap/opu/odata/sap/ZSCAN_PUNTI_CONSUNTIVATI_SRV", "puntiConsuntivatiPreventivatiSet")
				.build().execute(DestSingleton.getInstance().getErpHttpDestination("IPSCAN_HTTP_sap_contabile_ita_SCM")).asList(PuntiConsuntivatiPreventivati.class);
				// execute(new ErpConfigContext("IPSCAN_HTTP_sap_contabile_ita_SCM")).asList(PuntiConsuntivatiPreventivati.class);
			
			// final List<PuntiConsuntivatiPreventivati> contrattiECC = new DefaultZSCANPUNTICONSUNTIVATISRVService()
			// 	.getAllDatiCalcControlli().select()
			// 	.execute(new ErpConfigContext("IPSCAN_HTTP_sap_contabile_ita"));
				
			sJobOutput = "Contratti attivit estratti: " + String.valueOf( contrattiECC.size() ) + "\n";
		
			// Per ogni contratto letto da ECC creo una entry nel DB Hana		
			contrattiECC.forEach( contrattoECC -> {
				
				DatiCalcControlli contrattoDaInserire = new DatiCalcControlli(); 
				
				contrattoDaInserire.setMese(contrattoECC.getMese());
				contrattoDaInserire.setAnno(contrattoECC.getAnno());
				contrattoDaInserire.setContratto(contrattoECC.getContratto());
				contrattoDaInserire.setLcl(contrattoECC.getLcl());
				contrattoDaInserire.setPrestazione(contrattoECC.getSrvpos());
				contrattoDaInserire.setImpresa_esecutrice_lavori(contrattoECC.getImpEsec());
				contrattoDaInserire.setGruppo_acquisti(contrattoECC.getGAcq());
				contrattoDaInserire.setArea(contrattoECC.getArea());
				contrattoDaInserire.setZona(contrattoECC.getZona());
				contrattoDaInserire.setUnitaOperativa(contrattoECC.getUnoper());
				contrattoDaInserire.setGruppoMerci(contrattoECC.getGMerci());
				contrattoDaInserire.setPuntiPreventivati(contrattoECC.getPPrev().doubleValue());
				contrattoDaInserire.setPuntiConsuntivati(contrattoECC.getPCons().doubleValue());
				contrattoDaInserire.setValoreConsuntivati(contrattoECC.getVCons().doubleValue());
				
				// Provo l'inserimento, in caso di errore faccio update del record
				try {
					new DefaultInSCANContrattiService().createDatiCalcControlli(contrattoDaInserire).execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneContrattiSol"));
					// new DefaultInSCANContrattiService().createDatiCalcControlli(contrattoDaInserire).execute(new ErpConfigContext("destinazioneContratti"));
					sJobOutput += "Contratto " + contrattoECC.getContratto() + "inserito correttamente \n";
				} 
				catch (ODataException erroreCreazione) {
					try {
						new DefaultInSCANContrattiService().updateDatiCalcControlli(contrattoDaInserire).modifyingEntity().execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneContrattiSol"));
						// new DefaultInSCANContrattiService().updateDatiCalcControlli(contrattoDaInserire).modifyingEntity().execute(new ErpConfigContext("destinazioneContratti"));
						sJobOutput += "Contratto " + contrattoECC.getContratto() + "modificato correttamente \n";
					}
					catch (ODataException erroreUpdate) {
						sJobOutput += "Errore creazione/modifica \n";
					}
				}
				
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