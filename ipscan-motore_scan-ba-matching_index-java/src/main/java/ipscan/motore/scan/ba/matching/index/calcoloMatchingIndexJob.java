/* - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - -

	La servlet verrà richiamata da un JOB e avrà l'unico scopo di 
	valorizzare la tabella con le informazioni
	CANTIERE - CONTROLLORE - MATCHING INDEX
	senza aggiungere logiche aggiuntive di assegnazione
	
- - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - */

package ipscan.motore.scan.ba.matching.index;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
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

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
// import com.sap.cloud.sdk.s4hana.datamodel.odata.helper.Order;
import com.sap.cloud.sdk.datamodel.odata.helper.Order;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import ipscan.motore.scan.ba.matching.index.utils.Utility;
import vdm.namespaces.inscancantieri.Attivita_Cantiere;
// MICROSERVIZIO CANTIERI
import vdm.namespaces.inscancantieri.Cantiere;
import vdm.namespaces.inscancantieri.PeriodiIndisponibilita;
import vdm.namespaces.inscancantieri.ViewMatchingIndex;
import vdm.namespaces.inscanindicerischio.AttivitaRischio;
// MICROSERVIZIO COEFFICIENTI CORRETTIVI
import vdm.namespaces.inscanindicerischio.Coefficienti;
import vdm.namespaces.inscanmotorecalcolo.MatchingIndex;
import vdm.services.DefaultInSCANCantieriService;
import vdm.services.DefaultInSCANIndiceRischioService;
// MICROSERVIZIO MOTORE
import vdm.services.DefaultInSCANMotoreCalcoloService;

// UTILITY




