package com.enel.ipscan;

import java.io.IOException;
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

import vdm.namespaces.inscancontratti.DatiCalcControlli;
import vdm.namespaces.inscancontratti.ViewGruppoMerciPerContratto;
// MICROSERVIZIO CONTRATTI
import vdm.namespaces.inscancontratti.ViewPuntiConsuntivatiPerContratto;
// MICROSERVIZIO CRUSCOTTO CONTROLLI
import vdm.namespaces.inscancontrolli.Controllo;
// MICROSERVIZIO COEFFICIENTI CORRETTIVI
import vdm.namespaces.inscanindicerischio.Coefficienti;
import vdm.namespaces.inscanmotorecalcolo.NumeroMinimoControlliDaEseguire;
import vdm.namespaces.inscanmotorecalcolo.SafetyIndex;
import vdm.services.DefaultInSCANCantieriService;
import vdm.services.DefaultInSCANContrattiService;
import vdm.services.DefaultInSCANControlliService;
import vdm.services.DefaultInSCANIndiceRischioService;
import vdm.services.DefaultInSCANMotoreCalcoloService;

@WebServlet("/calcoloNumeroMinControlli")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloNumeroMinControlli extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private int LCiPerGM = 0; // Frequenza minima di controlli per Gruppo Merceologico
    private int LCiTotale = 0; // Frequenza minima di controlli per contratto
    private float VLCi = 0f; // Numero minimo di controlli per tutto il contratto
    private float nControlliEffettuati = 0f;
    private float nControlliDaEseguire = 0f;
    private String cqiContratto = "";
    private float fCSI = 0f; // Contractor Safety Index
    private float fVFCI = 0f; // Numero di controlli safety da effettuare

    private String sJobOutput = "";

    // ----- DICHIARAZIONE DESTINATION

    /*
     * final HttpDestination companyLanguDestination = DestinationAccessor
     * .getDestination("getCompanyLangu") .asHttp();
     */

    /*
     * final HttpDestination destinazioneControlli = DestinationAccessor
     * .getDestination("destinazioneControlli") .asHttp()
     * .decorate(DefaultErpHttpDestination::new);
     */

    /*
     * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
     * .getDestination("destinazioneMotoreDOM") .asHttp()
     * .decorate(DefaultErpHttpDestination::new);
     */

    /*
     * final HttpDestination destinazioneCoefficienti = DestinationAccessor
     * .getDestination("destinazioneCoefficienti") .asHttp()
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

        sJobOutput = "";

        // if ( request.getParameter("contractor") != "" &&
        // request.getParameter("contractor") != null ) {
        // sJobOutput = this.calcoloNumMinControlli(request.getParameter("contractor"));
        // }
        // else {
        // sJobOutput += "ERRORE CHIAMATA calcoloNumMinControlli";
        // }
        sJobOutput = this.calcoloNumMinControlli();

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
        // HttpClient httpClientJob =
        // HttpClientAccessor.getHttpClient(destinazioneJobAsync);
        HttpClient httpClientJob = HttpClientAccessor
                .getHttpClient(DestinationAccessor.getDestination("destinazioneJobAsync").asHttp());
        // HttpClient httpClient =
        // HttpClientAccessor.getHttpClient(DestinationAccessor.getDestination("destinazioneJobAsync"));
        HttpPut putRequest = new HttpPut(jobToUpdate);
        putRequest.addHeader("content-type", "application/json");
        putRequest.setEntity(requestBodyToString);

        response.setStatus(202);

        // Cambio lo stato della schedulazione al termine del JOB
        HttpResponse postResponse = httpClientJob.execute(putRequest);

        // --- --- --- --- FINE GESTIONE JOB ASINCRONO

    }

    // ----------------------------------------------------------------------------------------------------------------------------

    private String calcoloNumMinControlli() {

        String VLCiEsito = "Esecuzione terminata.";

        // ----- DICHIARAZIONE DEI SERVIZI

        DefaultInSCANContrattiService servizioContratti = new DefaultInSCANContrattiService();
        DefaultInSCANMotoreCalcoloService servizioMotoreCalcolo = new DefaultInSCANMotoreCalcoloService();
        DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();
        DefaultInSCANCantieriService servizioCantieri = new DefaultInSCANCantieriService();

        // ----- LOGICA

        final List<DatiCalcControlli> listaImpresaEsecutriceLavori = this.leggiTabellaDatiCalcControlli();

        for (DatiCalcControlli datiCalcControlli : listaImpresaEsecutriceLavori) {

            // Estraggo i punti consuntivati dell' impresa X prendendo tutti i suoi
            // contratti
            try {

                final List<ViewPuntiConsuntivatiPerContratto> listaContratti = servizioContratti
                        .withServicePath("/v1/in_SCAN_Solution_Contratti").getAllViewPuntiConsuntivatiPerContratto()
                        .filter(ViewPuntiConsuntivatiPerContratto.IMPRESA_ESECUTRICE_LAVORI
                                .eq(datiCalcControlli.getImpresa_esecutrice_lavori()))
                        .select().execute(DestinationAccessor.getDestination("destinazioneMotore").asHttp()
                                .decorate(DefaultErpHttpDestination::new));
                // .select().execute(destinazioneMotore);

                // Per ogni contratto recupero il CQI dell'impresa su quel contratto

                listaContratti.forEach(contratto -> {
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

                        // conterrà la frequenza minima di controlli per tutti i gruppi merceologici di
                        // quel contratto
                        LCiTotale = 0;
                        VLCi = 0f;
                        cqiContratto = "";
                        nControlliEffettuati = 0f;
                        nControlliDaEseguire = 0f;
                        fCSI = 0f;
                        fVFCI = 0f;

                        // Recupero il CQI per un dato contratto
                        /*
                         * final List<CqiImpresa> listaCQI = servizioMotoreCalcolo.getAllCqiImpresa()
                         * .filter(CqiImpresa.IMPRESA.eq(datiCalcControlli.getImpresa_esecutrice_lavori(
                         * ))) .filter(CqiImpresa.CONTRATTO.eq(contratto.getContratto()))
                         * .select().execute(new ErpConfigContext("destinazioneMotore"));
                         * 
                         * 
                         * if (!listaCQI.isEmpty()) {
                         * 
                         * listaCQI.forEach( cqiPerContratto -> { cqiContratto =
                         * cqiPerContratto.getCqi(); });
                         * 
                         * float cqiInt = Float.valueOf(cqiContratto) * 100;
                         * 
                         */

                        final List<Coefficienti> listaCoefficienti = this.leggiTabellaCoefficientiDB(country);

                        // Per ogni contratto recupero tutti i gruppi merci associati
                        final List<ViewGruppoMerciPerContratto> listaGM = servizioContratti
                                .withServicePath("/v1/in_SCAN_Solution_Contratti").getAllViewGruppoMerciPerContratto()
                                .filter(ViewGruppoMerciPerContratto.CONTRATTO.eq(contratto.getContratto())).select()
                                .execute(DestinationAccessor.getDestination("destinazioneMotore").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .select().execute(destinazioneMotore);

                        // Per ogni gruppo merceologico estraggo la frequenza minima dei controlli

                        double totConsuntivi = 0;

                        for (int i = 0; i < listaGM.size(); i++) {
                            if (listaGM.get(i).getGruppoMerci().equals("TL415")) {
                                totConsuntivi += Double.valueOf(listaGM.get(i).getPConsuntivati())
                                        / this.getValueFromCoeff("GM_TL415", listaCoefficienti);

                            }

                            else if (listaGM.get(i).getGruppoMerci().equals("TL806")) {
                                if (listaGM.get(i).getPrestazione().equals("T00806")) {
                                    totConsuntivi += Double.valueOf(listaGM.get(i).getVConsuntivati())
                                            / this.getValueFromCoeff("GM_T00806", listaCoefficienti);
                                } else {
                                    totConsuntivi += Double.valueOf(listaGM.get(i).getPConsuntivati())
                                            / this.getValueFromCoeff("GM_TL806", listaCoefficienti);
                                }
                            }

                            else {
                                totConsuntivi += Double.valueOf(listaGM.get(i).getPConsuntivati())
                                        / this.getValueFromCoeff("GM_OTHER", listaCoefficienti);
                            }

                        }

                        // STORY 483

                        // Calcolo il numero minimo di controlli per tutto il contratto
                        // VLCi = contratto.getSommaValoreConsuntivati().floatValue() / (LCiTotale +
                        // 0.0f);
                        // VLCi = contratto.getSommaValoreConsuntivati().floatValue() /
                        // ((float)totConsuntivi);
                        // totConsuntivi = Math.ceil(totConsuntivi);
                        VLCi = ((float) totConsuntivi);
                        // Recupero il numero di controlli autorizzati fatti a quell'impresa su quel
                        // contratto
                        final List<Controllo> listaControlli = servizioControlli.withServicePath("/mesafcontrolsV2")
                                .getAllControllo().filter(Controllo.STATO_CONTROLLO.eq("AU"))
                                .filter(Controllo.SOGGETTO_CONTROLLO
                                        .eq(datiCalcControlli.getImpresa_esecutrice_lavori()))
                                .filter(Controllo.CONTRATTO.eq(contratto.getContratto()))
                                .filter(Controllo.COMPANY_CODE.eq(country)).select()
                                .execute(DestinationAccessor.getDestination("destinazioneControlli").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .select().execute(destinazioneControlli);

                        // STORY 484

                        nControlliEffettuati = listaControlli.size();
                        // nControlliDaEseguire = VLCi - nControlliEffettuati;
                        nControlliDaEseguire = VLCi - nControlliEffettuati;
                        // Inserisco a DB il numero di controlli ancora da effettuare
                        NumeroMinimoControlliDaEseguire numeroMinimoControlli = new NumeroMinimoControlliDaEseguire();
                        numeroMinimoControlli.setSoggetto_controllo(datiCalcControlli.getImpresa_esecutrice_lavori());
                        numeroMinimoControlli.setContratto(contratto.getContratto());
                        numeroMinimoControlli.setNumeroMinimoControlli(String.valueOf(Math.ceil(VLCi)));
                        numeroMinimoControlli.setControlliDaEseguire(String.valueOf(nControlliDaEseguire));
                        numeroMinimoControlli.setCompanyCode(country);

                        // STORY 485

                        // Leggo il safety index del contractor (impresa)
                        final List<SafetyIndex> listaSafetyIndex = servizioMotoreCalcolo
                                .withServicePath("/mewskpiriskV2").getAllSafetyIndex()
                                .filter(SafetyIndex.IMPRESA.eq(datiCalcControlli.getImpresa_esecutrice_lavori()))
                                .filter(SafetyIndex.COMPANY_CODE.eq(country)).select()
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .select().execute(destinazioneMotoreDOM);
                        // .select().execute(new ErpConfigContext("destinazioneMotore"));

                        listaSafetyIndex.forEach(safetyIndexLine -> {
                            fCSI = Float.valueOf(safetyIndexLine.getSafetyIndex());
                        });

                        fVFCI = VLCi * (6 - 5 * fCSI / 100);
                        fVFCI = (float) Math.ceil(fVFCI);

                        numeroMinimoControlli.setControlliDaEseguireSafety(String.valueOf(fVFCI));

                        try {

                            new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                    .createNumeroMinimoControlliDaEseguire(numeroMinimoControlli)
                                    .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                            .decorate(DefaultErpHttpDestination::new));
                            // .execute(destinazioneMotoreDOM);
                            // new
                            // DefaultInSCANMotoreCalcoloService().createNumeroMinimoControlliDaEseguire(numeroMinimoControlli).execute(new
                            // ErpConfigContext("destinazioneMotore"));

                        } catch (ODataException erroreCreazione) {
                            try {

                                new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                        .updateNumeroMinimoControlliDaEseguire(numeroMinimoControlli).modifyingEntity()
                                        .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                                .decorate(DefaultErpHttpDestination::new));
                                // .execute(destinazioneMotoreDOM);
                                // new
                                // DefaultInSCANMotoreCalcoloService().updateNumeroMinimoControlliDaEseguire(numeroMinimoControlli).modifyingEntity().execute(new
                                // ErpConfigContext("destinazioneMotore"));

                            } catch (ODataException erroreUpdate) {
                                // --
                            }
                        }

                    } catch (ODataException | IOException erroreCQI) {
                        // "Errore estrazione CQI"
                    }
                });

            } catch (ODataException erroreOdata) {
                VLCiEsito = "Errore estrazione punti.";
            }
        }
        return VLCiEsito;
    }

    // -------------------------------------------------------------------------------------

    private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }

    // ---------------------------------------------------------------------------------------
    private List<DatiCalcControlli> leggiTabellaDatiCalcControlli() {

        DefaultInSCANContrattiService datiCalcControlli = new DefaultInSCANContrattiService();

        List<DatiCalcControlli> listaImpreseEsecutriceLavori = new ArrayList<>();

        try {
            listaImpreseEsecutriceLavori = datiCalcControlli.withServicePath("/v1/in_SCAN_Solution_Contratti")
                    .getAllDatiCalcControlli().filter(DatiCalcControlli.IMPRESA_ESECUTRICE_LAVORI.ne("")).select()
                    .execute(DestinationAccessor.getDestination("destinazioneMotore").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .select().execute(destinazioneMotore);
        } catch (ODataException erroreLetturaServizio) {
            // ----
        }

        return listaImpreseEsecutriceLavori;
    }

    // ----------------------------------------------------------------------------------
    public static double getValueFromCoeff(String idCoeff, List<Coefficienti> listaCoefficienti) {
        try {
            for (Coefficienti coeff : listaCoefficienti) {
                if (coeff.getId_Coeff().equals(idCoeff))
                    return Double.valueOf("" + coeff.getValore());
            }
        } catch (Exception e) {

        }
        return 1;
    }

    // --------------------------------------------------------------------------------------
    private List<Coefficienti> leggiTabellaCoefficientiDB(String country) {

        // Dichiarazione dei servizi
        DefaultInSCANIndiceRischioService servizioCoefficientiCorrettivi = new DefaultInSCANIndiceRischioService();

        List<Coefficienti> listaCoefficienti = new ArrayList<>();

        try {

            listaCoefficienti = servizioCoefficientiCorrettivi.withServicePath("/mesafwsfactorsV2").getAllCoefficienti()
                    .filter(Coefficienti.ID_TAB.eq("tab08")).filter(Coefficienti.COMPANY_CODE.eq(country)).select()
                    .execute(DestinationAccessor.getDestination("destinazioneCoefficienti").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .select().execute(destinazioneCoefficienti);
            // ).select().execute(new ErpConfigContext("destinazioneCoefficienti"));

        } catch (ODataException erroreLetturaServizio) {
            // ---
        }

        return listaCoefficienti;
    }
}
