package com.enel.ipscan;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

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

// MICROSERVIZIO DI AIDA
import vdm.namespaces.inipdaidaaccidents.HS_ACCIDENT;
import vdm.namespaces.inscancantieri.Persone;
// MICROSERVIZIO CONTRATTI
import vdm.namespaces.inscancontratti.Contratti;
// MICROSERVIZIO MOTORE CALCOLO
import vdm.namespaces.inscanmotorecalcolo.IndiceRischioInfortuni;
import vdm.services.DefaultInIPDAIDAAccidentsService;
// MICROSERVIZIO CANTIERI
import vdm.services.DefaultInSCANCantieriService;
import vdm.services.DefaultInSCANContrattiService;
import vdm.services.DefaultInSCANMotoreCalcoloService;

@WebServlet("/calcoloIndiceDiRischioInfortunio")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloIndiceDiRischioInfortunio extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private float fIndiceRischio = 0f;

    private String sJobOutput = "";

    // ----- DICHIARAZIONE DESTINATION
    /*
     * final HttpDestination companyLanguDestination = DestinationAccessor
     * .getDestination("getCompanyLangu") .asHttp();
     */

    /*
     * final HttpDestination destinazioneAida = DestinationAccessor
     * .getDestination("destinazioneAida") .asHttp()
     * .decorate(DefaultErpHttpDestination::new);
     */

    /*
     * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
     * .getDestination("destinazioneMotoreDOM") .asHttp()
     * .decorate(DefaultErpHttpDestination::new);
     */

    /*
     * final HttpDestination destinazioneJobAsync = DestinationAccessor
     * .getDestination("destinazioneJobAsync") .asHttp();
     */

    /*
     * final HttpDestination destinazioneMotore = DestinationAccessor
     * .getDestination("destinazioneMotore") .asHttp()
     * .decorate(DefaultErpHttpDestination::new);
     */

    /*
     * final HttpDestination destinazioneCantieri = DestinationAccessor
     * .getDestination("destinazioneCantieri") .asHttp()
     * .decorate(DefaultErpHttpDestination::new);
     */

    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        // Recupero i parametri di lancio del JOB
        String sJobID = this.getHeaderParam(request, "x-sap-job-id");
        String sJobScheduleID = this.getHeaderParam(request, "x-sap-job-schedule-id");
        String sJobRunID = this.getHeaderParam(request, "x-sap-job-run-id");
        String sSchedulerHost = this.getHeaderParam(request, "x-sap-scheduler-host");
        String sRunAt = this.getHeaderParam(request, "x-sap-run-at");

        // dichiarazione del servizio AIDA
        DefaultInIPDAIDAAccidentsService servizioAida = new DefaultInIPDAIDAAccidentsService();

        String anno = String.valueOf(LocalDate.now().getYear());
        String mese = String.valueOf(String.format("%02d", LocalDate.now().getMonthValue()));
        String giorno = String.valueOf(String.format("%02d", LocalDate.now().getDayOfMonth()));
        String oggi = anno + mese + giorno;

        sJobOutput = "";

        final List<Contratti> listaImpreseAttive = this.leggiTabellaContrattiDB();

        // sJobOutput += "Lista Contratti : " + listaImpreseAttive + "; ";

        try {

            // Funzione per recuperare Country e Language------
            HttpGet httpget = new HttpGet();
            // HttpClient httpClient =
            // DestSingleton.getInstance().getHttpClient("getCompanyLangu");
            // HttpClient httpClient =
            // HttpClientAccessor.getHttpClient(companyLanguDestination);
            HttpClient httpClient = HttpClientAccessor
                    .getHttpClient(DestinationAccessor.getDestination("getCompanyLangu").asHttp());
            HttpResponse httpresponse = httpClient.execute(httpget);
            HttpEntity entity = httpresponse.getEntity();
            String sStringaEntity = EntityUtils.toString(entity);
            JsonParser parser = new JsonParser();
            JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
            String country = oInfoResult.get("country").getAsString();
            // ------------------------------------------------

            // Elenco dei proposti Enel --> to do mettere quelli non null
            List<HS_ACCIDENT> listaprepostiEnel = servizioAida
                    .withServicePath("/meaccidentsV2/v2/odata/v4/CatalogAccidents/").getAllHS_ACCIDENT().select()
                    .execute(DestinationAccessor.getDestination("destinazioneAida").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneAida);

            // Elenco dei preposti Impresa --> to do mettere quelli non null
            List<HS_ACCIDENT> listaprepostiImpresa = servizioAida
                    .withServicePath("/meaccidentsV2/v2/odata/v4/CatalogAccidents/").getAllHS_ACCIDENT().select()
                    .execute(DestinationAccessor.getDestination("destinazioneAida").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneAida);

            // faccio il match tra l'Id dei contratti restituiti da Contratti in smart
            // controllo
            // e gli id presenti su HS_ACCIDENT di Aida

            Set<String> ContrattiId = listaImpreseAttive.stream().map(Contratti::getIdContratto)
                    .collect(Collectors.toSet());

            List<HS_ACCIDENT> listOutputprepostiEnel = listaprepostiEnel.stream()
                    .filter(e -> e.getIdContract() == null || e.getIdContract().length() == 0)
                    .collect(Collectors.toList());

            List<HS_ACCIDENT> listOutputprepostiImpresa = listaprepostiImpresa.stream()
                    .filter(e -> ContrattiId.contains(e.getIdContract())).collect(Collectors.toList());

            // Dinstinct dei preposti Enel
            Set<String> nameSet = new HashSet<>();
            List<HS_ACCIDENT> PrepostiEnelGrouped = listOutputprepostiEnel.stream()
                    .filter(e -> nameSet.add(e.getIdEnelWork_Preposto())).collect(Collectors.toList());

            // Dinstinct dei preposti Impresa
            Set<String> nameSet1 = new HashSet<>();
            List<HS_ACCIDENT> PrepostiImpresaGrouped = listOutputprepostiImpresa.stream()
                    .filter(e -> nameSet1.add(e.getIdContractorWork_preposto())).collect(Collectors.toList());

            // Scritture a db per i preposti enel

            for (HS_ACCIDENT PrEnelDinstinc : PrepostiEnelGrouped) {
                if (PrEnelDinstinc.getIdEnelWork_Preposto() != null) {
                    try {
                        List<HS_ACCIDENT> listaInfortuniPreposto = servizioAida
                                .withServicePath("/meaccidentsV2/v2/odata/v4/CatalogAccidents/").getAllHS_ACCIDENT()
                                .filter(HS_ACCIDENT.ID_ENEL_WORK_PREPOSTO.eq(PrEnelDinstinc.getIdEnelWork_Preposto()))
                                .select().execute(DestinationAccessor.getDestination("destinazioneAida").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .select().execute(destinazioneAida);
                        // .select().execute(new ErpConfigContext("destinazioneAida"));
                        this.writeToDb(listaInfortuniPreposto, oggi, "E");
                    } catch (ODataException erroreLettura) {
                        erroreLettura.printStackTrace();
                    }
                }
            }

            // Scrittore a db per i preposti impresa
            for (HS_ACCIDENT PrImprDinstinc : PrepostiImpresaGrouped) {
                if (PrImprDinstinc.getIdContractorWork_preposto() != null) {
                    try {
                        List<HS_ACCIDENT> listaInfortuniPreposto = servizioAida
                                .withServicePath("/meaccidentsV2/v2/odata/v4/CatalogAccidents/").getAllHS_ACCIDENT()
                                .filter(HS_ACCIDENT.ID_CONTRACTOR_WORK_PREPOSTO
                                        .eq(PrImprDinstinc.getIdContractorWork_preposto()))
                                .select().execute(DestinationAccessor.getDestination("destinazioneAida").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .select().execute(destinazioneAida);

                        this.writeToDb(listaInfortuniPreposto, oggi, "I");
                    } catch (ODataException erroreLettura) {
                        erroreLettura.printStackTrace();
                    }
                }
            }

        } catch (ODataException erroreLettura) {
            // ---
            sJobOutput += "ODataException First read with message :" + erroreLettura.getMessage();
        }

        // --- --- --- --- GESTIONE JOB ASINCRONO

        // Creo la stringa di update
        String jobToUpdate = "/scheduler/jobs/" + sJobID + "/schedules/" + sJobScheduleID + "/runs/" + sJobRunID;

        // Preparo il body della chiamata di aggiornamento dello stato del JOB
        JsonObject requestBodyJSON = new JsonObject();
        requestBodyJSON.addProperty("success", true);
        requestBodyJSON.addProperty("message", sJobOutput);
        StringEntity requestBodyToString = new StringEntity(requestBodyJSON.toString());

        // Preparo l'header della chimata di aggiornamento dello stato del JOB
        // HttpClient httpClient =
        // DestSingleton.getInstance().getHttpClient("destinazioneJobAsync");
        // HttpClient httpClient =
        // HttpClientAccessor.getHttpClient(destinazioneJobAsync);
        HttpClient httpClient = HttpClientAccessor
                .getHttpClient(DestinationAccessor.getDestination("destinazioneJobAsync").asHttp());
        HttpPut putRequest = new HttpPut(jobToUpdate);
        putRequest.addHeader("content-type", "application/json");
        putRequest.setEntity(requestBodyToString);

        response.setStatus(202);

        // Cambio lo stato della schedulazione al termine del JOB
        HttpResponse postResponse = httpClient.execute(putRequest);

        // --- --- --- --- FINE GESTIONE JOB ASINCRONO

    }

    // metodo per la scrittura sul motore

    private void writeToDb(List<HS_ACCIDENT> listaInfortuniPreposto, String oggi, String Tipo) {
        try {
            // Funzione per recuperare Country e Language------
            HttpGet httpget = new HttpGet();
            // HttpClient httpClient =
            // DestSingleton.getInstance().getHttpClient("getCompanyLangu");
            // HttpClient httpClient =
            // HttpClientAccessor.getHttpClient(companyLanguDestination);
            HttpClient httpClient = HttpClientAccessor
                    .getHttpClient(DestinationAccessor.getDestination("getCompanyLangu").asHttp());
            HttpResponse httpresponse = httpClient.execute(httpget);
            HttpEntity entity = httpresponse.getEntity();
            String sStringaEntity = EntityUtils.toString(entity);
            JsonParser parser = new JsonParser();
            JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
            String country = oInfoResult.get("country").getAsString();
            // ------------------------------------------------
            // Salvo a DB (Motore Calcolo) la riga con la sommatoria degli infortuni di
            // tutte le tipologie moltiplicata per i coefficienti correttivi

            fIndiceRischio = 0f;
            IndiceRischioInfortuni frequenzaInfortuni = new IndiceRischioInfortuni();
            String nomePrep;
            if (Tipo.equals("E")) {
                nomePrep = listaInfortuniPreposto.get(0).getIdEnelWork_Preposto();
            } else {
                // nomePrep = listaInfortuniPreposto.get(0).getIdContractorWork_preposto();
                String cfPrep = listaInfortuniPreposto.get(0).getIdContractorWork_preposto();
                nomePrep = this.associaMatricolaPreposto(cfPrep);
                // todo intervenire qui per recuperare la matricola del preposto, in caso di
                // preposto impresa e salvare quella al posto di nomePrep (che è il CF)
            }

            if (!nomePrep.contains(" ") && nomePrep != null) {
                frequenzaInfortuni.setSoggetto_controllo(nomePrep);
                frequenzaInfortuni.setData(oggi);
                frequenzaInfortuni.setCompanyCode(country);

                // per ogni record del preposto vedo quanti ne ha fatali, severi ...
                int countFAT = 0;
                int countSEV = 0;
                int countSIG = 0;
                int countMIN = 0;
                for (int i = 0; i < listaInfortuniPreposto.size(); i++) {
                    if (listaInfortuniPreposto.get(i).getAccidentSeverity() != null) {
                        switch (listaInfortuniPreposto.get(i).getAccidentSeverity()) {
                        // FATALI
                        case "FAT":
                            countFAT++;
                            break;
                        // SEVERI
                        case "SEV":
                            countSEV++;
                            break;
                        // SIGNIFICANTI
                        case "SIG":
                            countSIG++;
                            break;
                        // ORDINARI
                        case "MIN":
                            countMIN++;
                            break;
                        }
                    }
                }

                fIndiceRischio = 1 * Float.valueOf(countFAT) + 0.50f * Float.valueOf(countSEV)
                        + 0.35f * Float.valueOf(countSIG) + 0.2f * Float.valueOf(countMIN);

                frequenzaInfortuni.setIndiceDiRischio(String.valueOf(fIndiceRischio));

                try {
                    new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                            .createIndiceRischioInfortuni(frequenzaInfortuni)
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));
                } catch (ODataException erroreCreazione) {
                    try {
                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .updateIndiceRischioInfortuni(frequenzaInfortuni).modifyingEntity()
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .modifyingEntity().execute(destinazioneMotoreDOM);
                        // .modifyingEntity().execute(new ErpConfigContext("destinazioneMotore"));
                    } catch (ODataException erroreUpdate) {
                        // ---
                        sJobOutput += "ODataException First read with message :" + erroreUpdate.getMessage();
                    }
                }
                sJobOutput += "Preposto: " + nomePrep + " - Tipo " + Tipo + " - IR: " + String.valueOf(fIndiceRischio)
                        + "\n";

            }
        } catch (IOException e) {
        }
    }

    private List<Contratti> leggiTabellaContrattiDB() {

        // dichiarazione del servizio CONTRATTI
        DefaultInSCANContrattiService servizioContratti = new DefaultInSCANContrattiService();

        List<Contratti> listaContratti = new ArrayList<>();

        try {

            listaContratti = servizioContratti.withServicePath("/v1/in_SCAN_Solution_Contratti").getAllContratti()
                    .filter(Contratti.FLAG_ATTIVO.eq("X")).select().execute(DestinationAccessor
                            .getDestination("destinazioneMotore").asHttp().decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneMotore);
            // .execute(new ErpConfigContext("destinazioneContratti"));

        } catch (ODataException erroreLetturaServizio) {
            // ---
        }
        return listaContratti;
    }

    // interrogo il db di Cantieri per associare al CF del preposto impresa la
    // matricola
    private String associaMatricolaPreposto(String cfPrep) {

        // dichiarazione del servizio CANTIERI
        DefaultInSCANCantieriService servizioCantieri = new DefaultInSCANCantieriService();

        List<Persone> listaPersone = new ArrayList<>();

        sJobOutput += "CF: " + cfPrep + "; ";
        try {
            // Funzione per recuperare Country e Language------
            HttpGet httpget = new HttpGet();
            // HttpClient httpClient =
            // DestSingleton.getInstance().getHttpClient("getCompanyLangu");
            // HttpClient httpClient =
            // HttpClientAccessor.getHttpClient(companyLanguDestination);
            HttpClient httpClient = HttpClientAccessor
                    .getHttpClient(DestinationAccessor.getDestination("getCompanyLangu").asHttp());
            HttpResponse httpresponse = httpClient.execute(httpget);
            HttpEntity entity = httpresponse.getEntity();
            String sStringaEntity = EntityUtils.toString(entity);
            JsonParser parser = new JsonParser();
            JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
            String country = oInfoResult.get("country").getAsString();
            // ------------------------------------------------
            listaPersone = servizioCantieri.withServicePath("/meworksitesV2").getAllPersone().top(1)
                    .filter(Persone.CF_DIPENDENTE.eq(cfPrep)).select().filter(Persone.COMPANY_CODE.eq(country)).select()
                    .execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneCantieri);
            // .execute(new ErpConfigContext("destinazioneCantieri"));
        } catch (ODataException | IOException erroreLetturaServizio) {
            // ---
            sJobOutput += "Errore recupero persone Cantiere :" + erroreLetturaServizio.getMessage();
        }

        // sJobOutput += "Preposto trovato: " + listaPersone + "; ";

        String matricolaPrep;
        if (listaPersone.size() > 0) {
            if (listaPersone.get(0).getMatricola() != null && listaPersone.get(0).getMatricola().length() != 0) {
                matricolaPrep = listaPersone.get(0).getMatricola();
            } else {
                matricolaPrep = listaPersone.get(0).getTesserino_aziendale();
            }
        } else {
            matricolaPrep = "NN";
        }

        sJobOutput += "matricola: " + matricolaPrep + "; ";

        return matricolaPrep.toUpperCase();

    }

    // -------------------------------------------------------------------------------------

    private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }

}
