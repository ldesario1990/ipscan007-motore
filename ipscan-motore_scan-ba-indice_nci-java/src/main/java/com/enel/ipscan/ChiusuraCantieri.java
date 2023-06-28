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

import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpPut;
import org.apache.http.entity.StringEntity;

import com.google.gson.JsonObject;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

// MICROSERVIZIO CANTIERI
import vdm.namespaces.inscancantieri.Cantiere;
import vdm.services.DefaultInSCANCantieriService;

@WebServlet("/chiusuraCantieri")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
@Slf4j
public class ChiusuraCantieri extends HttpServlet {

	private static final long serialVersionUID = 1L;
	private String sJobOutput = "";
	
	private int vSkipNumber = 0; // INS. LPDS-001 Gestione a pacchetti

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
		
		DefaultInSCANCantieriService servizioCantieri = new DefaultInSCANCantieriService();

		try {
			log.info("Start date creation");
			// Calcolo la data odierna
			String anno = String.valueOf(LocalDate.now().getYear());
			String mese = String.valueOf(String.format("%02d", LocalDate.now().getMonthValue()));
			String giorno = String.valueOf(String.format("%02d", LocalDate.now().getDayOfMonth() - 1));
			String sOggi = anno + mese + giorno;
			log.info("Generated today date : {}", sOggi);
			// Start INS. LPDS-001 Gestione a pacchetti
			//int vSkipNumber = 0;
			int vTopNumber = 999;
			int count = 1;
			while (count > 0) {
				// End INS. LPDS-001 Gestione a pacchetti
				log.info("Start Cantieri extraction");
				// Estraggo tutti i cantieri da chiudere
				final List<Cantiere> listaCantieri = servizioCantieri.withServicePath("/meworksitesV2").getAllCantiere()
						.select().skip(vSkipNumber).top(vTopNumber).filter(Cantiere.STATO.ne("CH")) //INS. LPDS-001 Gestione a pacchetti SKIP E TOP
						.filter(Cantiere.COMPANY_CODE.eq(country))
						.execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
								.decorate(DefaultErpHttpDestination::new));
				log.info("Cantieri to close : {}", listaCantieri.size());
				// Start INS. LPDS-001 Gestione a pacchetti
				int lengthData = listaCantieri.size();
				if ( lengthData > 0) {
                    
                    // End INS. LPDS-001 Gestione a pacchetti

					listaCantieri.forEach(cantiere -> {

						// Se il cantiere ha come data pianificata un valore minore o uguale ad oggi
						// allora lo chiudo
						// Non verranno chiusi cantieri pianificati nel futuro
						if (Integer.parseInt(cantiere.getData_pianificata()) <= Integer.parseInt(sOggi)) {

							cantiere.setStato("CH");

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
								log.error("ODataException in {} with message : {}",oDataException.getStackTrace(), oDataException.getMessage());
							} catch (IOException ioException) {
								log.error("IOException in {} with message : {}",ioException.getStackTrace(), ioException.getMessage());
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
			// End INS. LPDS-001 Gestione a pacchetti
			// --- --- --- --- GESTIONE JOB ASINCRONO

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

}
