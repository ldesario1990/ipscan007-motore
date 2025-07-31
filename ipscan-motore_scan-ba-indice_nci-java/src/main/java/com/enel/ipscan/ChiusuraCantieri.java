package com.enel.ipscan;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import javax.servlet.ServletException;
import javax.servlet.annotation.HttpConstraint;
import javax.servlet.annotation.ServletSecurity;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpPut;
import org.apache.http.entity.StringEntity;

import com.enel.ipscan.utils.Utility;
import com.google.gson.JsonObject;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.datamodel.odata.helper.ExpressionFluentHelper;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.cruscottoanagrafica.DAYS_CLOSING_WORKSITES;
import vdm.namespaces.inscancantieri.Cantiere;
import vdm.namespaces.inscancantieri.StoricoStatiCantiere;
import vdm.namespaces.inscancantieri.ViewWorksiteAggrWorkersHistory;
import vdm.services.DefaultCruscottoAnagraficaService;
import vdm.services.DefaultInSCANCantieriService;

@WebServlet("/chiusuraCantieri")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
@Slf4j
public class ChiusuraCantieri extends HttpServlet {

	private static final long serialVersionUID = 1L;
	private String sJobOutput = "";

	private int vSkipNumber = 0; // INS. LPDS-001 Gestione a pacchetti
	private int vSkipNumberSospesi= 0;


	protected void doGet(HttpServletRequest request, HttpServletResponse response)
			throws ServletException, IOException {
		log.info("START - ChiusuraCantieri - doGet");
		String country = request.getParameter("company");

		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");

		// Recupero i parametri di lancio del JOB
		String sJobID = this.getHeaderParam(request, "x-sap-job-id");
		String sJobScheduleID = this.getHeaderParam(request, "x-sap-job-schedule-id");
		String sJobRunID = this.getHeaderParam(request, "x-sap-job-run-id");
		String sSchedulerHost = this.getHeaderParam(request, "x-sap-scheduler-host");
		String sRunAt = this.getHeaderParam(request, "x-sap-run-at");
		log.info("sJobID  : {}", sJobID);
		log.info("sJobScheduleID : {}", sJobScheduleID);
		log.info("sJobRunID : {}", sJobRunID);
		log.info("sSchedulerHost : {}", sSchedulerHost);
		log.info("sRunAt : {}", sRunAt);

		sJobOutput = "";
		vSkipNumber = 0; // INS. LPDS-001 Gestione a pacchetti
		vSkipNumberSospesi = 0;
		DefaultInSCANCantieriService servizioCantieri = new DefaultInSCANCantieriService();
		DefaultCruscottoAnagraficaService servizioCruscotto = new DefaultCruscottoAnagraficaService();


		try {
			log.info("Start date creation");
			// Calcolo la data odierna
			String anno = String.valueOf(LocalDate.now().getYear());
			String mese = String.valueOf(String.format("%02d", LocalDate.now().getMonthValue()));
			String giorno = String.valueOf(String.format("%02d", LocalDate.now().getDayOfMonth() - 1));
			String sOggi = anno + mese + giorno;
			log.info("Generated today date : {}", sOggi);
			// Start INS. LPDS-001 Gestione a pacchetti
			int vTopNumber = 999;
			int count = 1;



			//retrieve nu_giorni (metadata cruscotto anagrafica)
			final List<DAYS_CLOSING_WORKSITES> numDays = servizioCruscotto.withServicePath("/odata/v2/CatalogServiceAnaSol")
					.getAllDAYS_CLOSING_WORKSITES()
					.execute(DestinationAccessor.getDestination("CruscottoAnagraficheSol_CC").asHttp()
							.decorate(DefaultErpHttpDestination::new));

			Integer nDays = numDays.get(0).getN_DAYS();

			log.info("nDays: {} ", nDays);


			while (count > 0) {
				// End INS. LPDS-001 Gestione a pacchetti
				log.info("Start Cantieri extraction");
				// Estraggo tutti i cantieri da chiudere
				final List<Cantiere> listaCantieri = servizioCantieri.withServicePath("/meworksitesV2").getAllCantiere()
						.select().skip(vSkipNumber).top(vTopNumber).filter(Cantiere.STATO.ne("CH"))//INS. LPDS-001 Gestione a pacchetti SKIP E TOP
						.filter(Cantiere.STATO.ne("SO"))
						.filter(Cantiere.COMPANY_CODE.eq(country))
						.execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
								.decorate(DefaultErpHttpDestination::new));
				log.info("Cantieri to close : {}", listaCantieri.size());
				log.info("cantiere esempio: {}",Cantiere.ID_CANTIERE);
				// Start INS. LPDS-001 Gestione a pacchetti
				int lengthData = listaCantieri.size();


				if (lengthData > 0) {

					//check listaCantieriSospesi sono sospesi dall'utente con il campo estratto
					log.info("sono entrato nell'if");

					// End INS. LPDS-001 Gestione a pacchetti

					listaCantieri.forEach(cantiere -> {

						// Se il cantiere ha come data pianificata un valore minore o uguale ad oggi
						// allora lo chiudo
						// Non verranno chiusi cantieri pianificati nel futuro
						if (Integer.parseInt(cantiere.getData_pianificata()) <= Integer.parseInt(sOggi)) {

							cantiere.setStato("CH");
							cantiere.setFlagCloseWorksiteJob("X");

							// MODIFICO LO STATO DEL CANTIERE
							try {
								new DefaultInSCANCantieriService().withServicePath("/meworksitesV2")
										.updateCantiere(cantiere).modifyingEntity()
										.execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
												.decorate(DefaultErpHttpDestination::new));
								response.getWriter().write("Cantiere " + cantiere.getId_cantiere() + " chiuso. \n");
							} catch (ODataException oDataException) {
								sJobOutput += "Errore durante la chiusura del cantiere " + cantiere.getId_cantiere()
										+ "\n";
								log.error("ODataException in {} with message : {}", oDataException.getStackTrace(), oDataException.getMessage());
							} catch (IOException ioException) {
								log.error("IOException in {} with message : {}", ioException.getStackTrace(), ioException.getMessage());
							}

						} else {
							//Nel secondo pacchetto skip dei record con data pianificata futura
							vSkipNumber = vSkipNumber + 1; //INS. LPDS-001 Gestione a pacchetti
						}
					});

					// Start INS. LPDS-001 Gestione a pacchetti
				} else {
					count = 0;
				}
			}

