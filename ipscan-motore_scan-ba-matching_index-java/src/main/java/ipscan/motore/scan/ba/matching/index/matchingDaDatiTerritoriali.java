  /* - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - -

	A partire da AREA e ZONA in input il sistema restituisce per ogni cantiere
	in quella territorialità il miglior controllore in base al matching index.
	
	1 - recupero i dati territoriali in input
	
	2 - recupero tutti i cantieri senza controlli associati su quell'area ordinati per indice di rischio descrescente
		
	3 - recupero tutti i controllori disponibili
	
	4 - per ogni cantiere al punto 2 estraggo la tabella di matching index ordinata per matching index descrescente per il cantiere che serve
	
	5 - entro nella tabella al punto 4, la selezione produrrà N righe cantiere/controllore
	
	6 - per ogni riga al punto 5 verifico che 
		il controllore sia disponibile confrontandolo con la tabella al punto 3
		che non sia stato utilizzato nel processo verificando se è presente nella tabella al punto 8
		
	7 - al primo confronto al punto 6 con esito positivo salvo la coppia cantiere controllore nella tabella di out 
		(ho trovato un cantiere senza controlli e un controllore con matching index alto disponibile)
		
	8 - salvo il controllore in una tabella interna alla servlet contenente i controllori già usati
		(in modo da non assegnargli altri controlli su cantieri con IR più basso)
	
	9 - Se la servlet viene richiamata dal Job "CreaControlloDaMatchingIndex" vado a creare l'entità controllo
	
- - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - */

package ipscan.motore.scan.ba.matching.index;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.ServletException;
import javax.servlet.annotation.HttpConstraint;
import javax.servlet.annotation.ServletSecurity;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.google.gson.JsonParser;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import ipscan.motore.scan.ba.matching.index.connection.DestSingleton;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.ErpConfigContext;
import com.sap.cloud.sdk.s4hana.datamodel.odata.helper.Order;

import org.apache.http.entity.StringEntity;
import org.apache.http.client.methods.HttpPut;
import org.apache.http.util.EntityUtils;
import org.apache.http.client.HttpClient;
import org.apache.http.HttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.HttpEntity;

// MICROSERVIZIO CANTIERI
import vdm.namespaces.inscancantieri.Cantiere;
import vdm.namespaces.inscancantieri.Controllori;
import vdm.namespaces.inscancantieri.PeriodiIndisponibilita;
// MICROSERVIZIO CONTROLLI
import vdm.namespaces.inscancontrolli.Controllo;
import vdm.namespaces.inscansolutioncontrolli.ControlloDaPianificazione;
import vdm.namespaces.inscanmotorecalcolo.MatchingIndex;
import vdm.services.DefaultInSCANCantieriService;
import vdm.services.DefaultInSCANControlliService;
import vdm.services.DefaultInSCANSolutionControlliService;
// MICROSERVIZIO MOTORE
import vdm.services.DefaultInSCANMotoreCalcoloService; 

