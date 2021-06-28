package com.enel.ipscan;

import java.io.IOException;
import java.math.BigDecimal;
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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

// MICROSERVIZIO DI AIDA
import vdm.namespaces.inipdaidaaccidents.HS_ACCIDENT;
// MICROSERVIZIO CONTROLLI
import vdm.namespaces.inscancontrolli.ListaUnitaOperative;
// MICROSERVIZIO COEFFICIENTI CORRETTIVI
import vdm.namespaces.inscanindicerischio.FrequenzaCalcoloCSI;
import vdm.namespaces.inscanmotorecalcolo.FrequenzaInfortuniUORischioSpec;
// MICROSERVIZIO MOTORE DI CALCOLO
import vdm.namespaces.inscanmotorecalcolo.FrequenzaInfortuniUnitaOperativa;
import vdm.namespaces.inscanmotorecalcolo.NumeroOperativiUO;
import vdm.services.DefaultInIPDAIDAAccidentsService;
import vdm.services.DefaultInSCANControlliService;
import vdm.services.DefaultInSCANIndiceRischioService;
import vdm.services.DefaultInSCANInfortuniService;
import vdm.services.DefaultInSCANMotoreCalcoloService;

@WebServlet("/calcoloFrequenzaInfortuniUO")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloFrequenzaInfortuniUO extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private float sommaOreLavorate = 0f;
    private int nInfortuniOP = 0;
    private int nInfortuniEL = 0;
    private int nInfortuniMR = 0;
    private int nInfortuniCA = 0;
    /*
     * private int nInfortuniAT = 0; private int nInfortuniUR = 0; private int
     * nInfortuniTA = 0; private int nInfortuniSC = 0; private int nInfortuniPR = 0;
     * private int nInfortuniCG = 0;
     */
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

    /*final HttpDestination destinazioneCoefficienti = DestinationAccessor.getDestination("destinazioneCoefficienti")
            .asHttp().decorate(DefaultErpHttpDestination::new);*/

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

            // Recupero le UNITA' OPERATIVE
            final List<ListaUnitaOperative> listaUnitaOperative = servizioControlli.withServicePath("/mesafcontrolsV2")
                    .getAllListaUnitaOperative().select().execute(DestinationAccessor
                            .getDestination("destinazioneControlli").asHttp().decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneControlli);
            // .execute(new ErpConfigContext("destinazioneControlli"));

            // Per ogni UNITà OPERATIVA
            listaUnitaOperative.forEach(unitaOperativa -> {

                // Recupero il numero degli infortuni operativi , elettrici e caduta dall'alto
                // urto,taglio,schiacciamento,proiezioni,cadute gravi, azione termica
                nInfortuniOP = 0;
                nInfortuniEL = 0;
                nInfortuniMR = 0;
                nInfortuniCA = 0;
                /*
                 * nInfortuniAT = 0; nInfortuniUR = 0; nInfortuniTA = 0; nInfortuniSC = 0;
                 * nInfortuniPR = 0; nInfortuniCG = 0;
                 */
                try {

                    // INFORTUNI PER UO
                    final List<HS_ACCIDENT> listaInfortuni = servizioAida
                            .withServicePath("/meaccidentsV2/v2/odata/v4/CatalogAccidents/").getAllHS_ACCIDENT()
                            .filter(HS_ACCIDENT.ORG_UNIT_CODE2.eq(unitaOperativa.getUnita_operativa()))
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
                    sJobOutput += "Errore lettura punti infortuni: " + erroreLetturaInfortuni.getMessage() + "\n";
                }

                // Recupero le ore lavorate sull'unità operativa

                sommaOreLavorate = 0f;

                try {

                    // VERSIONE DEFINITIVA, sarà implementata in seguito con una storia

                    // List<OreLavorateUO> listaOreLavorateUO = new
                    // DefaultInSCANMotoreCalcoloService().getAllOreLavorateUO()
                    // .filter(OreLavorateUO.UNITA_OPERATIVA.eq( unitaOperativa.getUnita_operativa()
                    // ))
                    // .filter(OreLavorateUO.ANNO_MESE_CARICAMENTO.eq( anno + mese ))
                    // .select().execute(new ErpConfigContext("destinazioneMotore"));

                    // listaOreLavorateUO.forEach( riga -> {
                    // sommaOreLavorate = Float.valueOf(riga.getOreLavorate());
                    // });

                    // STORY 1014 --> utilizzo temporaneo della "consistenza degli operativi" al
                    // posto delle "ore lavorate per UO"

                    // Recupero il numero di operativi di quella UO
                    List<NumeroOperativiUO> listaNumeroOperativiUO = new DefaultInSCANMotoreCalcoloService()
                            .withServicePath("/mewskpiriskV2").getAllNumeroOperativiUO()
                            .filter(NumeroOperativiUO.UNITA_OPERATIVA.eq(unitaOperativa.getUnita_operativa())).select()
                            .filter(NumeroOperativiUO.COMPANY_CODE.eq(country)).select()
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));

                    // calcolo la consistenza - numero operativi * ore al giorno * 20 giorni
                    // lavorativi
                    listaNumeroOperativiUO.forEach(riga -> {
                        // sommaOreLavorate = Float.valueOf(riga.getNumeroOperai()) * 8 * 20;
                        sommaOreLavorate = Float.valueOf(riga.getNumeroOperai()) * 8 * 20 * this.calcoloProfondita(); // qui

                    });

                } catch (ODataException erroreLetturaOre) {
                    sJobOutput += "Errore lettura ore lavorate: " + erroreLetturaOre.getMessage() + "\n";
                    sommaOreLavorate = 0;
                }

                // Calcolo il tasso di frequenza operativo degli infortuni , infortuni elettrici
                // caduta dall'alto, urto,taglio,schiacciamento,proiezioni,cadute gravi, azione
                // termica
                // e caduta dall'alto

                BigDecimal FRiOP = this.calculateFRi(sommaOreLavorate, nInfortuniOP);
                BigDecimal FRiEL = this.calculateFRi(sommaOreLavorate, nInfortuniEL);
                BigDecimal FRiMR = this.calculateFRi(sommaOreLavorate, nInfortuniMR);
                BigDecimal FRiCA = this.calculateFRi(sommaOreLavorate, nInfortuniCA);
                /*
                 * BigDecimal FRiAT = this.calculateFRi(sommaOreLavorate, nInfortuniAT);
                 * BigDecimal FRiUR = this.calculateFRi(sommaOreLavorate, nInfortuniUR);
                 * BigDecimal FRiTA = this.calculateFRi(sommaOreLavorate, nInfortuniTA);
                 * BigDecimal FRiSC = this.calculateFRi(sommaOreLavorate, nInfortuniSC);
                 * BigDecimal FRiPR = this.calculateFRi(sommaOreLavorate, nInfortuniPR);
                 * BigDecimal FRiCG = this.calculateFRi(sommaOreLavorate, nInfortuniCG);
                 */

                // SALVATAGGIO FRI PER UO
                // **********************************************************************************************

                FrequenzaInfortuniUnitaOperativa frequenzaInfortuni = new FrequenzaInfortuniUnitaOperativa();
                frequenzaInfortuni.setCompanyCode(country);
                frequenzaInfortuni.setUnitaOperativa(unitaOperativa.getUnita_operativa());
                frequenzaInfortuni.setData(oggi);
                frequenzaInfortuni.setValoreFRi(FRiOP.toString());

                try {
                    new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                            .createFrequenzaInfortuniUnitaOperativa(frequenzaInfortuni)
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));
                    sJobOutput += "Inserimento OK: " + frequenzaInfortuni.getUnitaOperativa() + "\n";
                }

                // MODIFICA
                catch (ODataException erroreCreazione) {
                    try {
                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .updateFrequenzaInfortuniUnitaOperativa(frequenzaInfortuni).modifyingEntity()
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneMotoreDOM);
                        // .execute(new ErpConfigContext("destinazioneMotore"));
                        sJobOutput += "Modifica OK: " + frequenzaInfortuni.getUnitaOperativa() + "\n";
                    } catch (ODataException erroreUpdate) {
                        sJobOutput += "Errore Inserimento o modifica: " + frequenzaInfortuni.getUnitaOperativa()
                                + " -- " + erroreUpdate.getMessage() + "\n";
                    }
                }

                // SALVATAGGIO FRI PER UO E ELETTRICO
                // *************************************************************************

                FrequenzaInfortuniUORischioSpec frequenzaInfortuniEL = new FrequenzaInfortuniUORischioSpec();
                frequenzaInfortuniEL.setCompanyCode(country);
                frequenzaInfortuniEL.setUnitaOperativa(unitaOperativa.getUnita_operativa());
                frequenzaInfortuniEL.setData(oggi);
                frequenzaInfortuniEL.setRischioSpecifico("EL");
                frequenzaInfortuniEL.setValoreFRi(FRiEL.toString());

                try {
                    new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                            .createFrequenzaInfortuniUORischioSpec(frequenzaInfortuniEL)
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));
                    sJobOutput += "Inserimento EL OK: " + frequenzaInfortuniEL.getUnitaOperativa() + "\n";
                }

                // MODIFICA
                catch (ODataException erroreCreazione) {
                    try {
                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .updateFrequenzaInfortuniUORischioSpec(frequenzaInfortuniEL).modifyingEntity()
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneMotoreDOM);
                        // .execute(new ErpConfigContext("destinazioneMotore"));
                        sJobOutput += "Modifica EL OK: " + frequenzaInfortuniEL.getUnitaOperativa() + "\n";
                    } catch (ODataException erroreUpdate) {
                        sJobOutput += "Errore EL Inserimento o modifica: " + frequenzaInfortuniEL.getUnitaOperativa()
                                + " -- " + erroreUpdate.getMessage() + "\n";
                    }
                }

                // SALVATAGGIO FRI PER UO E RISCHIO MECCANICO
                // ******************************************
                FrequenzaInfortuniUORischioSpec frequenzaInfortuniMR = new FrequenzaInfortuniUORischioSpec();
                frequenzaInfortuniMR.setCompanyCode(country);
                frequenzaInfortuniMR.setUnitaOperativa(unitaOperativa.getUnita_operativa());
                frequenzaInfortuniMR.setData(oggi);
                frequenzaInfortuniMR.setRischioSpecifico("MR");
                frequenzaInfortuniMR.setValoreFRi(FRiMR.toString());
                try {
                    new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                            .createFrequenzaInfortuniUORischioSpec(frequenzaInfortuniMR)
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));
                    sJobOutput += "Inserimento MR OK: " + frequenzaInfortuniMR.getUnitaOperativa() + "\n";
                }
                // MODIFICA
                catch (ODataException erroreCreazione) {
                    try {
                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .updateFrequenzaInfortuniUORischioSpec(frequenzaInfortuniMR).modifyingEntity()
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneMotoreDOM);
                        // .execute(new ErpConfigContext("destinazioneMotore"));
                        sJobOutput += "Modifica MR OK: " + frequenzaInfortuniMR.getUnitaOperativa() + "\n";
                    } catch (ODataException erroreUpdate) {
                        sJobOutput += "Errore MR Inserimento o modifica: " + frequenzaInfortuniMR.getUnitaOperativa()
                                + " -- " + erroreUpdate.getMessage() + "\n";
                    }
                }

                // SALVATAGGIO FRI PER UO E CADUTA DALL'ALTO
                // ******************************************

                FrequenzaInfortuniUORischioSpec frequenzaInfortuniCA = new FrequenzaInfortuniUORischioSpec();
                frequenzaInfortuniCA.setCompanyCode(country);
                frequenzaInfortuniCA.setUnitaOperativa(unitaOperativa.getUnita_operativa());
                frequenzaInfortuniCA.setData(oggi);
                frequenzaInfortuniCA.setRischioSpecifico("HT");
                frequenzaInfortuniCA.setValoreFRi(FRiCA.toString());

                try {
                    new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                            .createFrequenzaInfortuniUORischioSpec(frequenzaInfortuniCA)
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));
                    sJobOutput += "Inserimento CA OK: " + frequenzaInfortuniCA.getUnitaOperativa() + "\n";
                }

                // MODIFICA
                catch (ODataException erroreCreazione) {
                    try {
                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .updateFrequenzaInfortuniUORischioSpec(frequenzaInfortuniCA).modifyingEntity()
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneMotoreDOM);
                        // .execute(new ErpConfigContext("destinazioneMotore"));
                        sJobOutput += "Modifica CA OK: " + frequenzaInfortuniCA.getUnitaOperativa() + "\n";
                    } catch (ODataException erroreUpdate) {
                        sJobOutput += "Errore CA Inserimento o modifica: " + frequenzaInfortuniCA.getUnitaOperativa()
                                + " -- " + erroreUpdate.getMessage() + "\n";
                    }
                }

                /*
                 * // SALVATAGGIO FRI PER UO E AZIONE TERMICA //
                 * ****************************************** FrequenzaInfortuniUORischioSpec
                 * frequenzaInfortuniAT = new FrequenzaInfortuniUORischioSpec();
                 * frequenzaInfortuniAT.setUnitaOperativa(unitaOperativa.getUnita_operativa());
                 * frequenzaInfortuniAT.setData(oggi);
                 * frequenzaInfortuniAT.setRischioSpecifico("MR");
                 * frequenzaInfortuniAT.setValoreFRi(FRiAT.toString()); try { new
                 * DefaultInSCANMotoreCalcoloService().createFrequenzaInfortuniUORischioSpec(
                 * frequenzaInfortuniAT) .execute(new ErpConfigContext("destinazioneMotore"));
                 * sJobOutput += "Inserimento AT OK: " +
                 * frequenzaInfortuniAT.getUnitaOperativa() + "\n"; } // MODIFICA catch
                 * (ODataException erroreCreazione) { try { new
                 * DefaultInSCANMotoreCalcoloService()
                 * .updateFrequenzaInfortuniUORischioSpec(frequenzaInfortuniAT).modifyingEntity(
                 * ) .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                 * "Modifica AT OK: " + frequenzaInfortuniAT.getUnitaOperativa() + "\n"; } catch
                 * (ODataException erroreUpdate) { sJobOutput +=
                 * "Errore AT Inserimento o modifica: " +
                 * frequenzaInfortuniAT.getUnitaOperativa() + " -- " + erroreUpdate.getMessage()
                 * + "\n"; } }
                 * 
                 * // SALVATAGGIO FRI PER UO E URTO //
                 * ******************************************
                 * 
                 * FrequenzaInfortuniUORischioSpec frequenzaInfortuniUR = new
                 * FrequenzaInfortuniUORischioSpec();
                 * frequenzaInfortuniUR.setUnitaOperativa(unitaOperativa.getUnita_operativa());
                 * frequenzaInfortuniUR.setData(oggi);
                 * frequenzaInfortuniUR.setRischioSpecifico("MR");
                 * frequenzaInfortuniUR.setValoreFRi(FRiUR.toString()); try { new
                 * DefaultInSCANMotoreCalcoloService().createFrequenzaInfortuniUORischioSpec(
                 * frequenzaInfortuniUR) .execute(new ErpConfigContext("destinazioneMotore"));
                 * sJobOutput += "Inserimento UR OK: " +
                 * frequenzaInfortuniUR.getUnitaOperativa() + "\n"; } // MODIFICA catch
                 * (ODataException erroreCreazione) { try { new
                 * DefaultInSCANMotoreCalcoloService()
                 * .updateFrequenzaInfortuniUORischioSpec(frequenzaInfortuniUR).modifyingEntity(
                 * ) .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                 * "Modifica UR OK: " + frequenzaInfortuniUR.getUnitaOperativa() + "\n"; } catch
                 * (ODataException erroreUpdate) { sJobOutput +=
                 * "Errore UR Inserimento o modifica: " +
                 * frequenzaInfortuniUR.getUnitaOperativa() + " -- " + erroreUpdate.getMessage()
                 * + "\n"; } }
                 * 
                 * // SALVATAGGIO FRI PER UO E TAGLIO //
                 * ****************************************** FrequenzaInfortuniUORischioSpec
                 * frequenzaInfortuniTA = new FrequenzaInfortuniUORischioSpec();
                 * frequenzaInfortuniTA.setUnitaOperativa(unitaOperativa.getUnita_operativa());
                 * frequenzaInfortuniTA.setData(oggi);
                 * frequenzaInfortuniTA.setRischioSpecifico("MR");
                 * frequenzaInfortuniTA.setValoreFRi(FRiTA.toString()); try { new
                 * DefaultInSCANMotoreCalcoloService().createFrequenzaInfortuniUORischioSpec(
                 * frequenzaInfortuniTA) .execute(new ErpConfigContext("destinazioneMotore"));
                 * sJobOutput += "Inserimento TA OK: " +
                 * frequenzaInfortuniTA.getUnitaOperativa() + "\n"; } // MODIFICA catch
                 * (ODataException erroreCreazione) { try { new
                 * DefaultInSCANMotoreCalcoloService()
                 * .updateFrequenzaInfortuniUORischioSpec(frequenzaInfortuniTA).modifyingEntity(
                 * ) .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                 * "Modifica TA OK: " + frequenzaInfortuniTA.getUnitaOperativa() + "\n"; } catch
                 * (ODataException erroreUpdate) { sJobOutput +=
                 * "Errore TA Inserimento o modifica: " +
                 * frequenzaInfortuniTA.getUnitaOperativa() + " -- " + erroreUpdate.getMessage()
                 * + "\n"; } }
                 * 
                 * // SALVATAGGIO FRI PER UO E SCHIACCIAMENTO //
                 * ****************************************** FrequenzaInfortuniUORischioSpec
                 * frequenzaInfortuniSC = new FrequenzaInfortuniUORischioSpec();
                 * frequenzaInfortuniSC.setUnitaOperativa(unitaOperativa.getUnita_operativa());
                 * frequenzaInfortuniSC.setData(oggi);
                 * frequenzaInfortuniSC.setRischioSpecifico("MR");
                 * frequenzaInfortuniSC.setValoreFRi(FRiSC.toString()); try { new
                 * DefaultInSCANMotoreCalcoloService().createFrequenzaInfortuniUORischioSpec(
                 * frequenzaInfortuniSC) .execute(new ErpConfigContext("destinazioneMotore"));
                 * sJobOutput += "Inserimento SC OK: " +
                 * frequenzaInfortuniSC.getUnitaOperativa() + "\n"; } // MODIFICA catch
                 * (ODataException erroreCreazione) { try { new
                 * DefaultInSCANMotoreCalcoloService()
                 * .updateFrequenzaInfortuniUORischioSpec(frequenzaInfortuniSC).modifyingEntity(
                 * ) .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                 * "Modifica SC OK: " + frequenzaInfortuniSC.getUnitaOperativa() + "\n"; } catch
                 * (ODataException erroreUpdate) { sJobOutput +=
                 * "Errore SC Inserimento o modifica: " +
                 * frequenzaInfortuniSC.getUnitaOperativa() + " -- " + erroreUpdate.getMessage()
                 * + "\n"; } } // SALVATAGGIO FRI PER UO E PROIEZIONI //
                 * ****************************************** FrequenzaInfortuniUORischioSpec
                 * frequenzaInfortuniPR = new FrequenzaInfortuniUORischioSpec();
                 * frequenzaInfortuniPR.setUnitaOperativa(unitaOperativa.getUnita_operativa());
                 * frequenzaInfortuniPR.setData(oggi);
                 * frequenzaInfortuniPR.setRischioSpecifico("MR");
                 * frequenzaInfortuniPR.setValoreFRi(FRiPR.toString()); try { new
                 * DefaultInSCANMotoreCalcoloService().createFrequenzaInfortuniUORischioSpec(
                 * frequenzaInfortuniPR) .execute(new ErpConfigContext("destinazioneMotore"));
                 * sJobOutput += "Inserimento PR OK: " +
                 * frequenzaInfortuniPR.getUnitaOperativa() + "\n"; } // MODIFICA catch
                 * (ODataException erroreCreazione) { try { new
                 * DefaultInSCANMotoreCalcoloService()
                 * .updateFrequenzaInfortuniUORischioSpec(frequenzaInfortuniPR).modifyingEntity(
                 * ) .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                 * "Modifica PR OK: " + frequenzaInfortuniPR.getUnitaOperativa() + "\n"; } catch
                 * (ODataException erroreUpdate) { sJobOutput +=
                 * "Errore PR Inserimento o modifica: " +
                 * frequenzaInfortuniPR.getUnitaOperativa() + " -- " + erroreUpdate.getMessage()
                 * + "\n"; } } // SALVATAGGIO FRI PER UO E CADUTE GRAVI //
                 * ****************************************** FrequenzaInfortuniUORischioSpec
                 * frequenzaInfortuniCG = new FrequenzaInfortuniUORischioSpec();
                 * frequenzaInfortuniCG.setUnitaOperativa(unitaOperativa.getUnita_operativa());
                 * frequenzaInfortuniCG.setData(oggi);
                 * frequenzaInfortuniCG.setRischioSpecifico("MR");
                 * frequenzaInfortuniCG.setValoreFRi(FRiCG.toString()); try { new
                 * DefaultInSCANMotoreCalcoloService().createFrequenzaInfortuniUORischioSpec(
                 * frequenzaInfortuniCG) .execute(new ErpConfigContext("destinazioneMotore"));
                 * sJobOutput += "Inserimento CG OK: " +
                 * frequenzaInfortuniCG.getUnitaOperativa() + "\n"; } // MODIFICA catch
                 * (ODataException erroreCreazione) { try { new
                 * DefaultInSCANMotoreCalcoloService()
                 * .updateFrequenzaInfortuniUORischioSpec(frequenzaInfortuniCG).modifyingEntity(
                 * ) .execute(new ErpConfigContext("destinazioneMotore")); sJobOutput +=
                 * "Modifica CG OK: " + frequenzaInfortuniCG.getUnitaOperativa() + "\n"; } catch
                 * (ODataException erroreUpdate) { sJobOutput +=
                 * "Errore CG Inserimento o modifica: " +
                 * frequenzaInfortuniCG.getUnitaOperativa() + " -- " + erroreUpdate.getMessage()
                 * + "\n"; } }
                 */

            });

        } catch (ODataException erroreUpdate) {
            sJobOutput = erroreUpdate.getMessage() + "\n";
        }

        // NUMERO INFORTUNI solo per Test - DA CANCELLARE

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

    // -------------------------------------------------------------------------------------

    private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }

    private BigDecimal round(float d, int decimalPlace) {
        BigDecimal bd = new BigDecimal(Float.toString(d));
        bd = bd.setScale(decimalPlace, BigDecimal.ROUND_HALF_UP);
        return bd;
    }

    private BigDecimal calculateFRi(float sommaOreLavorate, int nInfortuni) {
        float FRi = 0f;
        BigDecimal FRiRounded = new BigDecimal("0.0");
        if (Float.valueOf(sommaOreLavorate) > 0) {
            FRi = nInfortuni / (sommaOreLavorate + 0.000f);
            if (nInfortuni != 0) {
                FRiRounded = this.round(FRi, 5);
            }
        }
        return FRiRounded;
    }

    private int calcoloProfondita() {

        List<FrequenzaCalcoloCSI> listaFrequenzaCalcoloCSI = new ArrayList<>();

        try {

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

                listaFrequenzaCalcoloCSI = new DefaultInSCANIndiceRischioService().withServicePath("/mesafwsfactorsV2")
                        .getAllFrequenzaCalcoloCSI().filter(FrequenzaCalcoloCSI.ID_FREQUENZA.eq("inRis")).select()
                        .filter(FrequenzaCalcoloCSI.COMPANY_CODE.eq(country)).select()
                        .execute(DestinationAccessor.getDestination("destinazioneCoefficienti").asHttp()
                                .decorate(DefaultErpHttpDestination::new));
                // .execute(destinazioneCoefficienti);
                // .execute(new ErpConfigContext("destinazioneCoefficienti"));

            } catch (IOException e) {
            }
        }

        catch (ODataException erroreLetturaServizio) {
            erroreLetturaServizio.printStackTrace();
        }

        int calcoloProfondita = 1;
        String sDataInizio = "";
        String sDataFine = "";

        // if (listaFrequenzaCalcoloCSI.size() > 0) {
        for (FrequenzaCalcoloCSI frequenzaCalcoloCSI : listaFrequenzaCalcoloCSI) {

            // E' stato selezionato come range un numero di N mesi
            if (frequenzaCalcoloCSI.getSelezionato().equals("N")) {

                calcoloProfondita = frequenzaCalcoloCSI.getNumeroMesi();

            }

            // E' stato selezionato come range una "data inizio" - "data fine"
            else {

                sDataInizio = frequenzaCalcoloCSI.getDataDa();
                sDataFine = frequenzaCalcoloCSI.getDataA();

                int sDataStart = Integer.parseInt(sDataInizio);
                int yearInizio = sDataStart / 10000;
                int monthInizio = (sDataStart % 10000) / 100;

                int sDataEnd = Integer.parseInt(sDataFine);
                int yearFine = sDataEnd / 10000;
                int monthFine = (sDataEnd % 10000) / 100;

                calcoloProfondita = ((yearFine - yearInizio) * 12) + monthFine - monthInizio;

                if (calcoloProfondita == 0) {
                    calcoloProfondita = 1;
                }

            }
        }
        return calcoloProfondita;

    }

}
