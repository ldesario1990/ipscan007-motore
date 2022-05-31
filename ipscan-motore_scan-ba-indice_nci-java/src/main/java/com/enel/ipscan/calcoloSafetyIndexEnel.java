package com.enel.ipscan;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpDestination;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

// MICROSERVIZIO DI AIDA
import vdm.namespaces.inipdaidaaccidents.HS_ACCIDENT;
// MICROSERVIZIO CONTROLLI
// import vdm.namespaces.inscancontrolli.ListaUnitaOperative;
// MICROSERVIZIO COEFFICIENTI CORRETTIVI
import vdm.namespaces.inscanindicerischio.Coefficienti;
import vdm.namespaces.inscanindicerischio.FrequenzaCalcoloCSI;
import vdm.namespaces.inscanmessage.UO_SCP;
import vdm.namespaces.inscanmotorecalcolo.NonConformitaUnitaOperativa;
// MICROSERVIZIO MOTORE DI CALCOLO
import vdm.namespaces.inscanmotorecalcolo.SafetyIndexEnel;
import vdm.services.DefaultInIPDAIDAAccidentsService;
import vdm.services.DefaultInSCANControlliService;
import vdm.services.DefaultInSCANIndiceRischioService;
import vdm.services.DefaultInSCANInfortuniService;
import vdm.services.DefaultInSCANMessageService;
import vdm.services.DefaultInSCANMotoreCalcoloService;