@WebServlet("/matchingDaDatiTerritoriali")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class matchingDaDatiTerritoriali extends HttpServlet {
	
	private static final long serialVersionUID = 1L;
	
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		
		JsonArray aMatchingOut	= new JsonArray();
		JsonObject oMatchingOut = new JsonObject();
		JsonObject oSpoolJob	= new JsonObject();
		
	// 1 -  Recupero i parametri di input e i parametri di lancio del JOB
	
		String sJobID			= this.getHeaderParam(request, "x-sap-job-id"); 
		String sJobScheduleID	= this.getHeaderParam(request, "x-sap-job-schedule-id");
		String sJobRunID		= this.getHeaderParam(request, "x-sap-job-run-id");
		
		String sArea = request.getParameter("area");
		String sZona = request.getParameter("zona");

		//Se lanciata da Job la servlet non ha Area e Zona
		if ( sArea == null ) { sArea = ""; };
		if ( sZona == null ) { sZona = ""; };
		
		// Se richiamata da programma la servlet non avrà il JobID
		if ( sJobID == null ) { sJobID = ""; };

		// Calcolo l'orario attuale
		String ore		= String.valueOf( LocalDateTime.now().getHour() ); 
		String minuti	= String.valueOf( LocalDateTime.now().getMinute() ); 
		String secondi	= String.valueOf( LocalDateTime.now().getSecond() ); 
		while(ore.length() < 2) ore = "0"+ ore;
		while(minuti.length() < 2) minuti = "0"+ minuti;
		while(secondi.length() < 2) secondi = "0"+ secondi;
        String sOrario 	= ore + minuti + secondi;
        
        //Funzione per recuperare Country e Language------
        HttpGet httpget = new HttpGet();                        
        HttpClient httpClient = DestSingleton.getInstance().getHttpClient("getCompanyLangu");
        HttpResponse httpresponse = httpClient.execute(httpget);
        HttpEntity entity = httpresponse.getEntity();
        String sStringaEntity = EntityUtils.toString(entity);
        JsonParser parser = new JsonParser();
        JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
        String country = oInfoResult.get("country").getAsString();
        //------------------------------------------------
		
		
	// 2 - Recupero i cantieri appartenenti a quella territorialità
	
		List<Cantiere> listaCantieri = this._estraiCantieri(sArea, sZona, country);
		
	// 3 - recupero tutti i controllori disponibili al momento
	
		List<Controllori> listaControlloriDisponibili = this._estraiControllori(country);
		
	/*// 4 - recupero la tabella matching index -> non più, non prendo tutti i matchingIndex, prendo solo quelli dei cantieri del giorno
	
		List<MatchingIndex> tabellaMatchingIndex = this._estraiMatchingIndex();
		
		Integer nMatch = tabellaMatchingIndex.size();
		oSpoolJob.addProperty(nMatch.toString(), "MatchEstratti"); */
		
		// Array contenente i controllori già utilizzati
		List<String> listaControlloriAssengati = new ArrayList<>();
		
		// 4 - per ogni cantiere al punto 2 estraggo la tabella di matching index ordinata per matching index descrescente per il cantiere che serve
              System.out.println("prima del listaCantieri ");
          ControlloDaPianificazione controlloSol = new ControlloDaPianificazione();
    controlloSol.setId_controllo("abcdefghilmno");
                       controlloSol.setCompanyCode(country);
                        controlloSol.setId_cantiere("2d32ac6b-faf4-45c4-91ed-27941bbc2026");
                       controlloSol.setStato_controllo("CP");
                       controlloSol.setSoggetto_controllo("01660280221");
                       controlloSol.setTipo("I");
                       controlloSol.setArea_operativa("D400");
                       controlloSol.setZona("44H");
                       controlloSol.setUnita_operativa("D41C00");
                       controlloSol.setIndirizzo("Viale Egeo 150");
                       controlloSol.setCft_ubicazioni("b");
                       controlloSol.setAssegnatario("af13537");
                       controlloSol.setData_esecuzione_controllo("20201111");
                       controlloSol.setOraCreazioneControllo("111111");
                       controlloSol.setControllore("ae71961");
                       controlloSol.setNome_controllore("michele");
                       controlloSol.setCognome_controllore("michele");
                       controlloSol.setPreposto("ae70213");
                       controlloSol.setNumero_operatori("1");
                       controlloSol.setTipoControllo("FL");
                       controlloSol.setContratto("8111135344");
                       controlloSol.setRagione_sociale("ARCIPELAGO SOC. CONSORTILE A R.L.");
                       controlloSol.setMailAssegnatario("andrea.p.sabeone@accenture.com");
                       controlloSol.setOrdineControllo(1000);
                       controlloSol.setTipoCreazione("04");
                       controlloSol.setProfilo("Capo Unità SIA");
                       controlloSol.setLcl("6301209367");
                       controlloSol.setCreatore("Auto");
                       
                       Controllo nuovoCont = new Controllo();    
                       nuovoCont.setId_controllo("abcdefghilmno");
                                          nuovoCont.setCompanyCode(country);
                    try{              
                        new DefaultInSCANSolutionControlliService().createControlloDaPianificazione(controlloSol).execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneMotore") );
                        System.out.println("dopo create solution ");
                        new DefaultInSCANControlliService().createControllo(nuovoCont).execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneControlli") );
System.out.println("dopo create dominio ");
        } catch (ODataException erroreCreazione){
            System.out.println("catch create solution ");
                        
                    }


		for (int i = 0; i < listaCantieri.size(); i++ ){
			
			List<MatchingIndex> tabellaMatchingIndex = this._estraiMatchingIndex(listaCantieri.get(i).getId_cantiere(), country);
		
			Integer nMatch = tabellaMatchingIndex.size();
			oSpoolJob.addProperty(i + ") " + nMatch.toString(), "MatchEstratti");
			
		// 5 - Recupero tutti i controllori associati al cantiere ordinati per matching index
		
			List<MatchingIndex> tabMatchingIndexCantiere = this._cercaControllori( listaCantieri.get(i), tabellaMatchingIndex, country );
			  System.out.println("prima del tabMatchingindexCantiere ");
			// Provo ad assegnare un controllore
			for ( int i2 = 0; i2 < tabMatchingIndexCantiere.size(); i2++ ) {
				
			// 6 - Controllo se il controllore è disponibile	
				  System.out.println("prima del checkdisponibile ");
				if ( this._checkDisponibile( tabMatchingIndexCantiere.get(i2).getIdControllore() , listaControlloriDisponibili ) ) {
				
				// 6 - Controllo se il controllore è già stato assegnato per cantieri con indice di rischio più alto
				System.out.println("prima del assegnazione ");
					if ( !this._checkAssegnazione( tabMatchingIndexCantiere.get(i2).getIdControllore(), listaControlloriAssengati ) ) {
						
						// Se il controllore è disponibile e non è stato usato per cantieri con IR più alto 
						
						// Recupero i dati del controllore che mi servono
						Map<String, String> oDatiControllore = this._recuperaDatiControllore(tabMatchingIndexCantiere.get(i2).getIdControllore(), listaControlloriDisponibili);
						
					// 7 - Lo salvo per il cantiere attuale
					
						JsonObject oSingoloMatching = new JsonObject();
						oSingoloMatching.addProperty("id_cantiere",					listaCantieri.get(i).getId_cantiere() );
						oSingoloMatching.addProperty("descrizione_cantiere",		listaCantieri.get(i).getDescrizione_cantiere() );
						oSingoloMatching.addProperty("soggetto_controllo",			listaCantieri.get(i).getImpresa_esecutrice_lavori() );
						oSingoloMatching.addProperty("ragione_sociale",				listaCantieri.get(i).getRagione_sociale() );
						oSingoloMatching.addProperty("area_operativa",				listaCantieri.get(i).getArea_operativa() );
						oSingoloMatching.addProperty("zona",						listaCantieri.get(i).getZona() );
						oSingoloMatching.addProperty("unita_operativa", 			listaCantieri.get(i).getUnita_operativa() );
						oSingoloMatching.addProperty("controllore", 				tabMatchingIndexCantiere.get(i2).getIdControllore() );
						oSingoloMatching.addProperty("nome_controllore",			oDatiControllore.get("NomeControllore") );
						oSingoloMatching.addProperty("cognome_controllore", 		oDatiControllore.get("CognomeControllore") );
						oSingoloMatching.addProperty("zona_controllore", 			oDatiControllore.get("ZonaControllore") );
						oSingoloMatching.addProperty("numero_operatori",			String.valueOf(listaCantieri.get(i).getNumero_operatori()) );
						oSingoloMatching.addProperty("indirizzo",					listaCantieri.get(i).getIndirizzo() );
						oSingoloMatching.addProperty("contratto",					listaCantieri.get(i).getContratto() );
						oSingoloMatching.addProperty("preposto",					listaCantieri.get(i).getMatricola_preposto() );
						oSingoloMatching.addProperty("data_esecuzione_controllo",	listaCantieri.get(i).getData_pianificata() );
						oSingoloMatching.addProperty("descrizione_area",			listaCantieri.get(i).getDescrizione_area() );
						oSingoloMatching.addProperty("descrizione_zona",			listaCantieri.get(i).getDescrizione_zona() );
						oSingoloMatching.addProperty("descrizione_unita_operativa", listaCantieri.get(i).getDescrizione_unita_operativa() );
						oSingoloMatching.addProperty("impresa_esecutrice_lavori",	listaCantieri.get(i).getImpresa_esecutrice_lavori() );
						oSingoloMatching.addProperty("tipo",						listaCantieri.get(i).getTipo() );
						oSingoloMatching.addProperty("indice_rischio",				listaCantieri.get(i).getIndice_rischio() );
						oSingoloMatching.addProperty("matchingIndex",				tabMatchingIndexCantiere.get(i2).getMatchingIndex() );
						aMatchingOut.add(oSingoloMatching);
						
					// 8 - Lo aggiungo alla lista dei controllori già usati
					
						listaControlloriAssengati.add(tabMatchingIndexCantiere.get(i2).getIdControllore());
						  System.out.println("prima del sJobID " + sJobID);
                          // Se viene chiamato dal job creo il controllo
                          if(!sJobID.equals("")){
                            System.out.println("dopo del sJobID " + sJobID);
							
							// Tipo Controllo
							String sTipoControllo = this._setTipoControllo(listaCantieri.get(i).getZona(),oDatiControllore.get("ZonaControllore"));

							// Genero Id controllo con il getTime della data odierna
							String sIDControllo = this._creaIdControllo(listaCantieri.get(i).getTipo(),sTipoControllo);
							
							//funzione che, dal controllore e dal tipoControllo, restituisce una Lista [matricolaAssegnatario, mailAssegnatario]
							List<String> datiAssegnatario = this._definisciAssegnatario(sTipoControllo, oDatiControllore);
							
							
							Controllo nuovoControllo = new Controllo();
						
							nuovoControllo.setId_controllo(sIDControllo);
							nuovoControllo.setId_cantiere(listaCantieri.get(i).getId_cantiere());
							nuovoControllo.setStato_controllo("CP");
							nuovoControllo.setSoggetto_controllo(listaCantieri.get(i).getImpresa_esecutrice_lavori());
							nuovoControllo.setTipo(listaCantieri.get(i).getTipo());
							nuovoControllo.setArea_operativa(listaCantieri.get(i).getArea_operativa());
							nuovoControllo.setZona(listaCantieri.get(i).getZona());
							nuovoControllo.setUnita_operativa(listaCantieri.get(i).getUnita_operativa());
							nuovoControllo.setIndirizzo(listaCantieri.get(i).getIndirizzo());
							nuovoControllo.setCft_ubicazioni("");
							nuovoControllo.setAssegnatario(datiAssegnatario.get(0));
							nuovoControllo.setData_esecuzione_controllo(listaCantieri.get(i).getData_pianificata());
							nuovoControllo.setOraCreazioneControllo(sOrario);
							nuovoControllo.setControllore(tabMatchingIndexCantiere.get(i2).getIdControllore());
							nuovoControllo.setNome_controllore(oDatiControllore.get("NomeControllore"));
							nuovoControllo.setCognome_controllore(oDatiControllore.get("CognomeControllore"));
							nuovoControllo.setPreposto(listaCantieri.get(i).getMatricola_preposto());
							nuovoControllo.setNumero_operatori(String.valueOf(listaCantieri.get(i).getNumero_operatori()));
							nuovoControllo.setTipoControllo(sTipoControllo);
							nuovoControllo.setContratto(listaCantieri.get(i).getContratto());
							//nuovoControllo.setDescrizione_area(listaCantieri.get(i).getDescrizione_area());
							//nuovoControllo.setDescrizione_zona(listaCantieri.get(i).getDescrizione_zona());
							//nuovoControllo.setDescrizione_unita_operativa(listaCantieri.get(i).getDescrizione_unita_operativa());
							nuovoControllo.setRagione_sociale(listaCantieri.get(i).getRagione_sociale());
							nuovoControllo.setMailAssegnatario(datiAssegnatario.get(1));
							nuovoControllo.setOrdineControllo(1000);
							nuovoControllo.setTipoCreazione("04");
							nuovoControllo.setProfilo(oDatiControllore.get("Profilo"));
							nuovoControllo.setLcl(listaCantieri.get(i).getLcl());
                            nuovoControllo.setCreatore("Auto");
                            nuovoControllo.setCompanyCode(country);					
                      
                       ControlloDaPianificazione controlloSolution = new ControlloDaPianificazione();
                            
                       controlloSolution.setId_controllo(sIDControllo);
                       controlloSolution.setId_cantiere(listaCantieri.get(i).getId_cantiere());
                       controlloSolution.setStato_controllo("CP");
                       controlloSolution.setSoggetto_controllo(listaCantieri.get(i).getImpresa_esecutrice_lavori());
                       controlloSolution.setTipo(listaCantieri.get(i).getTipo());
                       controlloSolution.setArea_operativa(listaCantieri.get(i).getArea_operativa());
                       controlloSolution.setZona(listaCantieri.get(i).getZona());
                       controlloSolution.setUnita_operativa(listaCantieri.get(i).getUnita_operativa());
                       controlloSolution.setIndirizzo(listaCantieri.get(i).getIndirizzo());
                       controlloSolution.setCft_ubicazioni("");
                       controlloSolution.setAssegnatario(datiAssegnatario.get(0));
                       controlloSolution.setData_esecuzione_controllo(listaCantieri.get(i).getData_pianificata());
                       controlloSolution.setOraCreazioneControllo(sOrario);
                       controlloSolution.setControllore(tabMatchingIndexCantiere.get(i2).getIdControllore());
                       controlloSolution.setNome_controllore(oDatiControllore.get("NomeControllore"));
                       controlloSolution.setCognome_controllore(oDatiControllore.get("CognomeControllore"));
                       controlloSolution.setPreposto(listaCantieri.get(i).getMatricola_preposto());
                       controlloSolution.setNumero_operatori(String.valueOf(listaCantieri.get(i).getNumero_operatori()));
                       controlloSolution.setTipoControllo(sTipoControllo);
                       controlloSolution.setContratto(listaCantieri.get(i).getContratto());
                       controlloSolution.setRagione_sociale(listaCantieri.get(i).getRagione_sociale());
                       controlloSolution.setMailAssegnatario(datiAssegnatario.get(1));
                       controlloSolution.setOrdineControllo(1000);
                       controlloSolution.setTipoCreazione("04");
                       controlloSolution.setProfilo(oDatiControllore.get("Profilo"));
                       controlloSolution.setLcl(listaCantieri.get(i).getLcl());
                       controlloSolution.setCreatore("Auto");
                       controlloSolution.setCompanyCode(country);

							try{
                         System.out.println("prima della create controllo");     
								oSpoolJob.addProperty("AVVIO SALVATAGGIO", "startSave");
								new DefaultInSCANControlliService().createControllo(nuovoControllo).execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneControlli") );
								new DefaultInSCANSolutionControlliService().createControlloDaPianificazione(controlloSolution).execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneMotore") );
								// new DefaultInSCANControlliService().createControlloDaPianificazione(nuovoControllo).execute( new ErpConfigContext("destinazioneControlli") );
                                System.out.println("dopo la create controllo");  
                                oSpoolJob.addProperty(sIDControllo, "Creazione OK");
								//oSpoolJob.addProperty(oDatiControllore.get("Profilo").toString(), "Profilo OK");
								//nuovo try-catch per invio notifica push --> scrivere altro .java che gestisce l'invio della notifica, cui passare solo l'oggetto da sparare a SendNotificaServlet
								//invoco funzione che costruisce l'oggetto Json per la request
								JsonObject oggettoPerNotifica = creaOggettoPerNotifica (nuovoControllo);
								CallSender.sendNotifica(oggettoPerNotifica);
							}
							catch(ODataException erroreCreazione){
								oSpoolJob.addProperty(sIDControllo, erroreCreazione.getMessage());
								erroreCreazione.printStackTrace();
							}
							
						}
						
						break;
						
					}
				
				}
				
			} // <--- break point
			
		}
		
// --- --- --- --- GESTIONE JOB ASINCRONO
		
		if(!sJobID.equals("")){
			// Creo la stringa di update
			String jobToUpdate = "/scheduler/jobs/" + sJobID + "/schedules/" + sJobScheduleID + "/runs/" + sJobRunID;
			
			// Preparo il body della chiamata di aggiornamento dello stato del JOB
			JsonObject requestBodyJSON = new JsonObject();
			requestBodyJSON.addProperty("success", true);
			requestBodyJSON.addProperty("message", oSpoolJob.toString() );
			StringEntity requestBodyToString = new StringEntity(requestBodyJSON.toString());
			
			// Preparo l'header della chimata di aggiornamento dello stato del JOB
			httpClient = DestSingleton.getInstance().getHttpClient("destinazioneJobAsync");
			// HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor.getDestination("destinazioneJobAsync"));
			HttpPut putRequest = new HttpPut(jobToUpdate);
			putRequest.addHeader("content-type", "application/json");
			putRequest.setEntity(requestBodyToString);
			
			response.setStatus(202);
			
			// Cambio lo stato della schedulazione al termine del JOB
			httpClient.execute(putRequest);
		}
		
// --- --- --- --- FINE GESTIONE JOB ASINCRONO
		
		oMatchingOut.add("MatchingIndexTab", aMatchingOut);
		response.getWriter().write( new Gson().toJson(oMatchingOut) );
		
	}

