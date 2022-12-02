package com.enel.ipscan;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
import vdm.namespaces.inscancantieri.Controllori;
// MICROSERVIZIO CONTROLLI
import vdm.namespaces.inscancontrolli.Controllo;
import vdm.namespaces.inscancontrolli.StoricoStatiControllo;
import vdm.services.DefaultInSCANCantieriService;
import vdm.services.DefaultInSCANControlliService;

@WebServlet("/chiusuraControlli")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class chiusuraControlli extends HttpServlet {
	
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

        /*final HttpDestination destinazioneCantieri = DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/
	
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		String country = request.getParameter("company");

		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		
		// Recupero i parametri di lancio del JOB
		String sJobID			= this.getHeaderParam(request, "x-sap-job-id");
		String sJobScheduleID	= this.getHeaderParam(request, "x-sap-job-schedule-id");
		String sJobRunID		= this.getHeaderParam(request, "x-sap-job-run-id");
		// String sSchedulerHost	= this.getHeaderParam(request, "x-sap-scheduler-host");
		// String sRunAt			= this.getHeaderParam(request, "x-sap-run-at");
		
		sJobOutput = "";
		
		try {

            
			
			// GESTIONE DEI CONTROLLORI
			sJobOutput += "-- CONTROLLORI --\n";
			sJobOutput += this._resetStatoControllori(country);
			
			// GESTIONE DEI CONTROLLI
			sJobOutput += "-- CONTROLLI --\n";
			sJobOutput += this._gestisciControlli();
			
		}
		
		catch (Exception e) { 
			sJobOutput += "Errore chiusura controlli";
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
		httpClientJob.execute(putRequest);
			
// --- --- --- --- FINE GESTIONE JOB ASINCRONO	
		
	}
	
// -------------------------------------------------------------------------------------

	private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }
    
    // Porto lo stato di tutti i controllori che non hanno dichiarato indisponibilità in "DISPONIBILE"
    private String _resetStatoControllori(String country) {
    	
    	String sReturn = "";
		
		DefaultInSCANCantieriService servizioCantieri = new DefaultInSCANCantieriService();
		
		Boolean bAggiorna = false;
		
		String anno		= String.valueOf( LocalDate.now().getYear() );
		String mese		= String.valueOf( String.format("%02d", LocalDate.now().getMonthValue()) );
		String giorno	= String.valueOf( String.format("%02d", LocalDate.now().getDayOfMonth()) );
		String sOggi 	= anno + mese + giorno;
		    	
		try {

            /*Funzione per recuperare Country e Language------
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
            */
			
			// Estraggo tutti i controllori da rendere disponibili
            final List<Controllori> listaControllori = servizioCantieri
                .withServicePath("/meworksitesV2")
                .getAllControllori().select()
                .filter(Controllori.STATO_CONTROLLORE.ne("DI"))
                .filter(Controllori.COMPANY_CODE.eq(country))
				.execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
				
			for (int i = 0; i < listaControllori.size(); i++ ) {
				
				// Considero la data di indisponibilità
				String sDataIndisponibilita = listaControllori.get(i).getDataIndisponibilita();
				bAggiorna = false;
				
				// Se non si sono mai dichiarati indisponibili -> aggiorno
				if ( sDataIndisponibilita == null || sDataIndisponibilita.equals("") ) { 
					bAggiorna = true; 
				}
				else {
					
					// Se erano indisponibili nel passato -> aggiorno
					if ( Integer.parseInt(sDataIndisponibilita) < Integer.parseInt(sOggi) ) { 
						bAggiorna = true; 
					}
					// Se si sono dichiarati indisponibili per oggi -> non aggiorno
					else if ( Integer.parseInt(sDataIndisponibilita) >= Integer.parseInt(sOggi) ) { 
						sReturn += "Controllore " + listaControllori.get(i).getUser() + " indisponibile.\n";
					}

				}

				// Controllo se posso effettuare l'aggiornamento
				if (bAggiorna) {
					
					// Cambio lo stato del controllore
					listaControllori.get(i).setStato_controllore("DI");
					
					// Modifico lo stato a DB
					try {
                        new DefaultInSCANCantieriService()
                        .withServicePath("/meworksitesV2")
                        .updateControllori(listaControllori.get(i)).modifyingEntity()
                        .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                        //.execute(destinazioneCantieri);
						// new DefaultInSCANCantieriService().updateControllori(listaControllori.get(i)).modifyingEntity().execute(new ErpConfigContext("destinazioneCantieri"));
						sReturn += "Controllore " + listaControllori.get(i).getUser() + " ora disponibile. \n";
					}
					catch (ODataException erroreUpdate) {
						sReturn += "Errore durante la modifica dello stato del controllore " + listaControllori.get(i).getUser() + ".\n";
					}
				}
					
			};
    	}
    	catch ( ODataException e ){
    		// ---
    	}
    	
    	return sReturn;
    	
    }
    
    // Gestione dei controlli che non sono stati eseguiti 
    /*
    	1. Estraggo i controlli in stato pending ( proposti, accettati o in corso ) e modifico lo stato in Non eseguito 
    	2. Aggiungo la entry nello storico per tracciare la modifica
    	3. Allineao i contatori del cantiere per non far risultare la presenza di controlli pending
    */
    private String _gestisciControlli(){
    	
    	String sReturn = "";
    	
    	// Calcolo la data odierna
    	String anno		= String.valueOf( LocalDate.now().getYear() );
		String mese		= String.valueOf( String.format("%02d", LocalDate.now().getMonthValue()) );
		String giorno	= String.valueOf( String.format("%02d", LocalDate.now().getDayOfMonth()) );
		String sOggi 	= anno + mese + giorno;
		
		// Calcolo l'orario attuale
		String ore		= String.valueOf( LocalDateTime.now().getHour() ); 
		String minuti	= String.valueOf( LocalDateTime.now().getMinute() ); 
		String secondi	= String.valueOf( LocalDateTime.now().getSecond() ); 
		while(ore.length() < 2) ore = "0"+ ore;
		while(minuti.length() < 2) minuti = "0"+ minuti;
		while(secondi.length() < 2) secondi = "0"+ secondi;
		String sOrario 	= ore + minuti + secondi;
		
		DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();
		DefaultInSCANCantieriService servizioCantieri = new DefaultInSCANCantieriService();
		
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
			
			// Estraggo tutti i controlli nei seguenti stati:
			// CP -> proposti
			// AC -> accettati
            // IC -> in corso
            //QCAN NE X
			
            final List<Controllo> listaControlli = servizioControlli
                .withServicePath("/mesafcontrolsV2")
                .getAllControllo().select()
               // .filter(Controllo.STATO_CONTROLLO.eq("CP").or( Controllo.STATO_CONTROLLO.eq("AC") ).or( Controllo.STATO_CONTROLLO.eq("IC") )) //DEL. LPDS bugfix/INSSC006-12-inc000082258549-job-controlli-in-stato-non-effettuato
               .filter(Controllo.STATO_CONTROLLO.eq("CP"))//INS. LPDS bugfix/INSSC006-12-inc000082258549-job-controlli-in-stato-non-effettuato
                .filter(Controllo.COMPANY_CODE.eq(country))
                .filter(Controllo.QCAN.ne("X"))
				.execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
							
			// Cambio lo stato di tutti questi controlli rimasti pending in NE -> Non Effettuato
			
			for (int i = 0; i < listaControlli.size(); i++ ) {
				
				// Recupero lo stato del controllo per capire quale contatore del cantiere decrementare
				String sStatoControlloOriginale = listaControlli.get(i).getStato_controllo();

				// Cambio lo stato del controllo in "NON ESEGUIBILE"
				listaControlli.get(i).setStato_controllo("NE");
				
				try {
				
					// Modifico lo stato del controllo a DB	
					
                    new DefaultInSCANControlliService()
                    .withServicePath("/mesafcontrolsV2")
                    .updateControllo(listaControlli.get(i)).modifyingEntity()
                    .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                    //.execute(destinazioneControlli);
					// new DefaultInSCANControlliService().updateControllo(listaControlli.get(i)).modifyingEntity().execute(new ErpConfigContext("destinazioneControlli"));
					sReturn += "Stato del controllo " + listaControlli.get(i).getId_controllo() + " modificato in Non effettuato. \n";
					
					// Se sono riuscito a cambiare lo stato del controllo --> allineo lo storico
					
					try {
						
						StoricoStatiControllo nuovoStoricoControllo = new StoricoStatiControllo();
						nuovoStoricoControllo.setId_controllo(listaControlli.get(i).getId_controllo());
						nuovoStoricoControllo.setStato(listaControlli.get(i).getStato_controllo());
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
						sReturn += "Storico del controllo " + listaControlli.get(i).getId_controllo() + " modificato correttamente. \n";
						
					}
					catch (ODataException erroreUpdate) {
						sReturn += "Errore durante l'allineamento dello Storico del controllo " + listaControlli.get(i).getId_controllo() + ".\n";
					}

					// Se sono riuscito a cambiare lo stato del controllo allineo i contatori del cantiere di conseguenza
					
                    final List<Cantiere> listaCantieri = servizioCantieri
                        .withServicePath("/meworksitesV2")
                        .getAllCantiere().select()
                        .filter(Cantiere.ID_CANTIERE.eq( listaControlli.get(i).getId_cantiere() ))
                        .filter(Cantiere.COMPANY_CODE.eq(country))
						.execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
						//.execute(destinazioneCantieri);
						// .execute(new ErpConfigContext("destinazioneCantieri"));
						
					// Se ho estratto il cantiere corrispondente (al massimo 1 cantiere visto che ID è chiave, posizione 0)
					
					if ( listaCantieri.size() > 0 ) {
						
						// Cambio il valore dei contatori in base a quale era lo stato originale del controllo passato in non eseguibile
						
						// Sottraggo un controllo proposto
						if ( sStatoControlloOriginale.equals("CP") ) { listaCantieri.get(0).setNumControlliProposti( listaCantieri.get(0).getNumControlliProposti() - 1 ); }
						// Sottraggo un controllo accettato
					//	else if ( sStatoControlloOriginale.equals("AC") ) { listaCantieri.get(0).setNumControlliAccettati( listaCantieri.get(0).getNumControlliAccettati() - 1 ); }  //DEL. LPDS bugfix/INSSC006-12-inc000082258549-job-controlli-in-stato-non-effettuato
						// Sottraggo un controllo in corso
					//	else if ( sStatoControlloOriginale.equals("IC") ) { listaCantieri.get(0).setNumControlliInCorso( listaCantieri.get(0).getNumControlliInCorso() - 1 ); } //DEL. LPDS bugfix/INSSC006-12-inc000082258549-job-controlli-in-stato-non-effettuato
						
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
							sReturn += "Cantiere " + listaCantieri.get(0).getId_cantiere() + " allineato. \n";
						}
						catch (ODataException erroreUpdate) {
							sReturn += "Errore durante l'allineamento del cantiere " + listaCantieri.get(0).getId_cantiere() + ".\n";
						}
						
					}
					
				}
				catch (ODataException erroreUpdate) {
					sReturn += "Errore durante la modifica dello stato del controllo " + listaControlli.get(i).getId_controllo() + ".\n";
				}
				
			}
				
    	}
    	catch ( ODataException | IOException e ){ }
    	
    	return sReturn;
    	
    }

}