			int vTopNumberS = 20;
			int countS = 1;


			while (countS > 0) {
				log.info("ENTRATO");
				//estrai cantieri sospesi e con data < di oggi
				final List<ViewWorksiteAggrWorkersHistory> listaCantieriSospesi = servizioCantieri.withServicePath("/meworksitesV2").getAllViewWorksiteAggrWorkersHistory()
						.select().skip(vSkipNumberSospesi).top(vTopNumberS).filter(ViewWorksiteAggrWorkersHistory.STATO.eq("SO"))//INS. LPDS-001 Gestione a pacchetti SKIP E TOP
						.filter(ViewWorksiteAggrWorkersHistory.DATA_PIANIFICATA.le(String.valueOf(Integer.parseInt(sOggi))))
						.filter(ViewWorksiteAggrWorkersHistory.COMPANY_CODE.eq(country))
						.execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
								.decorate(DefaultErpHttpDestination::new));

				log.info("numero oggetti: {}", listaCantieriSospesi.size());

				if (listaCantieriSospesi.size() > 0) {

					//format date minus days
					DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd");

					// Conversione della stringa in LocalDate
					LocalDate data = LocalDate.parse(sOggi, formatter);

					LocalDate dataMinusDays = data.minusDays(nDays);
					
					//finalDate
					String sDays = dataMinusDays.format(formatter);
					
					log.info("Datazzz - nDays: {}", sDays);

					//filtra listacantierisospesi per attributo sospeso user e data (sOggi - ndays))
					List<ViewWorksiteAggrWorkersHistory> filteredUserSuspension = listaCantieriSospesi.stream()
							.filter(cantiereSospeso -> cantiereSospeso.getUser_suspension())
							.filter(cantiereSospeso -> Integer.parseInt(cantiereSospeso.getData_pianificata()) <= Integer.parseInt(sDays))
							.collect(Collectors.toList());

					//filtra listacantieriNONsospesi per attributo sospeso (data già va bene da prima)
					List<ViewWorksiteAggrWorkersHistory> filteredNotUserSuspension = listaCantieriSospesi.stream()
							.filter(cantiereSospeso -> !cantiereSospeso.getUser_suspension())
							.collect(Collectors.toList());

					// retrieve id listacantieri
					List<String> idCantieriSospesiUser = filteredUserSuspension.stream().map(ViewWorksiteAggrWorkersHistory::getId_cantiere).collect(Collectors.toList());
					List<String> idCantieriSospesiNotUser = filteredNotUserSuspension.stream().map(ViewWorksiteAggrWorkersHistory::getId_cantiere).collect(Collectors.toList());
					
					log.info("id Cantieri Sospesi User: {}", idCantieriSospesiUser);
					log.info("id Cantieri Sospesi Not User: {}", idCantieriSospesiNotUser);

					List<String> combinedListIdWorksitesSuspended = new ArrayList<>(idCantieriSospesiUser);
					combinedListIdWorksitesSuspended.addAll(idCantieriSospesiNotUser);

					Optional<ExpressionFluentHelper<Cantiere>> filterWorksiteCombined = combinedListIdWorksitesSuspended.stream()
							.map(id -> Cantiere.ID_CANTIERE.eq(id))
							.reduce(ExpressionFluentHelper::or);

					ExpressionFluentHelper<Cantiere> filterSospendedWorsiteCombined = filterWorksiteCombined.isPresent() ? filterWorksiteCombined.get() : null;

					//recupero listaCantieridaAggiornare
					List<Cantiere> listaCantieriToUpdate = servizioCantieri.withServicePath("/meworksitesV2")
							.getAllCantiere()
							.select().filter(Cantiere.COMPANY_CODE.eq(country))
							.filter(filterSospendedWorsiteCombined)
							.execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
									.decorate(DefaultErpHttpDestination::new));
					