@WebServlet("/calcoloMatchingIndexJob")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloMatchingIndexJob extends HttpServlet {

	private static final long serialVersionUID = 1L;

	protected void doGet(HttpServletRequest request, HttpServletResponse response)
			throws ServletException, IOException {

		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");

		// Recupero parametri del JOB

		String sJobID = this.getHeaderParam(request, "x-sap-job-id");
		String sJobScheduleID = this.getHeaderParam(request, "x-sap-job-schedule-id");
		String sJobRunID = this.getHeaderParam(request, "x-sap-job-run-id");

		// Calcolo la data odierna

		String sAnno = String.valueOf(LocalDate.now().getYear());
		String mese = String.valueOf(String.format("%02d", LocalDate.now().getMonthValue()));
		String giorno = String.valueOf(String.format("%02d", LocalDate.now().getDayOfMonth()));
		String sOggi = sAnno + mese + giorno;

		JsonObject jsonOut = new JsonObject();
		JsonArray arrayOut = new JsonArray();

		try {

           /*final HttpDestination companyLanguDestination = DestinationAccessor
                    .getDestination("getCompanyLangu")
                    .asHttp();*/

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

			DefaultInSCANCantieriService servizioCantieri = new DefaultInSCANCantieriService();
			DefaultInSCANIndiceRischioService servizioCoefficientiCorrettivi = new DefaultInSCANIndiceRischioService();

			// Recupero i coefficienti parametrici del Detection Rate

            List<Coefficienti> listaCoefficienti = this._leggiTabellaCoefficientiDB(country);
        
			float fDetectionRateRS = this._leggiCoefficiente(listaCoefficienti, "detectionRateRS", country);
 
			float fDetectionRateContr = this._leggiCoefficiente(listaCoefficienti, "detectionRateContr", country);
            

			// Recupero tutti i controllori da esaminare
            /*final HttpDestination httpDestination = DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/

			// Controllori abilitati al dispatching automatico
            List<ViewMatchingIndex> listaControlloriTOT = servizioCantieri
                    .withServicePath("/meworksitesV2")
                    .getAllViewMatchingIndex()
					.orderBy(ViewMatchingIndex.USER, Order.ASC).select()
					.execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
					//.execute(httpDestination);
					// .execute(new ErpConfigContext("destinazioneCantieri"));

			// Leggo tutte le indisponibilità
            List<PeriodiIndisponibilita> tPeriodiIndisponibilita = servizioCantieri
                    .withServicePath("/meworksitesV2")
                    .getAllPeriodiIndisponibilita()
                    .filter(PeriodiIndisponibilita.DELETED.ne("X"))
                    .filter(PeriodiIndisponibilita.COMPANY_CODE.eq(country))
					.execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
					//.execute(httpDestination);
					// .execute(new ErpConfigContext("destinazioneCantieri"));

			// Creo una lista con i soli controllori abilitati al dispactching che non si
			// sono dichiarati indisponibili
			List<ViewMatchingIndex> listaControllori = this._controllaDisponibilita(listaControlloriTOT,
					tPeriodiIndisponibilita, sOggi);

			jsonOut.addProperty("Controllori", listaControllori.size());
			// Recupero tutti i cantieri non chiusi di oggi

            List<Cantiere> listaCantieri = servizioCantieri
                    .withServicePath("/meworksitesV2")
                    .getAllCantiere().select().filter(Cantiere.STATO.ne("CH"))
					.filter(Cantiere.NUM_CONTROLLI_PROPOSTI.eq(0)).filter(Cantiere.NUM_CONTROLLI_ACCETTATI.eq(0))
					.filter(Cantiere.NUM_CONTROLLI_IN_CORSO.eq(0)).filter(Cantiere.NUM_CONTROLLI_CONCLUSI.eq(0))
                    .filter(Cantiere.ATTRIBUTO_CANTIERE.eq("00")).filter(Cantiere.DATA_PIANIFICATA.eq(sOggi))
                    .filter(Cantiere.COMPANY_CODE.eq(country))
					.execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
					//.execute(httpDestination);
					// .execute(new ErpConfigContext("destinazioneCantieri"));

            jsonOut.addProperty("Cantieri", listaCantieri.size());

			for (int iCantieri = 0; iCantieri < listaCantieri.size(); iCantieri++) {

				Cantiere oCantiere = new Cantiere();
				oCantiere = listaCantieri.get(iCantieri);

				// Leggo le attività dichiarate attive sul cantiere
				// Tutte se il cantiere e proposto, solo quelle selezionate dal preposto se è da
				// aperto in poi

				List<Attivita_Cantiere> listaAttiviaCantiere = new ArrayList<>();

				if (oCantiere.getStato().equals("SC")) {
                    listaAttiviaCantiere = servizioCantieri
                            .withServicePath("/meworksitesV2")
                            .getAllAttivita_Cantiere().select()
                            .filter(Attivita_Cantiere.ID_CANTIERE.eq(oCantiere.getId_cantiere()))
                            .filter(Attivita_Cantiere.COMPANY_CODE.eq(country))
							.execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
							//.execute(httpDestination);
							// .execute(new ErpConfigContext("destinazioneCantieri"));
				} else {
                    listaAttiviaCantiere = servizioCantieri
                            .withServicePath("/meworksitesV2")
                            .getAllAttivita_Cantiere().select()
							.filter(Attivita_Cantiere.ID_CANTIERE.eq(oCantiere.getId_cantiere()))
                            .filter(Attivita_Cantiere.SELEZIONATO_PREPOSTO.eq("X"))
                            .filter(Attivita_Cantiere.COMPANY_CODE.eq(country))
							.execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
							//.execute(httpDestination);
							// .execute(new ErpConfigContext("destinazioneCantieri"));
				}

				// Per ogni attività leggo i rischi specifici per determinare se presenti o meno
				// sul cantiere

				int presenzaEL = 0;
				int presenzaHT = 0;
				//int presenzaUTS = 0;
				int presenzaMR = 0;

				for (int iAttivita_Cantiere = 0; iAttivita_Cantiere < listaAttiviaCantiere.size(); iAttivita_Cantiere++) {
                     /*final HttpDestination destinazioneCoefficienti = DestinationAccessor
                        .getDestination("destinazioneCoefficienti")
                        .asHttp()
                        .decorate(DefaultErpHttpDestination::new);*/

                    List<AttivitaRischio> listaAttivitaRischio = servizioCoefficientiCorrettivi
                            .withServicePath("/mesafwsfactorsV2")
                            .getAllAttivitaRischio()
							.select()
							.filter(AttivitaRischio.ID_ATTIVITA
									.eq(listaAttiviaCantiere.get(iAttivita_Cantiere).getCodice_attivita()))
							.execute(DestinationAccessor
                        .getDestination("destinazioneCoefficienti")
                        .asHttp()
                        .decorate(DefaultErpHttpDestination::new));
							//.execute(destinazioneCoefficienti);
							// .execute(new ErpConfigContext("destinazioneCoefficienti"));

					for (int iAttivitaRischio = 0; iAttivitaRischio < listaAttivitaRischio.size(); iAttivitaRischio++) {
						if (Float.valueOf(listaAttivitaRischio.get(iAttivitaRischio).getPesoRischio()) > 0) {
							// Presenza Rischio Elettrico
							if (listaAttivitaRischio.get(iAttivitaRischio).getIdRischio().equals("EL")) {
								presenzaEL = 1;
							}
							// Presenza Rischio Caduta dall'alto
							else if (listaAttivitaRischio.get(iAttivitaRischio).getIdRischio().equals("HT")) {
								presenzaHT = 1;
							}
							// Presenza Rischio Urto - Taglio - Schiacciamento
							//else if (listaAttivitaRischio.get(iAttivitaRischio).getIdRischio().equals("UTS")) {
							else if (listaAttivitaRischio.get(iAttivitaRischio).getIdRischio().equals("MR")) {
								//presenzaUTS = 1;
								presenzaMR = 1;
							}
						}
					}
					;

				}
				;

				// Per ogni cantiere calcolo il matching index

				//arrayOut.addAll(this._calcolaMatchingIndex(oCantiere, presenzaEL, presenzaHT, presenzaUTS,
				arrayOut.addAll(this._calcolaMatchingIndex(oCantiere, presenzaEL, presenzaHT, presenzaMR,
						listaControllori, fDetectionRateRS, fDetectionRateContr, sOggi));

			}

		} catch (ODataException e) {
			e.printStackTrace();
		}

		jsonOut.add("MatchingIndex", arrayOut);
		response.getWriter().write(new Gson().toJson(jsonOut));

		// --- --- --- --- GESTIONE JOB ASINCRONO

		// Creo la stringa di update
		String jobToUpdate = "/scheduler/jobs/" + sJobID + "/schedules/" + sJobScheduleID + "/runs/" + sJobRunID;

		// Preparo il body della chiamata di aggiornamento dello stato del JOB
		JsonObject requestBodyJSON = new JsonObject();
		requestBodyJSON.addProperty("success", true);
		requestBodyJSON.addProperty("message", jsonOut.toString());
		StringEntity requestBodyToString = new StringEntity(requestBodyJSON.toString());
        /*final HttpDestination destinazioneJobAsync = DestinationAccessor
                            .getDestination("destinazioneJobAsync")
                            .asHttp();*/

		// Preparo l'header della chimata di aggiornamento dello stato del JOB
		//HttpClient httpClient = DestSingleton.getInstance().getHttpClient("destinazioneJobAsync");
		//HttpClient httpClient = HttpClientAccessor.getHttpClient(destinazioneJobAsync);
		HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor
                            .getDestination("destinazioneJobAsync")
                            .asHttp());
		HttpPut putRequest = new HttpPut(jobToUpdate);
		putRequest.addHeader("content-type", "application/json");
		putRequest.setEntity(requestBodyToString);

		response.setStatus(202);

		// Cambio lo stato della schedulazione al termine del JOB
		HttpResponse postResponse = httpClient.execute(putRequest);

		// --- --- --- --- FINE GESTIONE JOB ASINCRONO

	}

	// -------------------------------------------------------------------------------------
	// UTILITY

	private String getHeaderParam(HttpServletRequest request, String valore) {
		return request.getHeader(valore);
	}

	private List<Coefficienti> _leggiTabellaCoefficientiDB(String country) {

		// Dichiarazione dei servizi
		DefaultInSCANIndiceRischioService servizioCoefficientiCorrettivi = new DefaultInSCANIndiceRischioService();

		List<Coefficienti> listaCoefficienti = new ArrayList<>();

		try {

            /*final HttpDestination destinazioneCoefficienti = DestinationAccessor
                        .getDestination("destinazioneCoefficienti")
                        .asHttp()
                        .decorate(DefaultErpHttpDestination::new);*/

            listaCoefficienti = servizioCoefficientiCorrettivi
                    .withServicePath("/mesafwsfactorsV2")
                    .getAllCoefficienti()
					.filter(Coefficienti.ID_COEFF.eq("detectionRateRS")
                            .or(Coefficienti.ID_COEFF.eq("detectionRateContr")))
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

	private float _leggiCoefficiente(List<Coefficienti> tabellaCoefficienti, String chiaveRicerca, String country) {

		float fValoreCoefficiente = 0.00f;

		// Loop sulle righe lette da DB
		for (int i = 0; i < tabellaCoefficienti.size(); i++) {
			// Se trovo la chiave desiderata
			if (tabellaCoefficienti.get(i).getId_Coeff().equals(chiaveRicerca) && tabellaCoefficienti.get(i).getCompanyCode().equals(country))  {
				// Restituisco il valore del campo
				fValoreCoefficiente = Float.valueOf(tabellaCoefficienti.get(i).getValore().toString());
			}
		}

		return fValoreCoefficiente;
	}

	// Funzione che dati tutti i controllori abilitati al matching index /
	// dispatching automatico
	// Restituisce solo quelli disponibili da calendario controllore

	private List<ViewMatchingIndex> _controllaDisponibilita(List<ViewMatchingIndex> controlloriTOT,
			List<PeriodiIndisponibilita> tPeriodiIndisponibilita, String sOggi) {
		List<ViewMatchingIndex> listaControllori = new ArrayList<>();
		int iPeriodo = 0;
		boolean aggiungi=false;
		for (int iControllore = 0; iControllore < controlloriTOT.size(); iControllore++) {
			aggiungi=true;
			for (iPeriodo = 0; iPeriodo < tPeriodiIndisponibilita.size(); iPeriodo++) {
				if (Integer.parseInt(tPeriodiIndisponibilita.get(iPeriodo).getInizioValidita()) <= Integer
						.parseInt(sOggi)
						&& Integer.parseInt(tPeriodiIndisponibilita.get(iPeriodo).getFineValidita()) >= Integer
								.parseInt(sOggi)) {
					if (tPeriodiIndisponibilita.get(iPeriodo).getUser().equals(controlloriTOT.get(iControllore).getUser())) {
						aggiungi=false;
//						break;
						/*
						 * // appena vedo che il controllore è indisponibile per uno dei periodi
						 * coinvolti, passo direttamente a controllare il prossimo controllore
						 * iControllore += 1; iPeriodo = 0;
						 */ }
				}
			}
			if (aggiungi)	listaControllori.add(controlloriTOT.get(iControllore));
/*			if (iPeriodo == tPeriodiIndisponibilita.size())
				listaControllori.add(controlloriTOT.get(iControllore));
*/		}
		return listaControllori;
	}

	// Funzione richiamata per ogni cantiere
	// Per ogni cantiere esamino tutti i controllori per calcolare il matching index

	//private JsonArray _calcolaMatchingIndex(Cantiere oCantiere, int presenzaEL, int presenzaHT, int presenzaUTS,
	private JsonArray _calcolaMatchingIndex(Cantiere oCantiere, int presenzaEL, int presenzaHT, int presenzaMR,
			List<ViewMatchingIndex> listaControllori, float fDetectionRateRS, float fDetectionRateContr, String sOggi) {

		JsonArray arrayOut = new JsonArray();
		String controlloreInLinea = "";

		for (int i = 0; i < listaControllori.size(); i++) {

			// Recupero tutte le altre entry della tabella listaControllori dove compare il
			// controllore
			// Ci saranno per ogni controllore 3 righe (EL-HT-MR (ex UTS)) per ogni ambito a cui è
			// associato
			// Se non è associato a nessun ambito ci saranno solo 3 righe (EL-HT-MR)

			List<ViewMatchingIndex> controlloriAssociati = new ArrayList<>();
			for (int iListaControllori = 0; iListaControllori < listaControllori.size(); iListaControllori++) {
				if (listaControllori.get(iListaControllori).getUser().equals(listaControllori.get(i).getUser())) {
					controlloriAssociati.add(listaControllori.get(iListaControllori));
				}
			}

			// Verifico se il controllore può fare controlli su quel cantiere analizzando
			// tutte le entry
			// Caso 1 -> la sua unità operativa coincide con quella del cantiere
			// Caso 2 -> il suo Ambito di competenza coincide con quello del cantiere alla
			// data odierna

			Boolean bAbilitatoControllo = false;
			for (int i2 = 0; i2 < controlloriAssociati.size(); i2++) {
				/*if (controlloriAssociati.get(i2).getUO_Controllore().equals(oCantiere.getUnita_operativa())
						|| (controlloriAssociati.get(i2).getUO_Ambito().equals(oCantiere.getUnita_operativa())*/
				if ((controlloriAssociati.get(i2).getUO_Ambito().equals(oCantiere.getUnita_operativa())
								&& Integer.parseInt(controlloriAssociati.get(i2).getData_Inizio()) <= Integer
										.parseInt(sOggi)
								&& Integer.parseInt(controlloriAssociati.get(i2).getData_Fine()) >= Integer
										.parseInt(sOggi))) {
					bAbilitatoControllo = true;
				}
			}

			// Se sto analizzando un controllore diverso dal precedente (il controllo farà
			// calcolare il matching index una volta per controllore)

			if (!controlloreInLinea.equals(listaControllori.get(i).getUser())) {

				float fMatchingIndex = 0f;

				JsonObject objectOut = new JsonObject();
				objectOut.addProperty("IDCantiere", oCantiere.getId_cantiere());
				objectOut.addProperty("Controllore", listaControllori.get(i).getUser());
				objectOut.addProperty("OccorrenzeView", controlloriAssociati.size());

				// Salvo il nuovo controllore in analisi

				controlloreInLinea = listaControllori.get(i).getUser();

                // Se il controllore è abilitato a fare controlli in quella UO
                
                    
       try {
                    /*final HttpDestination companyLanguDestination = DestinationAccessor
                            .getDestination("getCompanyLangu")
                            .asHttp();*/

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
				if (bAbilitatoControllo) {
					
					objectOut.addProperty("Abilitato:", "Y");

					// Recupero il Detection Rate Globale del controllore (sia Enel che Impresa)

					String sDetectionRateEnel = listaControllori.get(i).getNCIEnel();
					String sDetectionRateImpresa = listaControllori.get(i).getNCIContractor();

					// Recupero il Detection Rate del controllore per rischio specifico (sia Enel
					// che Impresa)

					String sDetectionRateELEnel = "0";
					String sDetectionRateELImpresa = "0";
					String sDetectionRateHTEnel = "0";
					String sDetectionRateHTImpresa = "0";
					//String sDetectionRateUTSEnel = "0";
					String sDetectionRateMREnel = "0";
					//String sDetectionRateUTSImpresa = "0";
					String sDetectionRateMRImpresa = "0";

					for (int i3 = 0; i3 < controlloriAssociati.size(); i3++) {

						if (controlloriAssociati.get(i3).getCodRischio().equals("EL")) {
							sDetectionRateELEnel = controlloriAssociati.get(i3).getNCIRischioSpecificoE();
							sDetectionRateELImpresa = controlloriAssociati.get(i3).getNCIRischioSpecificoC();
						} else if (controlloriAssociati.get(i3).getCodRischio().equals("HT")) {
							sDetectionRateHTEnel = controlloriAssociati.get(i3).getNCIRischioSpecificoE();
							sDetectionRateHTImpresa = controlloriAssociati.get(i3).getNCIRischioSpecificoC();
						//} else if (controlloriAssociati.get(i3).getCodRischio().equals("UTS")) {
						} else if (controlloriAssociati.get(i3).getCodRischio().equals("MR")) {
							//sDetectionRateUTSEnel = controlloriAssociati.get(i3).getNCIRischioSpecificoE();
							sDetectionRateMREnel = controlloriAssociati.get(i3).getNCIRischioSpecificoE();
							//sDetectionRateUTSImpresa = controlloriAssociati.get(i3).getNCIRischioSpecificoC();
							sDetectionRateMRImpresa = controlloriAssociati.get(i3).getNCIRischioSpecificoC();
						}

					}

					// Considero i detection rate in base al tipo di cantiere

					float fNCk = 0;
					float fDetectionRateEL = 0;
					float fDetectionRateHT = 0;
					//float fDetectionRateUTS = 0;
					float fDetectionRateMR = 0;

					// Cantiere ENEL

					if (oCantiere.getTipo().equals("E")) {
						fNCk = Utility.convertStringToFloat(sDetectionRateEnel);
						fDetectionRateEL = Utility.convertStringToFloat(sDetectionRateELEnel);
						fDetectionRateHT = Utility.convertStringToFloat(sDetectionRateHTEnel);
						//fDetectionRateUTS = Utility.convertStringToFloat(sDetectionRateUTSEnel);
						fDetectionRateMR = Utility.convertStringToFloat(sDetectionRateMREnel);
					}

					// Cantiere IMPRESA

					else if (oCantiere.getTipo().equals("I")) {
						fNCk = Utility.convertStringToFloat(sDetectionRateImpresa);
						fDetectionRateEL = Utility.convertStringToFloat(sDetectionRateELImpresa);
						fDetectionRateHT = Utility.convertStringToFloat(sDetectionRateHTImpresa);
						//fDetectionRateUTS = Utility.convertStringToFloat(sDetectionRateUTSImpresa);
						fDetectionRateMR = Utility.convertStringToFloat(sDetectionRateMRImpresa);
					}

					// Calcolo il MATCHING INDEX

					float indiceRischioCantiere = Utility.convertStringToFloat(oCantiere.getIndice_rischio());
					float fContributoControllore = Float.valueOf((fDetectionRateContr * fNCk));
					float fContributoRischioSpecifico = Float
							.valueOf(fDetectionRateRS * ((presenzaEL * fDetectionRateEL)
									//+ (presenzaHT * fDetectionRateHT) + (presenzaUTS * fDetectionRateUTS)));
									+ (presenzaHT * fDetectionRateHT) + (presenzaMR * fDetectionRateMR)));
					float fNumeratoreFattoreMerito = 100 * (fContributoControllore + fContributoRischioSpecifico);
                    float fDenominatoreFattoreMerito = 1;                    
           
					fMatchingIndex = indiceRischioCantiere
							* (fNumeratoreFattoreMerito / (fDenominatoreFattoreMerito + 0f));                
                    
                    String sMatchingIndex = String.valueOf(fMatchingIndex);
                    sMatchingIndex = String.format("%.04f", fMatchingIndex);
                    BigDecimal bdMatchingIndex = new BigDecimal (sMatchingIndex);
                    bdMatchingIndex.setScale(4, RoundingMode.FLOOR);

					objectOut.addProperty("IndiceDiRischioCantiere", indiceRischioCantiere);
					objectOut.addProperty("ContributoControllore", fContributoControllore);
					objectOut.addProperty("ContributoRischioSpecifico", fContributoRischioSpecifico);
                    objectOut.addProperty("NumeratoreFattoreMerito", fNumeratoreFattoreMerito);                    

					// SALVO IL MATCHING INDEX A DB
					MatchingIndex nuovoMatchingIndex = new MatchingIndex();
					nuovoMatchingIndex.setIdCantiere(oCantiere.getId_cantiere());
					nuovoMatchingIndex.setIdControllore(listaControllori.get(i).getUser());
				    nuovoMatchingIndex.setMatchingIndex(bdMatchingIndex);                   
                    nuovoMatchingIndex.setCompanyCode(country);
					try {
                        System.out.println("nuovoMatchingIndex" + nuovoMatchingIndex);
                         /*final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                                                .getDestination("destinazioneMotoreDOM")
                                                .asHttp()
                                                .decorate(DefaultErpHttpDestination::new);*/

                        new DefaultInSCANMotoreCalcoloService()
                                .withServicePath("/mewskpiriskV2")
                                .createMatchingIndex(nuovoMatchingIndex)
								.execute(DestinationAccessor
                                                .getDestination("destinazioneMotoreDOM")
                                                .asHttp()
                                                .decorate(DefaultErpHttpDestination::new));
								//.execute(destinazioneMotoreDOM);
								// .execute(new ErpConfigContext("destinazioneMotore"));
					} catch (ODataException e1) {
						e1.printStackTrace();
						try {
                            /*final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                                                .getDestination("destinazioneMotoreDOM")
                                                .asHttp()
                                                .decorate(DefaultErpHttpDestination::new);*/

                            new DefaultInSCANMotoreCalcoloService()
                                    .withServicePath("/mewskpiriskV2")
                                    .updateMatchingIndex(nuovoMatchingIndex)
                                    .modifyingEntity()
                                    .execute(DestinationAccessor
                                                .getDestination("destinazioneMotoreDOM")
                                                .asHttp()
                                                .decorate(DefaultErpHttpDestination::new));
                                    //.execute(destinazioneMotoreDOM);
									// .modifyingEntity().execute(new ErpConfigContext("destinazioneMotore"));
						} catch (ODataException e2) {
							e2.printStackTrace();
						}
					}

				} else { //stampo a log che l'ambito territoriale del controllore non corrisponde al cantiere E NON SALVO IL RECORD A DB
					objectOut.addProperty("Abilitato:", "N");
                }
            }
            catch (IOException e) { }

				objectOut.addProperty("MatchingIndex", fMatchingIndex);
				arrayOut.add(objectOut);
				
				/*
				// SALVO IL MATCHING INDEX A DB
				MatchingIndex nuovoMatchingIndex = new MatchingIndex();
				nuovoMatchingIndex.setIdCantiere(oCantiere.getId_cantiere());
				nuovoMatchingIndex.setIdControllore(listaControllori.get(i).getUser());
				// nuovoMatchingIndex.setMatchingIndex(String.valueOf(fMatchingIndex));
				nuovoMatchingIndex.setMatchingIndex(BigDecimal.valueOf(fMatchingIndex));
				try {
					new DefaultInSCANMotoreCalcoloService().createMatchingIndex(nuovoMatchingIndex)
							.execute(new ErpConfigContext("destinazioneMotore"));
				} catch (ODataException e1) {
					e1.printStackTrace();
					try {
						new DefaultInSCANMotoreCalcoloService().updateMatchingIndex(nuovoMatchingIndex)
								.modifyingEntity().execute(new ErpConfigContext("destinazioneMotore"));
					} catch (ODataException e2) {
						e2.printStackTrace();
					}
				}
				*/

			}
		}

		return arrayOut;

	}

}