// --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- --- UTILITY

	private List<Cantiere> _estraiCantieri ( String sArea, String sZona, String country ) {
		
		// Calcolo la data odierna
		String anno		= String.valueOf( LocalDate.now().getYear() );
		String mese		= String.valueOf( String.format("%02d", LocalDate.now().getMonthValue()) );
		String giorno	= String.valueOf( String.format("%02d", LocalDate.now().getDayOfMonth()) );
		String sOggi 	= anno + mese + giorno;
		
		DefaultInSCANCantieriService servizioCantieri = new DefaultInSCANCantieriService();
		
		List<Cantiere> listaCantieriOut = new ArrayList<>();
		
		try {
		
			// AREA valorizzata e ZONA valorizzata
			if ( !sArea.equals("") && !sZona.equals("") ) {
				listaCantieriOut = servizioCantieri.getAllCantiere().select()
					.filter( Cantiere.STATO.ne("CH") )
					.filter( Cantiere.AREA_OPERATIVA.eq(sArea) )
					.filter( Cantiere.ZONA.eq(sZona) )
					.filter( Cantiere.NUM_CONTROLLI_PROPOSTI.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_ACCETTATI.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_IN_CORSO.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_CONCLUSI.eq(0) )
					.filter( Cantiere.ATTRIBUTO_CANTIERE.eq("00") )
                    .filter( Cantiere.DATA_PIANIFICATA.eq(sOggi) )
                    .filter( Cantiere.COMPANY_CODE.eq(country))
                    .orderBy(Cantiere.INDICE_RISCHIO, Order.DESC)
					.execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneCantieri"));
					// .execute( new ErpConfigContext("destinazioneCantieri") );
			}
			
			// AREA valorizzata e ZONA vuota
			else if ( !sArea.equals("") && sZona.equals("") ) {
				listaCantieriOut = servizioCantieri.getAllCantiere().select()
					.filter( Cantiere.STATO.ne("CH") )
					.filter( Cantiere.AREA_OPERATIVA.eq(sArea) )
					.filter( Cantiere.NUM_CONTROLLI_PROPOSTI.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_ACCETTATI.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_IN_CORSO.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_CONCLUSI.eq(0) )
					.filter( Cantiere.ATTRIBUTO_CANTIERE.eq("00") )
                    .filter( Cantiere.DATA_PIANIFICATA.eq(sOggi) )
                    .filter( Cantiere.COMPANY_CODE.eq(country))
					.orderBy(Cantiere.INDICE_RISCHIO, Order.DESC)
					.execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneCantieri"));
					// .execute( new ErpConfigContext("destinazioneCantieri") );
			}
			
			// AREA vuota e ZONA valorizzata
			else if ( sArea.equals("") && !sZona.equals("") ) {
				listaCantieriOut = servizioCantieri.getAllCantiere().select()
					.filter( Cantiere.STATO.ne("CH") )
					.filter( Cantiere.ZONA.eq(sZona) )
					.filter( Cantiere.NUM_CONTROLLI_PROPOSTI.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_ACCETTATI.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_IN_CORSO.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_CONCLUSI.eq(0) )
					.filter( Cantiere.ATTRIBUTO_CANTIERE.eq("00") )
                    .filter( Cantiere.DATA_PIANIFICATA.eq(sOggi) )
                    .filter( Cantiere.COMPANY_CODE.eq(country))
					.orderBy(Cantiere.INDICE_RISCHIO, Order.DESC)
					.execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneCantieri"));
					// .execute( new ErpConfigContext("destinazioneCantieri") );
			}
			
			// AREA vuota e ZONA vuota
			else if ( sArea.equals("") && sZona.equals("") ) {
				listaCantieriOut = servizioCantieri.getAllCantiere().select()
					.filter( Cantiere.STATO.ne("CH") )
					.filter( Cantiere.NUM_CONTROLLI_PROPOSTI.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_ACCETTATI.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_IN_CORSO.eq(0) )
					.filter( Cantiere.NUM_CONTROLLI_CONCLUSI.eq(0) )
					.filter( Cantiere.ATTRIBUTO_CANTIERE.eq("00") )
                    .filter( Cantiere.DATA_PIANIFICATA.eq(sOggi) )
                    .filter( Cantiere.COMPANY_CODE.eq(country))
					.orderBy(Cantiere.INDICE_RISCHIO, Order.DESC)
					.execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneCantieri"));
					// .execute( new ErpConfigContext("destinazioneCantieri") );
			}
			
		} catch ( ODataException e ) {
			e.printStackTrace();
		}
		
		return listaCantieriOut;
		
	}
	
	private List<Controllori> _estraiControllori (String country) {
		
		DefaultInSCANCantieriService servizioCantieri = new DefaultInSCANCantieriService();
		
		List<Controllori> listaControlloriOut = new ArrayList<>();
		List<PeriodiIndisponibilita> listaIndisponibilita = new ArrayList<>();
		List<PeriodiIndisponibilita> listaIndisponibilitaOggi = new ArrayList<>();
		
		// Calcolo la data odierna
		String anno		= String.valueOf( LocalDate.now().getYear() );
		String mese		= String.valueOf( String.format("%02d", LocalDate.now().getMonthValue()) );
		String giorno	= String.valueOf( String.format("%02d", LocalDate.now().getDayOfMonth()) );
		String sOggi 	= anno + mese + giorno;
		
		//Estraggo i controllori disponibili e assegnabili tramite dispatching automatico		
		try {            
			listaControlloriOut = servizioCantieri.getAllControllori().select()
				.filter( Controllori.STATO_CONTROLLORE.eq("DI") )
                .filter( Controllori.FLAG_DISPATCHING.eq("X") )
                .filter( Controllori.COMPANY_CODE.eq(country))
				.execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneCantieri"));
           
          
		} catch ( ODataException e ) {}

		//Estraggo tutti i periodi di indisponibilità
		try {
			listaIndisponibilita = servizioCantieri.getAllPeriodiIndisponibilita()
                .filter( PeriodiIndisponibilita.DELETED.ne("X") )
                .filter( PeriodiIndisponibilita.COMPANY_CODE.eq(country))
                .select()
				.execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneCantieri"));
				// .execute( new ErpConfigContext("destinazioneCantieri") );
		} catch ( ODataException e ) {
			e.printStackTrace();
		}

		//Estraggo solo i periodi di indisponibilità che contengono la data odierna
		for (int i=0; i<listaIndisponibilita.size(); i++){
			if (Integer.parseInt(listaIndisponibilita.get(i).getInizioValidita()) <= Integer.parseInt(sOggi)
			&& Integer.parseInt(listaIndisponibilita.get(i).getFineValidita()) >= Integer.parseInt(sOggi))
			listaIndisponibilitaOggi.add(listaIndisponibilita.get(i));
		}
		
		//Rimuovo dalla lista dei controllori, quelli che oggi sono indisponibili
		for (int i=0; i<listaIndisponibilitaOggi.size(); i++){
			for (int j=0; j<listaControlloriOut.size(); j++){
				if (listaIndisponibilitaOggi.get(i).getUser().equals(listaControlloriOut.get(j).getUser())) {
					listaControlloriOut.remove(j);
					j=j-1;
				}
					

			}
		}		
		return listaControlloriOut;
		
	}

	private List<MatchingIndex> _estraiMatchingIndex(String idCantiere, String country) {
		
		DefaultInSCANMotoreCalcoloService servizioMotore = new DefaultInSCANMotoreCalcoloService();
		
		List<MatchingIndex> tabellaMatchingIndexOut = new ArrayList<>();
		
		try {
			tabellaMatchingIndexOut = servizioMotore.getAllMatchingIndex().select()
            .filter(MatchingIndex.ID_CANTIERE.eq(idCantiere))
            .filter(MatchingIndex.COMPANY_CODE.eq(country))
			.orderBy(MatchingIndex.MATCHING_INDEX, Order.DESC)
			.execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneMotore"));
			// .execute( new ErpConfigContext("destinazioneMotore") );
		} catch ( ODataException e ) {
			e.printStackTrace();
		}
		
		return tabellaMatchingIndexOut;
		
	}
	
	private List<MatchingIndex> _cercaControllori(Cantiere oCantiere, List<MatchingIndex> tabellaMatchingIndex, String country) {
		
		List<MatchingIndex> listaOut = new ArrayList<>();
		
		for ( int i = 0; i < tabellaMatchingIndex.size(); i++ ) {
			if ( tabellaMatchingIndex.get(i).getIdCantiere().equals(oCantiere.getId_cantiere()) && tabellaMatchingIndex.get(i).getCompanyCode().equals(country) )  {
				listaOut.add(tabellaMatchingIndex.get(i));
			}
		}
		
		return listaOut;
		
	}
	
	private Boolean _checkDisponibile ( String idControllore, List<Controllori> controlloriDisponibili ) {
		
		Boolean bDisponibile = false;
		
		for ( int i = 0; i < controlloriDisponibili.size(); i++ ) {
			if ( controlloriDisponibili.get(i).getUser().equals(idControllore) ) {
				bDisponibile = true;
			}
		}
		
		return bDisponibile;
		
	}
	
	private Boolean _checkAssegnazione ( String idControllore, List<String> listaControlloriAssengati ) {
		
		Boolean bGiaAssegnato = false;
		
		for (int i = 0; i < listaControlloriAssengati.size(); i++ ) {
			if( listaControlloriAssengati.get(i).equals(idControllore)  ){
				bGiaAssegnato = true;
			}	
		}
		
		return bGiaAssegnato;
		
	}
	
	private Map<String, String> _recuperaDatiControllore ( String idControllore, List<Controllori> elencoControllori) {
		
		Map<String, String>	oMapOut = new HashMap<>();
		
		for (int i = 0; i < elencoControllori.size(); i++ ){
			if ( elencoControllori.get(i).getUser().equals(idControllore) ) {
				oMapOut.put( "NomeControllore", elencoControllori.get(i).getNome() );
				oMapOut.put( "CognomeControllore", elencoControllori.get(i).getCognome() );
				oMapOut.put( "ZonaControllore", elencoControllori.get(i).getZona() );
				oMapOut.put( "MatricolaResponsabile", elencoControllori.get(i).getMatricolaResponsabile());
				oMapOut.put( "EmailResponsabile", elencoControllori.get(i).getEmailResponsabile());
				oMapOut.put( "MatricolaRespHSE", elencoControllori.get(i).getMatricolaResponsabileHSE());
				oMapOut.put( "EmailRespHSE", elencoControllori.get(i).getEmailResponsabileHSE());
				oMapOut.put( "Profilo", elencoControllori.get(i).getProfilo());
			}
		}
		
		return oMapOut;
			
	}
	
    private String _creaIdControllo(String TipoCantiere,String TipoControllo){
        String sAnno	= String.valueOf( LocalDate.now().getYear() );
        Date date       = new Date();
        String time     = String.valueOf( date.getTime() / 1000);
        String ID_Controllo = TipoCantiere + sAnno + TipoControllo + time;
        
        return ID_Controllo;
	}
	
	private String _setTipoControllo(String zonaCantiere, String zonaControllore){
		String tipoControllo = "FL";
		if(zonaCantiere.equals(zonaControllore)){
			tipoControllo = "IL";
		}
		return tipoControllo;
		
	}
	
	private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }
    
    private JsonObject creaOggettoPerNotifica(Controllo nuovoControllo) {
    	JsonObject oggNotifica = new JsonObject();
    	//creo l'oggetto per la notifica
    	oggNotifica.addProperty("fonte", "assegnazioneControllo");
    	
    	JsonArray arrayPerBody = new JsonArray();
    	JsonObject oggPerBody = new JsonObject();
    	oggPerBody.addProperty("controllore", nuovoControllo.getControllore());
    	oggPerBody.addProperty("tipo", nuovoControllo.getTipo());
    	oggPerBody.addProperty("ragioneSociale", nuovoControllo.getRagione_sociale());
    	oggPerBody.addProperty("uoperDescr", nuovoControllo.getUnita_operativa());
    	oggPerBody.addProperty("indirizzo", nuovoControllo.getIndirizzo());
    	
    	arrayPerBody.add(oggPerBody);
    	
    	oggNotifica.add("oggettoPerNotifica", arrayPerBody);
    	
    	return oggNotifica;
    }
	
	
	//Funzione che definisce l'approvatore del controllo (sia IL che FL)
	//Prende in input il tipoControllo e l'oggetto Controllore e restituisce un array di String [matricolaAssegnatario mailAssegnatario]
	private List<String> _definisciAssegnatario(String tipoControllo, Map<String, String> datiControllore){
		
		List<String> datiAssegnatario = new ArrayList<>();
		
		if (tipoControllo.equals("IL")) {
			datiAssegnatario.add(datiControllore.get("MatricolaResponsabile"));
			datiAssegnatario.add(datiControllore.get("EmailResponsabile"));
		} else {
			datiAssegnatario.add(datiControllore.get("MatricolaRespHSE"));
			datiAssegnatario.add(datiControllore.get("EmailRespHSE"));
		}
		
		return datiAssegnatario;
	}
}