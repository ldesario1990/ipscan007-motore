package com.enel.ipscan;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import javax.servlet.ServletException;
import javax.servlet.annotation.HttpConstraint;
import javax.servlet.annotation.ServletSecurity;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPut;
import org.apache.http.entity.StringEntity;
import org.apache.http.util.EntityUtils;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

// MICROSERVIZIO CONTROLLI
import vdm.namespaces.inscancontrolli.ListaUnitaOperative;
import vdm.namespaces.inscanmotorecalcolo.NumeroOperativiUO;
// MICROSERVIZIO  MOTORE DI CALCOLO
import vdm.namespaces.inscanmotorecalcolo.SafetyIndexAnnuiUE;
import vdm.namespaces.inscanmotorecalcolo.SafetyIndexEnel;
import vdm.services.DefaultInSCANControlliService;
import vdm.services.DefaultInSCANMotoreCalcoloService;

@WebServlet("/calcoloSafetyAnnuiUE")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloSafetyAnnuiUE extends HttpServlet {

	 String unitaOperativa	= "";
	 int    numeroOperai    = 0;
	 float  safetyIndex     = 0f;
	 float  valore_VFEi     = 0f;
	 
     private String sJobOutput			= "";
     
     // ----- DICHIARAZIONE DESTINATION
        
        /*final HttpDestination companyLanguDestination = DestinationAccessor
                    .getDestination("getCompanyLangu")
                    .asHttp();*/

        /*final HttpDestination destinazioneControlli = DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/

        /*final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                    .getDestination("destinazioneMotoreDOM")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/
        
        /*final HttpDestination destinazioneJobAsync = DestinationAccessor
                    .getDestination("destinazioneJobAsync")
                    .asHttp();*/
        
        /*final HttpDestination destinazioneMotore = DestinationAccessor
                    .getDestination("destinazioneMotore")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/

	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		
		// Recupero i parametri di lancio del JOB
		String sJobID			= this.getHeaderParam(request, "x-sap-job-id");
		String sJobScheduleID	= this.getHeaderParam(request, "x-sap-job-schedule-id");
		String sJobRunID		= this.getHeaderParam(request, "x-sap-job-run-id");
		String sSchedulerHost	= this.getHeaderParam(request, "x-sap-scheduler-host");
		String sRunAt			= this.getHeaderParam(request, "x-sap-run-at");
		
		sJobOutput			=  "";
		
        DefaultInSCANControlliService        servizioControlli 			      = new DefaultInSCANControlliService();
		DefaultInSCANMotoreCalcoloService    servizioMotoreDiCalcolo 		  = new DefaultInSCANMotoreCalcoloService();
        
        // Calcolo la data odierna
		String anno		= String.valueOf( LocalDate.now().getYear() );
		String mese		= String.valueOf( String.format("%02d", LocalDate.now().getMonthValue()) );
		String giorno	= String.valueOf( String.format("%02d", LocalDate.now().getDayOfMonth()) );
		String data 	= anno + mese + giorno;
			          
		try {

                //Funzione per recuperare Country e Language------
                HttpGet httpget = new HttpGet();
                //HttpClient httpClient = DestSingleton.getInstance().getHttpClient("getCompanyLangu");
                //HttpClient httpClient = HttpClientAccessor.getHttpClient(companyLanguDestination);
                HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor
                    .getDestination("getCompanyLangu")
                    .asHttp());
                HttpResponse httpresponse = httpClient.execute(httpget);
                HttpEntity entity = httpresponse.getEntity();
                String sStringaEntity = EntityUtils.toString(entity);
                JsonParser parser = new JsonParser();
                JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
                String country = oInfoResult.get("country").getAsString();
                //------------------------------------------------

			  // Recupero tutte le unità operative che hanno controlli
              final List<ListaUnitaOperative> listaUnitaOperative = servizioControlli
                    .withServicePath("/mesafcontrolsV2")
                    .getAllListaUnitaOperative()
			        .select().execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
			        //.select().execute(destinazioneControlli);
			        // .select().execute(new ErpConfigContext("destinazioneControlli"));
			
			listaUnitaOperative.forEach( list -> {
			  	try {
			  		
				  	unitaOperativa = "";
					numeroOperai    = 0;
					safetyIndex     = 0f;
					valore_VFEi     = 0f;

					unitaOperativa = list.getUnita_operativa();
					
					// Recupero valore Safety Index Enel (ISI) di quella UO
					
					final List<SafetyIndexEnel> safetyIndexEnel = servizioMotoreDiCalcolo
                          .withServicePath("/mewskpiriskV2").getAllSafetyIndexEnel().select()
                          .filter(SafetyIndexEnel.UNITA_OPERATIVA.eq(unitaOperativa))
                          .filter(SafetyIndexEnel.COMPANY_CODE.eq(country))
						  .execute(DestinationAccessor
                    .getDestination("destinazioneMotoreDOM")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));
						  //.execute(destinazioneMotoreDOM);
						  //.execute(new ErpConfigContext("destinazioneMotore"));
					
					safetyIndexEnel.forEach( valore -> { safetyIndex  = Float.valueOf(valore.getSafetyIndex().toString());});
						  
					// Recupero valore Numero degli operativi della UO	
					
					final List<NumeroOperativiUO> listNumeroOperai = servizioMotoreDiCalcolo
                          .withServicePath("/mewskpiriskV2").getAllNumeroOperativiUO().select()
                          .filter(NumeroOperativiUO.UNITA_OPERATIVA.eq(unitaOperativa))
                          .filter(NumeroOperativiUO.COMPANY_CODE.eq(country))
						  .execute(DestinationAccessor
                    .getDestination("destinazioneMotoreDOM")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));
						  //.execute(destinazioneMotoreDOM);
						  //.execute(new ErpConfigContext("destinazioneMotore"));
					
					listNumeroOperai.forEach( numero -> { numeroOperai  = numero.getNumeroOperai();});
						  
					// Calcolo la metà del numero degli operativi
					 
					 float  fNm = (numeroOperai / (2 + 0f));
					 
					 // Calcolo il numero minimo di controlli Safety per UO
					 
					 valore_VFEi = fNm * ( 6 - ( 5 * safetyIndex / 100 ) );
					 
					 sJobOutput += "UO: " +  unitaOperativa + " - Target Safety: " + valore_VFEi + "\n";
					 
					//--------------------------------- SALVATAGGIO DB
					
					SafetyIndexAnnuiUE nuovoValoreVFEi = new SafetyIndexAnnuiUE();
					
					nuovoValoreVFEi.setUnitaOperativa(String.valueOf(unitaOperativa));				
					nuovoValoreVFEi.setDataEstrazionea(String.valueOf(data));		
                    nuovoValoreVFEi.setSafetyIndexUO(String.valueOf(valore_VFEi));
                    nuovoValoreVFEi.setCompanyCode(country);             
	
					try {
						//Nuovo inserimento
						sJobOutput += "Inizio inserimento \n";
                        new DefaultInSCANMotoreCalcoloService()
                        .withServicePath("/mewskpiriskV2")
                        .createSafetyIndexAnnuiUE(nuovoValoreVFEi)
                        .execute(DestinationAccessor
                    .getDestination("destinazioneMotoreDOM")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));	
                        //.execute(destinazioneMotoreDOM);	
						// new DefaultInSCANMotoreCalcoloService().createSafetyIndexAnnuiUE(nuovoValoreVFEi).execute(new ErpConfigContext("destinazioneMotore"));	
						sJobOutput += "Inserimento OK \n";
					}
					catch (Exception e) {
						try {
							sJobOutput += "Inizio modifica \n" ;
                            new DefaultInSCANMotoreCalcoloService()
                            .withServicePath("/mewskpiriskV2")
                            .updateSafetyIndexAnnuiUE(nuovoValoreVFEi)
							.modifyingEntity().execute(DestinationAccessor
                    .getDestination("destinazioneMotoreDOM")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));
							//.modifyingEntity().execute(destinazioneMotoreDOM);
							// .modifyingEntity().execute(new ErpConfigContext("destinazioneMotore"));
							sJobOutput += "Modifica OK \n";
						} catch (ODataException ODataException1)  {
							// --- 
						}
					}
					
			  	}
			  	catch (ODataException ODataException2)  {
					// --- 
				}
			});

// --- --- --- --- GESTIONE JOB ASINCRONO	

			// Creo la stringa di update
			String jobToUpdate = "/scheduler/jobs/" + sJobID + "/schedules/" + sJobScheduleID + "/runs/" + sJobRunID;
			
			// Preparo il body della chiamata di aggiornamento dello stato del JOB
			JsonObject requestBodyJSON = new JsonObject();
			requestBodyJSON.addProperty("success", true);
			requestBodyJSON.addProperty("message", sJobOutput );
			StringEntity requestBodyToString = new StringEntity(requestBodyJSON.toString());
			
			// Preparo l'header della chimata di aggiornamento dello stato del JOB
			//HttpClient httpClient = DestSingleton.getInstance().getHttpClient("destinazioneJobAsync");
		    //HttpClient httpClientJob = HttpClientAccessor.getHttpClient(destinazioneJobAsync);
		    HttpClient httpClientJob = HttpClientAccessor.getHttpClient(DestinationAccessor
                    .getDestination("destinazioneJobAsync")
                    .asHttp());
			// HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor.getDestination("destinazioneJobAsync"));
			HttpPut putRequest = new HttpPut(jobToUpdate);
			putRequest.addHeader("content-type", "application/json");
			putRequest.setEntity(requestBodyToString);
			
			response.setStatus(202);
			
			// Cambio lo stato della schedulazione al termine del JOB
			HttpResponse postResponse = httpClientJob.execute(putRequest);
			
// --- --- --- --- FINE GESTIONE JOB ASINCRONO	
		
			
		} catch (ODataException erroreCalcolo) {
		
		}
	}
	
// -------------------------------------------------------------------------------------

	private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }

}
