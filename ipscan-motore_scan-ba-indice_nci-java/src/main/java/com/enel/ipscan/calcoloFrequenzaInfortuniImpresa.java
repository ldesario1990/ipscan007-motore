package com.enel.ipscan;

import java.io.IOException;
import java.math.BigDecimal;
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
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpDestination;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

// MICROSERVIZIO DI AIDA
import vdm.namespaces.inipdaidaaccidents.HS_ACCIDENT;
// MICROSERVIZIO CONTRATTI
import vdm.namespaces.inscancontratti.ViewPuntiConsuntivati;
// MICROSERVIZIO CONTROLLI
import vdm.namespaces.inscancontrolli.SoggettiControllati;
// MICROSERVIZIO MOTORE DI CALCOLO
import vdm.namespaces.inscanmotorecalcolo.FrequenzaInfortuniImpresa;
import vdm.namespaces.inscanmotorecalcolo.FrequenzaInfortuniImpresaRischioSpec;
import vdm.services.DefaultInIPDAIDAAccidentsService;
import vdm.services.DefaultInSCANContrattiService;
import vdm.services.DefaultInSCANControlliService;
import vdm.services.DefaultInSCANInfortuniService;
import vdm.services.DefaultInSCANMotoreCalcoloService;

@WebServlet("/calcoloFrequenzaInfortuniImpresa")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloFrequenzaInfortuniImpresa extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private float sommaPuntiConsuntivati = 0f;
    private int nInfortuniOP = 0;
    private int nInfortuniEL = 0;
    private int nInfortuniMR = 0;
    private int nInfortuniCA = 0;
    /*
     * private int nInfortuniUR = 0; private int nInfortuniTA = 0; private int
     * nInfortuniSC = 0; private int nInfortuniPR = 0; private int nInfortuniCG = 0;
     * private int nInfortuniAT = 0;
     */
    private String sJobOutput = "";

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

        // ----- DICHIARAZIONE DEI SERVIZI

        // Dichiarazione del servizio CONTROLLI
        DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();

        // dichiarazione del servizio CONTRATTI
        DefaultInSCANContrattiService servizioContratti = new DefaultInSCANContrattiService();

        // dichiarazione del servizio INFORTUNI
        DefaultInSCANInfortuniService servizioInfortuni = new DefaultInSCANInfortuniService();

        // dichiarazione del servizio AIDA
        DefaultInIPDAIDAAccidentsService servizioAida = new DefaultInIPDAIDAAccidentsService();

        // ----- LOGICA ESECUTIVA

        String anno = String.valueOf(LocalDate.now().getYear());
        String mese = String.valueOf(String.format("%02d", LocalDate.now().getMonthValue()));
        String giorno = String.valueOf(String.format("%02d", LocalDate.now().getDayOfMonth()));
        String oggi = anno + mese + giorno;

        try {

            /*
             * final HttpDestination destinazioneControlli = DestinationAccessor
             * .getDestination("destinazioneControlli") .asHttp()
             * .decorate(DefaultErpHttpDestination::new);
             */

            // Recupero le IMPRESE ESECUTRICI (chiamate anche soggetti controllati o
            // contractors)
            final List<SoggettiControllati> listaImprese = servizioControlli.withServicePath("/mesafcontrolsV2")
                    .getAllSoggettiControllati().filter(SoggettiControllati.SOGGETTO_CONTROLLO.ne(""))
                    .filter(SoggettiControllati.TIPO.eq("I")).select().execute(DestinationAccessor
                            .getDestination("destinazioneControlli").asHttp().decorate(DefaultErpHttpDestination::new));
            // .select().execute(destinazioneControlli);
            // .select().execute(new ErpConfigContext("destinazioneControlli"));

            // Per ogni IMRPESA
            listaImprese.forEach(impresa -> {

                // Recupero il numero degli infortuni operativi
                nInfortuniOP = 0;
                nInfortuniEL = 0;
                nInfortuniMR = 0;
                nInfortuniCA = 0;
                /*
                 * nInfortuniAT = 0; nInfortuniUR = 0; nInfortuniTA = 0; nInfortuniSC = 0;
                 * nInfortuniPR = 0; nInfortuniCG = 0;
                 */
                try {

                    /*
                     * final HttpDestination destinazioneAida = DestinationAccessor
                     * .getDestination("destinazioneAida") .asHttp()
                     * .decorate(DefaultErpHttpDestination::new);
                     */

                    final List<HS_ACCIDENT> listaInfortuni = servizioAida
                            .withServicePath("/meaccidentsV2/v2/odata/v4/CatalogAccidents/").getAllHS_ACCIDENT()
                            .filter(HS_ACCIDENT.ID_CONTRACTOR.eq(impresa.getSoggetto_controllo()))
                            .filter(HS_ACCIDENT.INCIDENT_STATUS.eq("O")).select()
                            .execute(DestinationAccessor.getDestination("destinazioneAida").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneAida);
                    // .execute(new ErpConfigContext("destinazioneAida"));

                    listaInfortuni.forEach(infortunio -> {
                        nInfortuniOP++;
                    });

                    // Itero la lista degli infortuni open per la uo
                    for (HS_ACCIDENT temp : listaInfortuni) {
                        // Recupero quelli elettrici
                        if (temp.getIncidentSubType() != null) {
                            if (temp.getIncidentSubType().equals("B010") || temp.getIncidentSubType().equals("B009")) {
                                nInfortuniEL++;
                            }
                            // TODO verificare se unificare rischio MR in un unico calcolo
                            // meccanico (comprende TERMICO)
                            if (temp.getIncidentSubType().equals("B001") || temp.getIncidentSubType().equals("B002")
                                    || temp.getIncidentSubType().equals("B003")
                                    || temp.getIncidentSubType().equals("B004")
                                    || temp.getIncidentSubType().equals("B005")
                                    || temp.getIncidentSubType().equals("B011")
                                    || temp.getIncidentSubType().equals("B012")) {
                                nInfortuniMR++;
                            }
                            // caduta dall'alto
                            if (temp.getIncidentSubType().equals("B006")) {
                                nInfortuniCA++;
                            }
                            /*
                             * // urto if (temp.getIncidentSubType().equals("B001")) { nInfortuniUR++; } //
                             * taglio if (temp.getIncidentSubType().equals("B003")) { nInfortuniTA++; } //
                             * schiacciamento(intrappolamento) if (temp.getIncidentSubType().equals("B002"))
                             * { nInfortuniSC++; } // proiezioni if
                             * (temp.getIncidentSubType().equals("B004")) { nInfortuniPR++; } // caduta
                             * grave if (temp.getIncidentSubType().equals("B005")) { nInfortuniCG++; } //
                             * azione termica if (temp.getIncidentSubType().equals("B011") ||
                             * temp.getIncidentSubType().equals("B012")) { nInfortuniAT++; }
                             */
                        }
                    }

                } catch (ODataException erroreLetturaInfortuni) {
                    sJobOutput += "Errore lettura punti infortuni \n";
                }

                // Recupero la sommatoria dei punti consuntivati dall'impresa

                sommaPuntiConsuntivati = 0f;
                try {

                    /*
                     * final HttpDestination destinazioneMotore = DestinationAccessor
                     * .getDestination("destinazioneMotore") .asHttp()
                     * .decorate(DefaultErpHttpDestination::new);
                     */

                    List<ViewPuntiConsuntivati> listaPuntiConsuntivati = servizioContratti
                            .withServicePath("/v1/in_SCAN_Solution_Contratti").getAllViewPuntiConsuntivati()
                            .filter(ViewPuntiConsuntivati.IMPRESA_ESECUTRICE_LAVORI.eq(impresa.getSoggetto_controllo()))
                            .select().execute(DestinationAccessor.getDestination("destinazioneMotore").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .select().execute(destinazioneMotore);
                    // .select().execute(new ErpConfigContext("destinazioneContratti"));
                    listaPuntiConsuntivati.forEach(riga -> {
                        sommaPuntiConsuntivati = riga.getSommaPuntiConsuntivati().floatValue();
                    });
                } catch (ODataException erroreLetturaPuntiConsuntivati) {
                    sJobOutput += "Errore lettura punti consuntivati \n";
                    sommaPuntiConsuntivati = 0;
                }

                // Calcolo il tasso di frequenza operativo degli infortuni , infortuni elettrici
                // caduta dall'alto, urto,taglio,schiacciamento,proiezioni,cadute gravi, azione
                // termica

                BigDecimal FRiOP = this.calculateFRi(sommaPuntiConsuntivati, nInfortuniOP);
                BigDecimal FRiEL = this.calculateFRi(sommaPuntiConsuntivati, nInfortuniEL);
                BigDecimal FRiCA = this.calculateFRi(sommaPuntiConsuntivati, nInfortuniCA);
                BigDecimal FRiMR = this.calculateFRi(sommaPuntiConsuntivati, nInfortuniMR);
                /*
                 * BigDecimal FRiAT = this.calculateFRi(sommaPuntiConsuntivati, nInfortuniAT);
                 * BigDecimal FRiUR = this.calculateFRi(sommaPuntiConsuntivati, nInfortuniUR);
                 * BigDecimal FRiTA = this.calculateFRi(sommaPuntiConsuntivati, nInfortuniTA);
                 * BigDecimal FRiSC = this.calculateFRi(sommaPuntiConsuntivati, nInfortuniSC);
                 * BigDecimal FRiPR = this.calculateFRi(sommaPuntiConsuntivati, nInfortuniPR);
                 * BigDecimal FRiCG = this.calculateFRi(sommaPuntiConsuntivati, nInfortuniCG);
                 */

                // Calcolo il tasso di frequenza operativo degli infortuni

                // SALVATAGGIO FRI PER IMPRESA
                // ***************************************************

                FrequenzaInfortuniImpresa frequenzaInfortuni = new FrequenzaInfortuniImpresa();

                try {
                    HttpGet httpget = new HttpGet();

                    final HttpDestination companyLanguDestination = DestinationAccessor
                            .getDestination("getCompanyLangu").asHttp();

                    // HttpClient httpClient =
                    // DestSingleton.getInstance().getHttpClient("getCompanyLangu");
                    HttpClient httpClient = HttpClientAccessor.getHttpClient(companyLanguDestination);
                    HttpResponse httpresponse = httpClient.execute(httpget);
                    HttpEntity entity = httpresponse.getEntity();

                    String sStringaEntity = EntityUtils.toString(entity);
                    // Converto in un JSON
                    JsonParser parser = new JsonParser();
                    JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
                    String country = oInfoResult.get("country").getAsString();

                    frequenzaInfortuni.setCompanyCode(country);
                    frequenzaInfortuni.setSoggetto_controllo(impresa.getSoggetto_controllo());
                    frequenzaInfortuni.setData(oggi);
                    frequenzaInfortuni.setValoreFRi(FRiOP.toString());

                    try {

                        /*
                         * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                         * .getDestination("destinazioneMotoreDOM") .asHttp()
                         * .decorate(DefaultErpHttpDestination::new);
                         */

                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .createFrequenzaInfortuniImpresa(frequenzaInfortuni)
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneMotoreDOM);
                        // .execute(new ErpConfigContext("destinazioneMotore"));
                        sJobOutput += "Inserimento OK" + frequenzaInfortuni.getSoggetto_controllo() + "\n";
                    }

                    // MODIFICA
                    catch (ODataException erroreCreazione) {
                        try {

                            /*
                             * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                             * .getDestination("destinazioneMotoreDOM") .asHttp()
                             * .decorate(DefaultErpHttpDestination::new);
                             */

                            new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                    .updateFrequenzaInfortuniImpresa(frequenzaInfortuni).modifyingEntity()
                                    .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                            .decorate(DefaultErpHttpDestination::new));
                            // .execute(destinazioneMotoreDOM);
                            // .modifyingEntity().execute(new ErpConfigContext("destinazioneMotore"));
                            sJobOutput += "Modifica OK" + frequenzaInfortuni.getSoggetto_controllo() + "\n";
                        } catch (ODataException erroreUpdate) {
                            sJobOutput += "Errore Inserimento o modifica" + frequenzaInfortuni.getSoggetto_controllo()
                                    + "\n";
                        }
                    }

                    // SALVATAGGIO FRI PER IMPRESA E ELETTRICO
                    // *************************************************************************

                    FrequenzaInfortuniImpresaRischioSpec frequenzaInfortuniEL = new FrequenzaInfortuniImpresaRischioSpec();

                    frequenzaInfortuniEL.setCompanyCode(country);
                    frequenzaInfortuniEL.setSoggetto_controllo(impresa.getSoggetto_controllo());
                    frequenzaInfortuniEL.setData(oggi);
                    frequenzaInfortuniEL.setRischioSpecifico("EL");
                    frequenzaInfortuniEL.setValoreFRi(FRiEL.toString());

                    try {
                        /*
                         * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                         * .getDestination("destinazioneMotoreDOM") .asHttp()
                         * .decorate(DefaultErpHttpDestination::new);
                         */

                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .createFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniEL)
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneMotoreDOM);
                        // .execute(new ErpConfigContext("destinazioneMotore"));
                        sJobOutput += "Inserimento EL OK: " + frequenzaInfortuniEL.getSoggetto_controllo() + "\n";
                    }

                    // MODIFICA
                    catch (ODataException erroreCreazione) {
                        try {
                            /*
                             * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                             * .getDestination("destinazioneMotoreDOM") .asHttp()
                             * .decorate(DefaultErpHttpDestination::new);
                             */

                            new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                    .updateFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniEL).modifyingEntity()
                                    .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                            .decorate(DefaultErpHttpDestination::new));
                            // .execute(destinazioneMotoreDOM);
                            // .execute(new ErpConfigContext("destinazioneMotore"));
                            sJobOutput += "Modifica EL OK: " + frequenzaInfortuniEL.getSoggetto_controllo() + "\n";
                        } catch (ODataException erroreUpdate) {
                            sJobOutput += "Errore EL Inserimento o modifica: "
                                    + frequenzaInfortuniEL.getSoggetto_controllo() + " -- " + erroreUpdate.getMessage()
                                    + "\n";
                        }
                    }

                    // SALVATAGGIO FRI PER IMPRESA E RISCHIO MECCANICO
                    // ******************************************

                    FrequenzaInfortuniImpresaRischioSpec frequenzaInfortuniMR = new FrequenzaInfortuniImpresaRischioSpec();
                    frequenzaInfortuniMR.setCompanyCode(country);
                    frequenzaInfortuniMR.setSoggetto_controllo(impresa.getSoggetto_controllo());
                    frequenzaInfortuniMR.setData(oggi);
                    frequenzaInfortuniMR.setRischioSpecifico("MR");
                    frequenzaInfortuniMR.setValoreFRi(FRiMR.toString());

                    try {

                        /*
                         * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                         * .getDestination("destinazioneMotoreDOM") .asHttp()
                         * .decorate(DefaultErpHttpDestination::new);
                         */

                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .createFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniMR)
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneMotoreDOM);

                        sJobOutput += "Inserimento MR OK: " + frequenzaInfortuniMR.getSoggetto_controllo() + "\n";
                    }

                    // MODIFICA
                    catch (ODataException erroreCreazione) {
                        try {
                            /*
                             * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                             * .getDestination("destinazioneMotoreDOM") .asHttp()
                             * .decorate(DefaultErpHttpDestination::new);
                             */

                            new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                    .updateFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniMR).modifyingEntity()
                                    .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                            .decorate(DefaultErpHttpDestination::new));
                            // .execute(destinazioneMotoreDOM);
                            // .execute(new ErpConfigContext("destinazioneMotore"));
                            sJobOutput += "Modifica MR OK: " + frequenzaInfortuniMR.getSoggetto_controllo() + "\n";
                        } catch (ODataException erroreUpdate) {
                            sJobOutput += "Errore MR Inserimento o modifica: "
                                    + frequenzaInfortuniMR.getSoggetto_controllo() + " -- " + erroreUpdate.getMessage()
                                    + "\n";
                        }
                    }

                    // SALVATAGGIO FRI PER IMPRESA E CADUTA DALL'ALTO
                    // ******************************************
                    FrequenzaInfortuniImpresaRischioSpec frequenzaInfortuniCA = new FrequenzaInfortuniImpresaRischioSpec();
                    frequenzaInfortuniCA.setCompanyCode(country);
                    frequenzaInfortuniCA.setSoggetto_controllo(impresa.getSoggetto_controllo());
                    frequenzaInfortuniCA.setData(oggi);
                    frequenzaInfortuniCA.setRischioSpecifico("HT");
                    frequenzaInfortuniCA.setValoreFRi(FRiCA.toString());

                    try {
                        /*
                         * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                         * .getDestination("destinazioneMotoreDOM") .asHttp()
                         * .decorate(DefaultErpHttpDestination::new);
                         */

                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .createFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniCA)
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneMotoreDOM);
                        // .execute(new ErpConfigContext("destinazioneMotore"));
                        sJobOutput += "Inserimento CA OK: " + frequenzaInfortuniCA.getSoggetto_controllo() + "\n";
                    }

                    // MODIFICA
                    catch (ODataException erroreCreazione) {
                        try {
                            /*
                             * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                             * .getDestination("destinazioneMotoreDOM") .asHttp()
                             * .decorate(DefaultErpHttpDestination::new);
                             */

                            new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                    .updateFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniCA).modifyingEntity()
                                    .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                            .decorate(DefaultErpHttpDestination::new));
                            // .execute(destinazioneMotoreDOM);
                            // .execute(new ErpConfigContext("destinazioneMotore"));
                            sJobOutput += "Modifica CA OK: " + frequenzaInfortuniCA.getSoggetto_controllo() + "\n";
                        } catch (ODataException erroreUpdate) {
                            sJobOutput += "Errore CA Inserimento o modifica: "
                                    + frequenzaInfortuniCA.getSoggetto_controllo() + " -- " + erroreUpdate.getMessage()
                                    + "\n";
                        }
                    }
                    /*
                     * // SALVATAGGIO FRI PER IMPRESA E AZIONE TERMICA //
                     * ******************************************
                     * 
                     * FrequenzaInfortuniImpresaRischioSpec frequenzaInfortuniAT = new
                     * FrequenzaInfortuniImpresaRischioSpec();
                     * frequenzaInfortuniAT.setSoggetto_controllo(impresa.getSoggetto_controllo());
                     * frequenzaInfortuniAT.setData(oggi);
                     * frequenzaInfortuniAT.setRischioSpecifico("MR");
                     * frequenzaInfortuniAT.setValoreFRi(FRiAT.toString());
                     * 
                     * try { new DefaultInSCANMotoreCalcoloService()
                     * .createFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniAT)
                     * .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                     * "Inserimento AT OK: " + frequenzaInfortuniAT.getSoggetto_controllo() + "\n";
                     * }
                     * 
                     * // MODIFICA catch (ODataException erroreCreazione) { try { new
                     * DefaultInSCANMotoreCalcoloService()
                     * .updateFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniAT).
                     * modifyingEntity() .execute(new ErpConfigContext("destinazioneMotore"));
                     * sJobOutput += "Modifica AT OK: " +
                     * frequenzaInfortuniAT.getSoggetto_controllo() + "\n"; } catch (ODataException
                     * erroreUpdate) { sJobOutput += "Errore AT Inserimento o modifica: " +
                     * frequenzaInfortuniAT.getSoggetto_controllo() + " -- " +
                     * erroreUpdate.getMessage() + "\n"; } }
                     * 
                     * // SALVATAGGIO FRI PER IMPRESA E URTO //
                     * ******************************************
                     * 
                     * FrequenzaInfortuniImpresaRischioSpec frequenzaInfortuniUR = new
                     * FrequenzaInfortuniImpresaRischioSpec();
                     * frequenzaInfortuniUR.setSoggetto_controllo(impresa.getSoggetto_controllo());
                     * frequenzaInfortuniUR.setData(oggi);
                     * frequenzaInfortuniUR.setRischioSpecifico("MR");
                     * frequenzaInfortuniUR.setValoreFRi(FRiUR.toString());
                     * 
                     * try { new DefaultInSCANMotoreCalcoloService()
                     * .createFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniUR)
                     * .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                     * "Inserimento UR OK: " + frequenzaInfortuniUR.getSoggetto_controllo() + "\n";
                     * }
                     * 
                     * // MODIFICA catch (ODataException erroreCreazione) { try { new
                     * DefaultInSCANMotoreCalcoloService()
                     * .updateFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniUR).
                     * modifyingEntity() .execute(new ErpConfigContext("destinazioneMotore"));
                     * sJobOutput += "Modifica UR OK: " +
                     * frequenzaInfortuniUR.getSoggetto_controllo() + "\n"; } catch (ODataException
                     * erroreUpdate) { sJobOutput += "Errore UR Inserimento o modifica: " +
                     * frequenzaInfortuniUR.getSoggetto_controllo() + " -- " +
                     * erroreUpdate.getMessage() + "\n"; } }
                     * 
                     * // SALVATAGGIO FRI PER IMPRESA E TAGLIO //
                     * ******************************************
                     * FrequenzaInfortuniImpresaRischioSpec frequenzaInfortuniTA = new
                     * FrequenzaInfortuniImpresaRischioSpec();
                     * frequenzaInfortuniTA.setSoggetto_controllo(impresa.getSoggetto_controllo());
                     * frequenzaInfortuniTA.setData(oggi);
                     * frequenzaInfortuniTA.setRischioSpecifico("MR");
                     * frequenzaInfortuniTA.setValoreFRi(FRiTA.toString()); try { new
                     * DefaultInSCANMotoreCalcoloService()
                     * .createFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniTA)
                     * .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                     * "Inserimento TA OK: " + frequenzaInfortuniTA.getSoggetto_controllo() + "\n";
                     * }
                     * 
                     * // MODIFICA catch (ODataException erroreCreazione) { try { new
                     * DefaultInSCANMotoreCalcoloService()
                     * .updateFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniTA).
                     * modifyingEntity() .execute(new ErpConfigContext("destinazioneMotore"));
                     * sJobOutput += "Modifica TA OK: " +
                     * frequenzaInfortuniTA.getSoggetto_controllo() + "\n"; } catch (ODataException
                     * erroreUpdate) { sJobOutput += "Errore TA Inserimento o modifica: " +
                     * frequenzaInfortuniTA.getSoggetto_controllo() + " -- " +
                     * erroreUpdate.getMessage() + "\n"; } }
                     * 
                     * // SALVATAGGIO FRI PER IMPRESA E SCHIACCIAMENTO(INTRAPPOLAMENTO) //
                     * ******************************************
                     * 
                     * FrequenzaInfortuniImpresaRischioSpec frequenzaInfortuniSC = new
                     * FrequenzaInfortuniImpresaRischioSpec();
                     * frequenzaInfortuniSC.setSoggetto_controllo(impresa.getSoggetto_controllo());
                     * frequenzaInfortuniSC.setData(oggi);
                     * frequenzaInfortuniSC.setRischioSpecifico("MR");
                     * frequenzaInfortuniSC.setValoreFRi(FRiSC.toString());
                     * 
                     * try { new DefaultInSCANMotoreCalcoloService()
                     * .createFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniSC)
                     * .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                     * "Inserimento SC OK: " + frequenzaInfortuniSC.getSoggetto_controllo() + "\n";
                     * }
                     * 
                     * // MODIFICA catch (ODataException erroreCreazione) { try { new
                     * DefaultInSCANMotoreCalcoloService()
                     * .updateFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniSC).
                     * modifyingEntity() .execute(new ErpConfigContext("destinazioneMotore"));
                     * sJobOutput += "Modifica SC OK: " +
                     * frequenzaInfortuniSC.getSoggetto_controllo() + "\n"; } catch (ODataException
                     * erroreUpdate) { sJobOutput += "Errore SC Inserimento o modifica: " +
                     * frequenzaInfortuniSC.getSoggetto_controllo() + " -- " +
                     * erroreUpdate.getMessage() + "\n"; } }
                     * 
                     * // SALVATAGGIO FRI PER IMPRESA E PROIEZIONI //
                     * ******************************************
                     * 
                     * FrequenzaInfortuniImpresaRischioSpec frequenzaInfortuniPR = new
                     * FrequenzaInfortuniImpresaRischioSpec();
                     * frequenzaInfortuniPR.setSoggetto_controllo(impresa.getSoggetto_controllo());
                     * frequenzaInfortuniPR.setData(oggi);
                     * frequenzaInfortuniPR.setRischioSpecifico("MR");
                     * frequenzaInfortuniPR.setValoreFRi(FRiPR.toString());
                     * 
                     * try { new DefaultInSCANMotoreCalcoloService()
                     * .createFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniPR)
                     * .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                     * "Inserimento PR OK: " + frequenzaInfortuniPR.getSoggetto_controllo() + "\n";
                     * }
                     * 
                     * // MODIFICA catch (ODataException erroreCreazione) { try { new
                     * DefaultInSCANMotoreCalcoloService()
                     * .updateFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniPR).
                     * modifyingEntity() .execute(new ErpConfigContext("destinazioneMotore"));
                     * sJobOutput += "Modifica PR OK: " +
                     * frequenzaInfortuniPR.getSoggetto_controllo() + "\n"; } catch (ODataException
                     * erroreUpdate) { sJobOutput += "Errore PR Inserimento o modifica: " +
                     * frequenzaInfortuniPR.getSoggetto_controllo() + " -- " +
                     * erroreUpdate.getMessage() + "\n"; } }
                     * 
                     * // SALVATAGGIO FRI PER IMPRESA E CADUTE GRAVI //
                     * ******************************************
                     * 
                     * FrequenzaInfortuniImpresaRischioSpec frequenzaInfortuniCG = new
                     * FrequenzaInfortuniImpresaRischioSpec();
                     * frequenzaInfortuniCG.setSoggetto_controllo(impresa.getSoggetto_controllo());
                     * frequenzaInfortuniCG.setData(oggi);
                     * frequenzaInfortuniCG.setRischioSpecifico("MR");
                     * frequenzaInfortuniCG.setValoreFRi(FRiCG.toString());
                     * 
                     * try { new DefaultInSCANMotoreCalcoloService()
                     * .createFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniCG)
                     * .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                     * "Inserimento CG OK: " + frequenzaInfortuniCG.getSoggetto_controllo() + "\n";
                     * }
                     * 
                     * // MODIFICA catch (ODataException erroreCreazione) { try { new
                     * DefaultInSCANMotoreCalcoloService()
                     * .updateFrequenzaInfortuniImpresaRischioSpec(frequenzaInfortuniCG).
                     * modifyingEntity() .execute(new ErpConfigContext("destinazioneMotore"));
                     * sJobOutput += "Modifica CG OK: " +
                     * frequenzaInfortuniCG.getSoggetto_controllo() + "\n"; } catch (ODataException
                     * erroreUpdate) { sJobOutput += "Errore CG Inserimento o modifica: " +
                     * frequenzaInfortuniCG.getSoggetto_controllo() + " -- " +
                     * erroreUpdate.getMessage() + "\n"; } }
                     */

                } catch (IOException e) {
                }

            });

        } catch (ODataException erroreUpdate) {
            sJobOutput = "Errore Lettura \n";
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
        /*
         * final HttpDestination destinazioneJobAsync = DestinationAccessor
         * .getDestination("destinazioneJobAsync") .asHttp();
         */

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

    // -------------------------------------------------------------------------------------

    private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }

    private BigDecimal round(float d, int decimalPlace) {
        BigDecimal bd = new BigDecimal(Float.toString(d));
        bd = bd.setScale(decimalPlace, BigDecimal.ROUND_HALF_UP);
        return bd;
    }

    private BigDecimal calculateFRi(float sommaPuntiConsuntivati, int nInfortuni) {
        float FRi = 0f;
        BigDecimal FRiRounded = new BigDecimal("0.0");
        if (Float.valueOf(sommaPuntiConsuntivati) > 0) {
            FRi = nInfortuni / (sommaPuntiConsuntivati + 0.000f);
            if (nInfortuni != 0) {
                FRiRounded = this.round(FRi, 5);
            }
        }
        return FRiRounded;
    }

}