					if (listaCantieriToUpdate.size() > 0) {
					//per ogni listacantierUpdate, setta lo stato a ch e setta flagworksitejob
						listaCantieriToUpdate.forEach(cantiereToUpdate -> {
							cantiereToUpdate.setStato("CH");
							cantiereToUpdate.setFlagCloseWorksiteJob("X");
							try {
								updateWorksite(cantiereToUpdate);
								StoricoStatiCantiere transformedHistoryStateWorksite = transformHistoryStateWorksite(cantiereToUpdate, country);
								insertHistoryStateWorksite(transformedHistoryStateWorksite);
								response.getWriter().write("Cantiere " + cantiereToUpdate.getId_cantiere() + " chiuso. \n");
							} catch (ODataException oDataException) {
								sJobOutput += "Errore durante la chiusura del cantiere " + cantiereToUpdate.getId_cantiere()
										+ "\n";
								log.error("ODataException in {} with message : {}", oDataException.getStackTrace(), oDataException.getMessage());
							} catch (IOException ioException) {
								log.error("IOException in {} with message : {}", ioException.getStackTrace(), ioException.getMessage());
							}
						});
					}

					vSkipNumberSospesi = vSkipNumberSospesi + 1;

				} else {
					countS = 0;
				}
			}

			log.info("Ciclo finito");


			// Creo la stringa di update
			String jobToUpdate = "/scheduler/jobs/" + sJobID + "/schedules/" + sJobScheduleID + "/runs/" + sJobRunID;
			log.info("Start job scheduler state update");
			// Preparo il body della chiamata di aggiornamento dello stato del JOB
			JsonObject requestBodyJSON = new JsonObject();
			requestBodyJSON.addProperty("success", true);
			requestBodyJSON.addProperty("message", sJobOutput);
			StringEntity requestBodyToString = new StringEntity(requestBodyJSON.toString());
			HttpClient httpClientJob = HttpClientAccessor
					.getHttpClient(DestinationAccessor.getDestination("destinazioneJobAsync").asHttp());
			HttpPut putRequest = new HttpPut(jobToUpdate);
			putRequest.addHeader("content-type", "application/json");
			putRequest.setEntity(requestBodyToString);

			response.setStatus(202);

			// Cambio lo stato della schedulazione al termine del JOB
			HttpResponse postResponse = httpClientJob.execute(putRequest);

			// --- --- --- --- FINE GESTIONE JOB ASINCRONO

		}

		catch (Exception exception) {
			response.getWriter().write("Errore Generico chiusura cantieri");
			log.error("Exception in {} with message : {}",exception.getStackTrace(), exception.getMessage());
		}
		log.info("END - ChiusuraCantieri - doGet");
	}

	// -------------------------------------------------------------------------------------

	private String getHeaderParam(HttpServletRequest request, String valore) {
		return request.getHeader(valore);
	}

	public static StoricoStatiCantiere transformHistoryStateWorksite(Cantiere worksite, String country) throws IOException {
        StoricoStatiCantiere historyStateWorksite = new StoricoStatiCantiere();
        LocalDateTime now = LocalDateTime.now();
        historyStateWorksite.setCompany_code(country);
        historyStateWorksite.setId_cantiere(worksite.getId_cantiere());
        historyStateWorksite.setData(Utility.getDateFromLocalDateTime(now));
        historyStateWorksite.setOra(Utility.getHour());
        historyStateWorksite.setStato_cantiere("CH");
        historyStateWorksite.setUtente("system");
        if (country.equals("DD01")) {
            historyStateWorksite.setNota("Chiusura da Job Automatico");
        } else if (country.equals("BR11") || country.equals("BR15") || country.equals("MT10")) {
            historyStateWorksite.setNota("Encerramento por Job Automático");
        } else {
            historyStateWorksite.setNota("Cierre por Job Automático");
        }
        return historyStateWorksite;
    }

	public void updateWorksite(Cantiere transformedWorksite) throws ODataException {
        new DefaultInSCANCantieriService().withServicePath("/meworksitesV2").updateCantiere(transformedWorksite)
                .execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
                        .decorate(DefaultErpHttpDestination::new));
    }

	public void insertHistoryStateWorksite(StoricoStatiCantiere transformedHistoryStateWorksite) throws ODataException {
        new DefaultInSCANCantieriService().withServicePath("/meworksitesV2").createStoricoStatiCantiere(transformedHistoryStateWorksite)
                .execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
                        .decorate(DefaultErpHttpDestination::new));
    }

}
