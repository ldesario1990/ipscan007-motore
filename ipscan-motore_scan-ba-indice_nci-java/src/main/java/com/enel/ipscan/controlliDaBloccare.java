package com.enel.ipscan;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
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

// MICROSERVIZIO CANTIERI
import vdm.namespaces.inscancantieri.Cantiere;
import vdm.namespaces.inscancontrolli.Controllo;
import vdm.namespaces.inscancontrolli.StoricoStatiControllo;
// MICROSERVIZIO CONTROLLI
import vdm.namespaces.inscancontrolli.UltimoStatoControllo;
// MICROSERVIZIO COEFFICIENTI CORRETTIVI
import vdm.namespaces.inscanindicerischio.Coefficienti;
import vdm.services.DefaultInSCANCantieriService;
import vdm.services.DefaultInSCANControlliService;
import vdm.services.DefaultInSCANIndiceRischioService;

@WebServlet("/controlliDaBloccare")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class controlliDaBloccare extends HttpServlet {
	
	private static final long serialVersionUID	= 1L;
    private String sJobOutput					= "";
    
    // ----- DICHIARAZIONE DESTINATION
        /*final HttpDestination companyLanguDestination = DestinationAccessor
                    .getDestination("getCompanyLangu")
                    .asHttp();*/

        /*final HttpDestination destinazioneControlli = DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/
        
        /*final HttpDestination destinazioneJobAsync = DestinationAccessor
                    .getDestination("destinazioneJobAsync")
                    .asHttp();*/
        
        /*final HttpDestination destinazioneCoefficienti = DestinationAccessor
                    .getDestination("destinazioneCoefficienti")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/
        
        /*final HttpDestination destinazioneCantieri = DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/
	
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		
		// Recupero i parametri di lancio del JOB
		String sJobID			= this.getHeaderParam(request, "x-sap-job-id");
		String sJobScheduleID	= this.getHeaderParam(request, "x-sap-job-schedule-id");
		String sJobRunID		= this.getHeaderParam(request, "x-sap-job-run-id");
		String sSchedulerHost	= this.getHeaderParam(request, "x-sap-scheduler-host");
		String sRunAt			= this.getHeaderParam(request, "x-sap-run-at");
		
		// Calcolo la data odierna
		String sAnno	= String.valueOf( LocalDate.now().getYear() );
		String mese		= String.valueOf( String.format("%02d", LocalDate.now().getMonthValue()) );
		String giorno	= String.valueOf( String.format("%02d", LocalDate.now().getDayOfMonth()) );
		String sOggi 	= sAnno + mese + giorno;
		
		// Calcolo l'orario attuale
		String ore		= String.valueOf( LocalDateTime.now().getHour() ); 
		String minuti	= String.valueOf( LocalDateTime.now().getMinute() ); 
		String secondi	= String.valueOf( LocalDateTime.now().getSecond() ); 
		while(ore.length() < 2) ore = "0"+ ore;
		while(minuti.length() < 2) minuti = "0"+ minuti;
		while(secondi.length() < 2) secondi = "0"+ secondi;
		String sOrario 	= ore + minuti + secondi;
		
		sJobOutput = "";
		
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
			
			DefaultInSCANIndiceRischioService	servizioCoefficientiCorrettivi	= new DefaultInSCANIndiceRischioService();
		    DefaultInSCANCantieriService        servizioCantieri                = new DefaultInSCANCantieriService();

            
            //1 - Recupero i coefficienti parametrici per Controlli da Apporvare o da Validare
			List<Coefficienti> listaCoefficienti  = this._leggiTabellaCoefficientiDB(country);
			float iControlloDaValidare            = this._leggiCoefficiente(listaCoefficienti, "timerContVal", country);
			float iControlloDaApprovare	          = this._leggiCoefficiente(listaCoefficienti, "timerContApp", country);
 
           
            //2 - Recupera tutti i controlli che si trovano in Stato (IC-RI) e (IA) 
		    List<UltimoStatoControllo> listaControlli = this.leggiControlli();
		    sJobOutput += String.valueOf(listaControlli.size());
		    
		    //3- Loop su tutti i controlli 
			for (int i = 0; i < listaControlli.size(); i++ ) {
				
				float iMaxGiorni = 0.0f ; 
				String  sDataControllo = "";
				
				// Recupero lo stato del controllo 
				String sStatoControllo = listaControlli.get(i).getStato_controllo();
				
				// Verifico quale coefficiente considerare in base allo stato del Controllo
				if(sStatoControllo.equals("IA")){
					iMaxGiorni = iControlloDaApprovare;
				}else{
					iMaxGiorni = iControlloDaValidare;
				}
				
				// Recupero data da confrontare in base allo stato del Controllo
				if(sStatoControllo.equals("CO")){
					 sDataControllo = listaControlli.get(i).getData_esecuzione_controllo();
				}else{
					 sDataControllo = listaControlli.get(i).getData();
				}
				
				// Calcolo differenza tra data del controllo e data odierna 
				Integer iDiffGiorni = this._calcoloDifferenzaGiorni(sDataControllo);

                sJobOutput += String.valueOf(listaControlli.get(i).getId_controllo());
                sJobOutput += String.valueOf(iMaxGiorni);
                
				if(iDiffGiorni > iMaxGiorni){
					// Cambio lo stato del controllo in "BO"
					String sIdControllo = listaControlli.get(i).getId_controllo();
	                Controllo oControllo = new Controllo ();
		            oControllo.setId_controllo(sIdControllo);
		            // oControllo.setData_esecuzione_controllo(sOggi);
                    oControllo.setStato_controllo("BO");
                    oControllo.setCompanyCode(country);
		            
		            try{
		            	// Modifico lo stato del controllo a DB	
                        new DefaultInSCANControlliService()
                        .withServicePath("/mesafcontrolsV2")
                        .updateControllo(oControllo).modifyingEntity()
                        .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                        //.execute(destinazioneControlli);
						// new DefaultInSCANControlliService().updateControllo(oControllo).modifyingEntity().execute(new ErpConfigContext("destinazioneControlli"));
					    sJobOutput += "Stato del controllo " + listaControlli.get(i).getId_controllo() + " modificato in BO. \n";
							
					    // Se sono riuscito a modificare lo stato del controllo allora faccio insert in storico
					    try{
					    	StoricoStatiControllo nuovoStoricoControllo = new StoricoStatiControllo();
						    nuovoStoricoControllo.setId_controllo(listaControlli.get(i).getId_controllo());
						    nuovoStoricoControllo.setStato("BO");
						    nuovoStoricoControllo.setData(sOggi);
						    nuovoStoricoControllo.setOra(sOrario);
						    nuovoStoricoControllo.setAssegnatario(listaControlli.get(i).getAssegnatario());
						    nuovoStoricoControllo.setControllore(listaControlli.get(i).getControllore());
                            nuovoStoricoControllo.setTipoControllo(listaControlli.get(i).getTipo());
                            nuovoStoricoControllo.setCompanyCode(country);
						
                            new DefaultInSCANControlliService()
                            .withServicePath("/mesafcontrolsV2")
                            .createStoricoStatiControllo(nuovoStoricoControllo)
                            .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                            //.execute(destinazioneControlli);
						    // new DefaultInSCANControlliService().createStoricoStatiControllo(nuovoStoricoControllo).execute(new ErpConfigContext("destinazioneControlli"));
						    sJobOutput += "Storico del controllo " + listaControlli.get(i).getId_controllo() + "inert correttaemnte. \n";
					    }
					    catch(ODataException erroreUpdate){
					    	sJobOutput += "Errore durante l'allineamento dello Storico del controllo " + listaControlli.get(i).getId_controllo() + ".\n";
					    }
					    
					    // Se sono riuscito a cambiare lo stato del controllo allineo i contatori del cantiere di conseguenza
          
                        final List<Cantiere> listaCantieri = servizioCantieri
                            .withServicePath("/meworksitesV2")
                            .getAllCantiere().select()
					         .filter(Cantiere.ID_CANTIERE.eq( listaControlli.get(i).getId_cantiere() ))
						     .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
						     //.execute(destinazioneCantieri);
						     //.execute(new ErpConfigContext("destinazioneCantieri"));
						
					   // Se ho estratto il cantiere corrispondente (al massimo 1 cantiere visto che ID è chiave, posizione 0)
					   
					   if ( listaCantieri.size() > 0 ) {
					   	
					   	   // Cambio il valore dei contatori in base a quale era lo stato originale del controllo passato in non eseguibile
   
						   // Sottraggo un controllo in corso
						    if ( sStatoControllo.equals("CO") ) 
						    { listaCantieri.get(0).setNumControlliConclusi( listaCantieri.get(0).getNumControlliConclusi() - 1 ); }
						   
						   // Modifico il cantiere a DB
						   try {
                               new DefaultInSCANCantieriService()
                               .withServicePath("/meworksitesV2")
                               .updateCantiere(listaCantieri.get(0)).modifyingEntity()
                               .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                               //.execute(destinazioneCantieri);
						   	// new DefaultInSCANCantieriService().updateCantiere(listaCantieri.get(0)).modifyingEntity().execute(new ErpConfigContext("destinazioneCantieri"));
						   	sJobOutput += "Cantiere " + listaCantieri.get(0).getId_cantiere() + " allineato. \n";
						   }
						   catch (ODataException erroreUpdate) {
						   	sJobOutput += "Errore durante l'allineamento del cantiere " + listaCantieri.get(0).getId_cantiere() + ".\n";
						   }
						
				    	}
   
		           }catch(ODataException erroreUpdate){
		            	sJobOutput += "Errore";
		            }

				}
			}
			
		}
		
		catch (Exception e) { 
			sJobOutput += "Errore lettura coefficienti";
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
		//HttpClient httpClient = DestSingleton.getInstance().getHttpClient("destinazioneJobAsync");
		HttpClient httpClientJob = HttpClientAccessor.getHttpClient(DestinationAccessor
                    .getDestination("destinazioneJobAsync")
                    .asHttp());
		//HttpClient httpClientJob = HttpClientAccessor.getHttpClient(destinazioneJobAsync);
		// HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor.getDestination("destinazioneJobAsync"));
		HttpPut putRequest = new HttpPut(jobToUpdate);
		putRequest.addHeader("content-type", "application/json");
		putRequest.setEntity(requestBodyToString);
		
		response.setStatus(202);
		
		// Cambio lo stato della schedulazione al termine del JOB
		httpClientJob.execute(putRequest);
			
// --- --- --- --- FINE GESTIONE JOB ASINCRONO	
		
	}
	
// -------------------------------------------------------------------------------------

	private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }
    
    private List<Coefficienti> _leggiTabellaCoefficientiDB (String country) {
		
		// Dichiarazione dei servizi
		DefaultInSCANIndiceRischioService	servizioCoefficientiCorrettivi	= new DefaultInSCANIndiceRischioService();
		
		List<Coefficienti> listaCoefficienti = new ArrayList<>();
		
		try {
		
            listaCoefficienti = servizioCoefficientiCorrettivi
            .withServicePath("/mesafwsfactorsV2")
            .getAllCoefficienti()
			.filter(
						Coefficienti.ID_COEFF.eq("timerContApp")
				.or(	Coefficienti.ID_COEFF.eq("timerContVal")	)
            )
            .filter(Coefficienti.COMPANY_CODE.eq(country))
			.select().execute(DestinationAccessor
                    .getDestination("destinazioneCoefficienti")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));
			//.select().execute(destinazioneCoefficienti);
			// .select().execute(new ErpConfigContext("destinazioneCoefficienti"));

		}	
		catch (ODataException erroreLetturaServizio) {
			// --- 
		} 
		
		return listaCoefficienti;
	}
	
	private float _leggiCoefficiente (List<Coefficienti> tabellaCoefficienti, String chiaveRicerca, String country ) {
		
		float fValoreCoefficiente	= 0.00f;

		// Loop sulle righe lette da DB
		for (int i = 0; i < tabellaCoefficienti.size(); i++ ) {
			// Se trovo la chiave desiderata
			if ( tabellaCoefficienti.get(i).getId_Coeff().equals(chiaveRicerca) && tabellaCoefficienti.get(i).getCompanyCode().equals(country)) {
				// Restituisco il valore del campo
				fValoreCoefficiente = Float.valueOf(tabellaCoefficienti.get(i).getValore().toString());
			}
		}
		
		return fValoreCoefficiente;
	}
	
	private List<UltimoStatoControllo> leggiControlli () {
		
		// Dichiarazione dei servizi
		DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();
		
		List<UltimoStatoControllo> listaControlli = new ArrayList<>();
		
		try {
            listaControlli = servizioControlli
            .withServicePath("/mesafcontrolsV2")
            .getAllUltimoStatoControllo().select()
			.filter(UltimoStatoControllo.STATO_CONTROLLO.eq("RI").or(UltimoStatoControllo.STATO_CONTROLLO.eq("CO"))
			.or(UltimoStatoControllo.STATO_CONTROLLO.eq("IA")))
			.execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
			//.execute(destinazioneControlli);
			// .execute(new ErpConfigContext("destinazioneControlli"));
		}	
		catch (ODataException erroreLetturaServizio) {
			// --- 
		} 
		
		return listaControlli;
	}
	
	private Integer _calcoloDifferenzaGiorni (String sDataControllo){
					
    	// Calcolo la data odierna
    	LocalDate dOggi	= LocalDate.now();
    	
    	//Recupero la data del controllo
    	Integer Anno = Integer.parseInt(sDataControllo.substring(0,4));
        Integer Mese = Integer.parseInt(sDataControllo.substring(4,6));
        Integer Giorno = Integer.parseInt(sDataControllo.substring(6,8));
        LocalDate dControllo = LocalDate.of(Anno, Mese, Giorno);
        
        // Differenza tra le due date espressa in giorni
        Integer iDiffGiorni =  (int) ChronoUnit.DAYS.between(dControllo, dOggi);
		
		return iDiffGiorni;
		
	}


}