@WebServlet("/calcoloSafetyIndexEnel")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloSafetyIndexEnel extends HttpServlet {

    private final Logger log = LoggerFactory.getLogger(this.getClass());
	private static final long serialVersionUID = 1L;

	private int iNumeroInfortuniUO = 0;
	private int iFatale = 0;
	private int iSevero = 0;
	private int iSignificativo = 0;
	private int iOrdinari = 0;
	private float fKInf = 0.00f;
	private boolean isFatale = false;
	private boolean isSeveroSignificante = false;
	private boolean isOrdinario = false;
	private String sNCI = "";
	private float fNCI = 0.00f;
	private float safetyIndex = 0.00f;
	private int iNumGR = 0;
	private int iNumGG = 0;
    private String sJobOutput = "";
    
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
        
        /*final HttpDestination destinazioneCoefficienti = DestinationAccessor
                    .getDestination("destinazioneCoefficienti")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/
        
        /*final HttpDestination destinazioneMotore = DestinationAccessor
                    .getDestination("destinazioneMotore")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/

	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		int i = 0;
		
		// Recupero i parametri di lancio del JOB
		String sJobID			= this.getHeaderParam(request, "x-sap-job-id");
		String sJobScheduleID	= this.getHeaderParam(request, "x-sap-job-schedule-id");
		String sJobRunID		= this.getHeaderParam(request, "x-sap-job-run-id");
		String sSchedulerHost	= this.getHeaderParam(request, "x-sap-scheduler-host");
		String sRunAt			= this.getHeaderParam(request, "x-sap-run-at");
		
		float safetyIndexOrdinaro		= 0f;
		float safetyIndexSignif 		= 0f;
		float safetyIndexSevero 		= 0f;
		
		sJobOutput = "";
	
		DefaultInSCANControlliService		servizioControlli				= new DefaultInSCANControlliService();
		DefaultInSCANInfortuniService		servizioInfortuni				= new DefaultInSCANInfortuniService();
		DefaultInSCANMotoreCalcoloService	servizioMotoreCalcolo 			= new DefaultInSCANMotoreCalcoloService();
		DefaultInIPDAIDAAccidentsService servizioAida               = new DefaultInIPDAIDAAccidentsService();
       // DefaultInSCANMessageService         servizioMessage                 = new DefaultInSCANMessageService();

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
			log.info("RECUPERO COEFFICIENTI");
	        // RECUPERO COEFFICIENTI
			
			List<Coefficienti> listaCoefficienti = this.leggiTabellaCoefficientiDB(country);
			
			safetyIndexOrdinaro		= this.leggiCoefficienteInternal(listaCoefficienti, "safetyIndexOrdinaro", country);
			safetyIndexSignif		= this.leggiCoefficienteInternal(listaCoefficienti, "safetyIndexSignif", country);
			safetyIndexSevero		= this.leggiCoefficienteInternal(listaCoefficienti, "safetyIndexSevero", country);
			
	        // LEGGO LA PROFONDITÀ DI CALCOLO CHE DEVE AVERE IL MATCHING INDEX
			log.info("MATCHING INDEX");
			FrequenzaCalcoloCSI frequenzaCalcoloCSI = new FrequenzaCalcoloCSI();
			
            List<FrequenzaCalcoloCSI> listaFrequenzaCalcoloCSI = new DefaultInSCANIndiceRischioService()
                .withServicePath("/mesafwsfactorsV2")
                .getAllFrequenzaCalcoloCSI()
                .filter( FrequenzaCalcoloCSI.ID_FREQUENZA.eq("idSIE") )
                .filter( FrequenzaCalcoloCSI.COMPANY_CODE.eq(country) )
				.select().execute(DestinationAccessor
                    .getDestination("destinazioneCoefficienti")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));
				//.select().execute(destinazioneCoefficienti);
				// .select().execute(new ErpConfigContext("destinazioneCoefficienti"));
			if ( listaFrequenzaCalcoloCSI.size() > 0 ) { frequenzaCalcoloCSI = listaFrequenzaCalcoloCSI.get(0);	};
			
	        // CALCOLO GLI ESTREMI DELLA PROFONDITÀ DI CALCOLO
			
			String sDataInizio = "";
			String sDataFine = "";
			
			// E' stato selezionato come range un numero di N mesi
			if ( frequenzaCalcoloCSI.getSelezionato().equals("N") ) {
				
				// DATA INIZIO ( OGGI MENO X MESI )
				SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd");
				int iMesi = 0 - frequenzaCalcoloCSI.getNumeroMesi();
				Calendar c = Calendar.getInstance();
				c.setTime(new Date());
				c.add(Calendar.MONTH, iMesi);
				Date d = c.getTime();
				sDataInizio = format.format(d);
				
				// DATA FINE ( OGGI )
				String sAnno	= String.valueOf( LocalDate.now().getYear() );
				String mese		= String.valueOf( String.format("%02d", LocalDate.now().getMonthValue()) );
				String giorno	= String.valueOf( String.format("%02d", LocalDate.now().getDayOfMonth()) );
				sDataFine	= sAnno + mese + giorno;
				
			}
			
			// E' stato selezionato come range una "data inizio" - "data fine"
			else if ( frequenzaCalcoloCSI.getSelezionato().equals("D") ) {
				
				sDataInizio = frequenzaCalcoloCSI.getDataDa();
				sDataFine = frequenzaCalcoloCSI.getDataA();
				
			}
			log.info("RECUPERO UNITA OPERATIVE");
	        // RECUPERO LE UNITA' OPERATIVE
	
			sJobOutput += "RECUPERO LE UNITA' OPERATIVE \n";
            /*final List<ListaUnitaOperative> listaUnitaOperative = servizioControlli
            .withServicePath("/mesafcontrolsV2")
            .getAllListaUnitaOperative()
            .filter(ListaUnitaOperative.COMPANY_CODE.eq(country)).select().execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));*/
            //.getAllListaUnitaOperative().select().execute(destinazioneControlli);
			// final List<ListaUnitaOperative> listaUnitaOperative = servizioControlli.getAllListaUnitaOperative().select().execute(new ErpConfigContext("destinazioneControlli"));
          
            List<UO_SCP> listaUnitaOperative = new ArrayList<UO_SCP>();
         
            try {
                DefaultInSCANMessageService servizioMessage = new DefaultInSCANMessageService();
                //listaUnitaOperative = servizioMessage.withServicePath("/odata/v2/Message_Service/").getAllUO_SCP().select().execute(DestinationAccessor.getDestination("SCAN_HTTP_MESSAGESERVICE").asHttp().decorate(DefaultErpHttpDestination::new));    
           
                listaUnitaOperative = servizioMessage
                .withServicePath("/odata/v2/Message_Service")
                .getAllUO_SCP()
                .select(UO_SCP.DTEZUO).execute(DestinationAccessor
                .getDestination("SCAN_HTTP_MESSAGESERVICE")
                 .asHttp()
                 .decorate(DefaultErpHttpDestination::new));
           
            } catch (Exception e) {
                log.info("Job Failed - MessageService - Error message: {}" + e.getMessage() + "\n");
                e.printStackTrace();
                sJobOutput +=  "Job Failed - MessageService - Error message: {}" + e.getMessage() + "\n";
            }   
            log.info("listaUnitaOperative SIZE: " + listaUnitaOperative.size() + "\n");
			for (i = 0; i < listaUnitaOperative.size(); i++  ) {
				try {					
					// RECUPERO GLI INFORTUNI DI QUELLA UO NEL PERIODO SELEZIONATO COME PROFONDITA' DI CALCOLO
					
					fKInf					= 0.00f;
					iNumeroInfortuniUO		= 0;
					iFatale 				= 0;
					iSevero 				= 0;
					iSignificativo			= 0;
					iOrdinari				= 0;
					isFatale				= false;
					isSeveroSignificante	= false;
					isOrdinario 			= false;

					/*final List<Storico_Infortuni> listaInfortuniAll = servizioInfortuni.getAllStorico_Infortuni()
						.filter(Storico_Infortuni.CODICEUA.eq(listaUnitaOperative.get(i).getUnita_operativa()))
						.select().execute(new ErpConfigContext("destinazioneCantieri")); 
						
					List<Storico_Infortuni> listaInfortuni = new ArrayList<>();*/
                    final HttpDestination destinazioneAida = DestinationAccessor
                            .getDestination("destinazioneAida")
                            .asHttp()
                            .decorate(DefaultErpHttpDestination::new);

                    final List<HS_ACCIDENT> listaInfortuniAll = servizioAida
                        .withServicePath("/meaccidentsV2/v2/odata/v4/CatalogAccidents/")
                        .getAllHS_ACCIDENT()
						//.filter(HS_ACCIDENT.ORG_UNIT_CODE2.eq(listaUnitaOperative.get(i).getUnita_operativa()))
                        .filter(HS_ACCIDENT.ORG_UNIT_CODE2.eq(listaUnitaOperative.get(i).getDTEZUO()))
						.select(
						HS_ACCIDENT.ID_INCIDENT,
						HS_ACCIDENT.ORG_UNIT_CODE2,
						HS_ACCIDENT.FIRST_DAY_OUT,
						HS_ACCIDENT.ACCIDENT_SEVERITY).execute(destinazioneAida);
                        //        .filter(HS_ACCIDENT.GROUP_P.eq(country))
						// .select().execute(new ErpConfigContext("destinazioneAida"));
						
					List<HS_ACCIDENT> listaInfortuni = new ArrayList<>();	
					log.info("AIDA SIZE:" + listaInfortuniAll.size() );
					for( int iListaInf = 0; iListaInf < listaInfortuniAll.size(); iListaInf++ ) {
					  if( listaInfortuniAll.get(iListaInf).getFirstDayOut() != null){
						LocalDateTime sDataInfortunio = listaInfortuniAll.get(iListaInf).getFirstDayOut();								// FORMATO GG/MM/AAAA
						String sDataInfortunioFormattata = this.convertDate(sDataInfortunio);
							//sDataInfortunio.substring(6,10) + sDataInfortunio.substring(3,5) + sDataInfortunio.substring(0,2); 	// FORMATO AAAAMMGG
						
						if (	Integer.parseInt(sDataInfortunioFormattata) >= Integer.parseInt(sDataInizio) && 
								Integer.parseInt(sDataInfortunioFormattata) <= Integer.parseInt(sDataFine) ) {
									
							listaInfortuni.add( listaInfortuniAll.get(iListaInf) );	
									
						}
					  }
					}
					
					//sJobOutput += "UO: " + listaUnitaOperative.get(i).getUnita_operativa() + "\n";
                    sJobOutput += "UO: " + listaUnitaOperative.get(i).getDTEZUO() + "\n";
                    log.info("UO: " + listaUnitaOperative.get(i).getDTEZUO() + "\n" );
					iNumeroInfortuniUO = listaInfortuni.size();
					log.info("NumeroInfortuniUO: " + iNumeroInfortuniUO + "\n" );
					sJobOutput += "NumeroInfortuniUO: " + iNumeroInfortuniUO + "\n";
					listaInfortuni.forEach( infortunio -> {
						
					  if(infortunio.getAccidentSeverity() != null){
						switch ( infortunio.getAccidentSeverity() ) {
							
							// FATALI
							case "FAT":
								iFatale++;
								isFatale = true;
								break;
								
							// SEVERI
							case "SEV":
								iSevero++;
								isSeveroSignificante = true;
								break;
								
							// SIGNIFICANTI
							case "SIG":
								iSignificativo++;
								isSeveroSignificante = true;
								break;
								
							// ORDINARI
							case "MIN":
								iOrdinari++;
								isOrdinario = true;
								break;
                    //Start Ins. LPDS bugfix/1.0.13-INSSC006-13-inc000082515445-aida-e-scan-infortuni
                            // SEVERI --> HPO + PLCF
							case "LCA":
							iSevero++;
							isSeveroSignificante = true;
							break;
                            case "HPO":
							iSevero++;
							isSeveroSignificante = true;
							break;
							case "PLCF":
							iSevero++;
							isSeveroSignificante = true;
							break;
                            // SIGNIFICANT --> 'RI'							   
                            case "RI":
                            iSignificativo++;
                            isSeveroSignificante = true;
                            break;
	                        // ORDINARI --> 'MI'
                            case "MI":
                            iOrdinari++;
                            isOrdinario = true;
                            break;
                    //End Ins. LPDS bugfix/1.0.13-INSSC006-13-inc000082515445-aida-e-scan-infortuni
						}
					  }
					});
					
					SafetyIndexEnel nuovoSafetyIndex = new SafetyIndexEnel();
					//nuovoSafetyIndex.setUnitaOperativa(listaUnitaOperative.get(i).getUnita_operativa());
                    nuovoSafetyIndex.setUnitaOperativa(listaUnitaOperative.get(i).getDTEZUO());
					nuovoSafetyIndex.setFatali(iFatale);
					nuovoSafetyIndex.setSeveri(iSevero);
					nuovoSafetyIndex.setSignificanti(iSignificativo);
                    nuovoSafetyIndex.setOrdinari(iOrdinari);
                    nuovoSafetyIndex.setCompanyCode(country);
					
			        // CALCOLO KINF
					
					fKInf = iFatale + ( iSevero * safetyIndexSevero ) + ( iSignificativo * safetyIndexSignif ) + ( iOrdinari * safetyIndexOrdinaro );
					
					sJobOutput += "Kinf: " + fKInf + "\n";
					log.info("Kinf: " + fKInf + "\n");
					// RECUPERO L' INDICE DI NON CONFORMITA' DI QUELL'IMPRESA
					
					sNCI		= "";
					fNCI		= 0.00f;
					safetyIndex	= 0.00f;
					iNumGR		= 0;
					iNumGG		= 0;
					
                    final List<NonConformitaUnitaOperativa> listaNCI = servizioMotoreCalcolo
                        .withServicePath("/mewskpiriskV2")
                        .getAllNonConformitaUnitaOperativa()
						//.filter(NonConformitaUnitaOperativa.UNITA_OPERATIVA.eq(listaUnitaOperative.get(i).getUnita_operativa()))
                        .filter(NonConformitaUnitaOperativa.UNITA_OPERATIVA.eq(listaUnitaOperative.get(i).getDTEZUO()))
                        .filter(NonConformitaUnitaOperativa.RISCHIO_SPECIFICO.eq("TOTAL"))
                        .filter(NonConformitaUnitaOperativa.COMPANY_CODE.eq(country))
						.select().execute(DestinationAccessor
                    .getDestination("destinazioneMotoreDOM")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new)); 
				
						
					sJobOutput += "Estrazione NCI UO OK \n";
					log.info("Estrazione NCI UO OK \n");
					listaNCI.forEach( itemNCI -> {
						sNCI	= (String) itemNCI.getIndiceNCI();	
						iNumGR	= (Integer) itemNCI.getNumGR();	
						iNumGG	= (Integer) itemNCI.getNumGG();	
					});
					
					sJobOutput += "NCI: " +  sNCI + " - " +  iNumGR + " - " + iNumGG + "\n";
					log.info("NCI: " +  sNCI + " - " +  iNumGR + " - " + iNumGG + "\n");
			        // CALCOLO IL SAFETY INDEX
			
					if ( sNCI != "" ) {
						fNCI = Float.valueOf(sNCI);
					}
					
					sJobOutput += "Calcolo il safety index \n";
					log.info("Calcolo il safety index \n");
					safetyIndex = (100 * (1 - fNCI )) * (1 - fKInf) ;
					
					sJobOutput += "Safety index: " + safetyIndex + "\n";
					log.info("Safety index: " + safetyIndex + "\n");
					// RICLASSIFICAZIONE PER IMPRESE CON SAFETY INDEX A ZERO
					
					if (safetyIndex <= 0) {
						if (isFatale) {
							safetyIndex = 0;
						} else if (isSeveroSignificante) {
							safetyIndex = 10;
						} else if (isOrdinario) {
							safetyIndex = 20;
						} else if (iNumGR >= 1) {
							safetyIndex = 30;
						} else if (iNumGG >= 1) {
							safetyIndex = 31;
						}
					}
					
					nuovoSafetyIndex.setSafetyIndex(String.valueOf(safetyIndex));
					
					sJobOutput += "Safety index: " + safetyIndex + "\n";
					log.info("Safety index: " + safetyIndex + "\n");
					// SALVO O MODIFICO IL DB
					
					try {
                        log.info("SALVO DB \n");
						sJobOutput += "SALVO DB \n";
                        new DefaultInSCANMotoreCalcoloService()
                        .withServicePath("/mewskpiriskV2")
                        .createSafetyIndexEnel(nuovoSafetyIndex)
                        .execute(DestinationAccessor
                    .getDestination("destinazioneMotoreDOM")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                    log.info("MODIFICO DB \n");
                        sJobOutput += "MODIFICO DB \n";
					} 
					catch (ODataException erroreCreazione) {
                        log.info("MODIFICO DB \n");
						sJobOutput += "MODIFICO DB \n";
                        new DefaultInSCANMotoreCalcoloService()
                        .withServicePath("/mewskpiriskV2")
                        .updateSafetyIndexEnel(nuovoSafetyIndex).modifyingEntity()
                        .execute(DestinationAccessor
                    .getDestination("destinazioneMotoreDOM")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                    log.info("MODIFICO OK \n");
                        sJobOutput += "MODIFICO OK \n";
					}
				}
				catch (ODataException erroreEstrazioneInfortuni) { 
                    log.info("Job Failed - erroreEstrazioneInfortuni - Error message: {}" + erroreEstrazioneInfortuni.getMessage() + "\n" );
                    erroreEstrazioneInfortuni.printStackTrace();
                    sJobOutput +=  "Job Failed - erroreEstrazioneInfortuni - Error message: {}" + erroreEstrazioneInfortuni.getMessage() + "\n";                
                }
				catch (Exception e) {
                    log.info("Job Failed - erroreEstrazioneInfortuni - Error message: {}" + e.getMessage() + "\n" );
                    e.printStackTrace();
                    sJobOutput +=  "Job Failed - Error message: {}" + e.getMessage() + "\n";
                }
			};
		}
		catch (ODataException erroreEstrazioneImprese) {
            log.info("Job Failed - erroreEstrazioneImprese - Error message: {}" + erroreEstrazioneImprese.getMessage() + "\n" );
            erroreEstrazioneImprese.printStackTrace();
                sJobOutput +=  "Job Failed - erroreEstrazioneImprese - Error message: {}" + erroreEstrazioneImprese.getMessage() + "\n";
			// - - -
		}
        catch (Exception e) {
            log.info("Job Failed - GENERICO - Error message: {}" + e.getMessage() + "\n" );
        e.printStackTrace();
        sJobOutput +=  "Job Failed - Error message: {}" + e.getMessage() + "\n";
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
		HttpResponse postResponse = httpClientJob.execute(putRequest);
			
        // --- --- --- --- FINE GESTIONE JOB ASINCRONO	
		
	}

	// -------------------------------------------------------------------------------------

	private String getHeaderParam(HttpServletRequest request, String valore) {
		return request.getHeader(valore);
	}

	private List<Coefficienti> leggiTabellaCoefficientiDB(String country) {

		// Dichiarazione dei servizi
		DefaultInSCANIndiceRischioService servizioCoefficientiCorrettivi = new DefaultInSCANIndiceRischioService();

		List<Coefficienti> listaCoefficienti = new ArrayList<>();

		try {

            listaCoefficienti = servizioCoefficientiCorrettivi
                    .withServicePath("/mesafwsfactorsV2")
                    .getAllCoefficienti()
					.filter(Coefficienti.ID_COEFF.eq("safetyIndexOrdinaro")
							.or(Coefficienti.ID_COEFF.eq("safetyIndexSignif"))
                            .or(Coefficienti.ID_COEFF.eq("safetyIndexSevero")))
                    .filter(Coefficienti.COMPANY_CODE.eq(country))        
					.select().execute(DestinationAccessor
                    .getDestination("destinazioneCoefficienti")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));
					//.select().execute(destinazioneCoefficienti);
					// .select().execute(new ErpConfigContext("destinazioneCoefficienti"));

		} catch (ODataException erroreLetturaServizio) {
            
			// ---
		}

		return listaCoefficienti;
	}

	private float leggiCoefficienteInternal(List<Coefficienti> tabellaCoefficienti, String chiaveRicerca, String country) {

		float fValoreCoefficiente = 0.00f;

		// Loop sulle righe lette da DB
		for (int i = 0; i < tabellaCoefficienti.size(); i++) {
			// Se trovo la chiave desiderata
			if (tabellaCoefficienti.get(i).getId_Coeff().equals(chiaveRicerca) && tabellaCoefficienti.get(i).getCompanyCode().equals(country) ) {
				// Restituisco il valore del campo
				fValoreCoefficiente = Float.valueOf(tabellaCoefficienti.get(i).getValore().toString());
			}
		}

		return fValoreCoefficiente;
	}

	private String convertDate(LocalDateTime currentDateTime) {
		DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd");
		String formattedDateTime = currentDateTime.format(formatter);
		return formattedDateTime;
	}

}
