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

// MICROSERVIZIO CONTROLLI
import vdm.namespaces.inscancontrolli.Controllo;
import vdm.namespaces.inscancontrolli.ListaUnitaOperative;
import vdm.namespaces.inscancontrolli.Posizione_Template;
import vdm.namespaces.inscancontrolli.Testata_Template;
// MICROSERVIZIO DI SALVATAGGIO MOTORE DI CALCOLO - INDICI
import vdm.namespaces.inscanmotorecalcolo.NonConformitaUnitaOperativa;
import vdm.services.DefaultInSCANControlliService;
import vdm.services.DefaultInSCANMotoreCalcoloService;

@WebServlet("/calcoloNCIUOR")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloNCIUOR extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private float sommaG = 0f, sommaGG = 0f, sommaGR = 0f, totaleIrregolarita = 0f;
    // private int totaleRisposteEL = 0, totaleRisposteHT = 0, totaleRisposteUTS =
    // 0, totaleRisposte = 0;
    private int totaleRisposteEL = 0, totaleRisposteHT = 0, totaleRisposteMR = 0, totaleRisposte = 0;
    // private int totaleIrregolaritaEL = 0, totaleIrregolaritaHT = 0,
    // totaleIrregolaritaUTS = 0;
    private int totaleIrregolaritaEL = 0, totaleIrregolaritaHT = 0, totaleIrregolaritaMR = 0;
    private int totaleIrregolaritaTEMP = 0;
    // private float nciUOR = 0f, nciEL = 0f, nciHT = 0f, nciUTS = 0f;
    private float nciUOR = 0f, nciEL = 0f, nciHT = 0f, nciMR = 0f;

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
     * final HttpDestination destinazioneJobAsync = DestinationAccessor
     * .getDestination("destinazioneJobAsync") .asHttp();
     */

    /*
     * final HttpDestination destinazioneMotore = DestinationAccessor
     * .getDestination("destinazioneMotore") .asHttp()
     * .decorate(DefaultErpHttpDestination::new);
     */

    // ----- MAIN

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

        List<String> aRischiSpeicfici = new ArrayList<>();
        aRischiSpeicfici.add("EL");
        aRischiSpeicfici.add("HT");
        // aRischiSpeicfici.add("UTS");
        aRischiSpeicfici.add("MR");
        aRischiSpeicfici.add("TOTAL");

        sJobOutput = "";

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

            // Dichiarazione del servizio CONTROLLI

            DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();

            // Recupero tutte le unità operative che hanno controlli

            final List<ListaUnitaOperative> listaUnitaOperative = servizioControlli.withServicePath("/mesafcontrolsV2")
                    .getAllListaUnitaOperative().select().execute(DestinationAccessor
                            .getDestination("destinazioneControlli").asHttp().decorate(DefaultErpHttpDestination::new));
            // .select().execute(destinazioneControlli);
            // .select().execute(new ErpConfigContext("destinazioneControlli"));

            // Per ogni unità operativa leggo i controlli autorizzati ENEL

            for (int UOIndex = 0; UOIndex < listaUnitaOperative.size(); UOIndex++) {

                // Reset dei sommatori
                sommaG = 0f;
                sommaGG = 0f;
                sommaGR = 0f;
                totaleRisposte = 0;
                // totaleRisposteEL = 0; totaleRisposteHT = 0; totaleRisposteUTS = 0;
                totaleRisposteEL = 0;
                totaleRisposteHT = 0;
                totaleRisposteMR = 0;
                // totaleIrregolaritaEL = 0; totaleIrregolaritaHT = 0; totaleIrregolaritaUTS =
                // 0;
                totaleIrregolaritaEL = 0;
                totaleIrregolaritaHT = 0;
                totaleIrregolaritaMR = 0;

                try {

                    final List<Controllo> listaControlli = servizioControlli.withServicePath("/mesafcontrolsV2")
                            .getAllControllo().select().filter(Controllo.STATO_CONTROLLO.eq("AU"))
                            .filter(Controllo.TIPO.eq("E"))
                            .filter(Controllo.UNITA_OPERATIVA.eq(listaUnitaOperative.get(UOIndex).getUnita_operativa()))
                            .filter(Controllo.COMPANY_CODE.eq(country))
                            .execute(DestinationAccessor.getDestination("destinazioneControlli").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneControlli);
                    // .execute(new ErpConfigContext("destinazioneControlli"));

                    // Per ogni controllo leggo l'associazione TESTATA_TEMPLATE che conserva il
                    // numero di non conformità
                    // e considero solo le testate checklist che riportano il flag di "utile ai fini
                    // del calcolo" ereditato dai template checklist

                    listaControlli.forEach(controllo -> {

                        try {

                            final List<Testata_Template> listaTestataTemplate = servizioControlli
                                    .withServicePath("/mesafcontrolsV2").getAllTestata_Template().select()
                                    .filter(Testata_Template.ID_CONTROLLO.eq(controllo.getId_controllo()))
                                    .filter(Testata_Template.CALCOLO_NC.eq("Y"))
                                    .filter(Testata_Template.COMPANY_CODE.eq(country))
                                    .execute(DestinationAccessor.getDestination("destinazioneControlli").asHttp()
                                            .decorate(DefaultErpHttpDestination::new));
                            // .execute(destinazioneControlli);
                            // .execute(new ErpConfigContext("destinazioneControlli"));

                            // Per ogni TESTATA_TEMPLATE SOMMO LE IRREGOLARITA'

                            listaTestataTemplate.forEach(testataTemplate -> {

                                sommaG += testataTemplate.getNum_G();
                                sommaGG += testataTemplate.getNum_GG();
                                sommaGR += testataTemplate.getNum_GR();

                                // SOMMO LE IRREGOLARITA' PER TUTTI I RISCHI

                                try {
                                    final List<Posizione_Template> listaRisposteTOT = servizioControlli
                                            .withServicePath("/mesafcontrolsV2").getAllPosizione_Template().select()
                                            .filter(Posizione_Template.ID_CONTROLLO.eq(controllo.getId_controllo()))
                                            .filter(Posizione_Template.ID_TEMPLATE.eq(testataTemplate.getIdTemplate()))
                                            .filter(Posizione_Template.RISPOSTA.ne("na"))
                                            .filter(Posizione_Template.COMPANY_CODE.eq(country))
                                            .execute(DestinationAccessor.getDestination("destinazioneControlli")
                                                    .asHttp().decorate(DefaultErpHttpDestination::new));
                                    // .execute(destinazioneControlli);
                                    // .execute(new ErpConfigContext("destinazioneControlli"));

                                    totaleRisposte += listaRisposteTOT.size();
                                } catch (ODataException erroreOdata) {
                                    erroreOdata.printStackTrace();
                                }

                                // SOMMO LE IRREGOLARITA' PER OGNI RISCHIO SPECIFICO

                                aRischiSpeicfici.forEach(rischioSpecifico -> {

                                    // Recupero il numero di domande per ogni checklist su rischio specifico (sia G,
                                    // GG e GR)

                                    try {

                                        final List<Posizione_Template> listaRisposte = servizioControlli
                                                .withServicePath("/mesafcontrolsV2").getAllPosizione_Template().select()
                                                .filter(Posizione_Template.ID_CONTROLLO.eq(controllo.getId_controllo()))
                                                .filter(Posizione_Template.ID_TEMPLATE
                                                        .eq(testataTemplate.getIdTemplate()))
                                                .filter(Posizione_Template.RISPOSTA.ne("na"))
                                                .filter(Posizione_Template.TIPO_RISCHIO.eq(rischioSpecifico))
                                                .filter(Posizione_Template.COMPANY_CODE.eq(country))
                                                .execute(DestinationAccessor.getDestination("destinazioneControlli")
                                                        .asHttp().decorate(DefaultErpHttpDestination::new));
                                        // .execute(destinazioneControlli);
                                        // .execute(new ErpConfigContext("destinazioneControlli"));

                                        // Sommo le irregolarità (somma parziale, viene poi spostata nel sommatore per
                                        // rischio specifico)

                                        totaleIrregolaritaTEMP = 0;
                                        listaRisposte.forEach(risposta -> {
                                            if (risposta.getRisposta().equals("no")) {
                                                totaleIrregolaritaTEMP++;
                                            }
                                        });

                                        // SOMMO TUTTE LE RISPOSTE PER RISCHIO SPECIFICO (sia ok che ko) e SALVO LA
                                        // SOMMA IRREGOLARITA'

                                        if (rischioSpecifico.equals("EL")) {
                                            totaleRisposteEL += listaRisposte.size();
                                            totaleIrregolaritaEL += totaleIrregolaritaTEMP;
                                        } else if (rischioSpecifico.equals("HT")) {
                                            totaleRisposteHT += listaRisposte.size();
                                            totaleIrregolaritaHT += totaleIrregolaritaTEMP;
                                        }
                                        // else if ( rischioSpecifico.equals("UTS") ) {
                                        else if (rischioSpecifico.equals("MR")) {
                                            // totaleRisposteUTS += listaRisposte.size();
                                            totaleRisposteMR += listaRisposte.size();
                                            // totaleIrregolaritaUTS += totaleIrregolaritaTEMP;
                                            totaleIrregolaritaMR += totaleIrregolaritaTEMP;
                                        }

                                    } catch (Exception e) {
                                    }
                                });

                            });
                        } catch (Exception e) {
                        }
                    });

                } catch (Exception e) {

                }

                // Inizializzo le variabili
                // totaleIrregolarita = 0f; nciUOR = 0f; nciEL = 0f; nciHT = 0f; nciUTS = 0f;
                totaleIrregolarita = 0f;
                nciUOR = 0f;
                nciEL = 0f;
                nciHT = 0f;
                nciMR = 0f;

                // Calcolo gli indici
                totaleIrregolarita = sommaG + sommaGG + sommaGR;

                // GLOBALE
                if (totaleRisposte > 0) {
                    nciUOR = totaleIrregolarita / (totaleRisposte + 0.0f);
                }
                // ELETTRICO
                if (totaleRisposteEL > 0) {
                    nciEL = totaleIrregolaritaEL / (totaleRisposteEL + 0.0f);
                }
                // CADUTA DALL'ALTO
                if (totaleRisposteHT > 0) {
                    nciHT = totaleIrregolaritaHT / (totaleRisposteHT + 0.0f);
                }
                // URTO TAGLIO SCHIACCIAMENTO
                // if ( totaleRisposteUTS > 0 ) {
                if (totaleRisposteMR > 0) {
                    // nciUTS = totaleIrregolaritaUTS/(totaleRisposteUTS + 0.0f);
                    nciMR = totaleIrregolaritaMR / (totaleRisposteMR + 0.0f);
                }

                sJobOutput += "UO: " + listaUnitaOperative.get(UOIndex).getUnita_operativa() + "\n";
                sJobOutput += "G: " + sommaG + "\n";
                sJobOutput += "GG: " + sommaGG + "\n";
                sJobOutput += "GR: " + sommaGR + "\n";

                // ----- SALVATAGGIO DEI DATI A DB
                for (int rischioSpecificoIndex = 0; rischioSpecificoIndex < aRischiSpeicfici
                        .size(); rischioSpecificoIndex++) {

                    NonConformitaUnitaOperativa nuovoNonConformitaUnitaOperativa = new NonConformitaUnitaOperativa();

                    nuovoNonConformitaUnitaOperativa
                            .setUnitaOperativa(listaUnitaOperative.get(UOIndex).getUnita_operativa());
                    nuovoNonConformitaUnitaOperativa
                            .setRischioSpecifico(String.valueOf(aRischiSpeicfici.get(rischioSpecificoIndex)));
                    nuovoNonConformitaUnitaOperativa.setCompanyCode(country);

                    if (aRischiSpeicfici.get(rischioSpecificoIndex).equals("EL")) {
                        if (String.valueOf(nciEL).length() > 10) {
                            nuovoNonConformitaUnitaOperativa.setIndiceNCI(String.valueOf(nciEL).substring(0, 10));
                        } else {
                            nuovoNonConformitaUnitaOperativa.setIndiceNCI(String.valueOf(nciEL));
                        }
                    } else if (aRischiSpeicfici.get(rischioSpecificoIndex).equals("HT")) {
                        if (String.valueOf(nciHT).length() > 10) {
                            nuovoNonConformitaUnitaOperativa.setIndiceNCI(String.valueOf(nciHT).substring(0, 10));
                        } else {
                            nuovoNonConformitaUnitaOperativa.setIndiceNCI(String.valueOf(nciHT));
                        }
                    }
                    // else if ( aRischiSpeicfici.get(rischioSpecificoIndex).equals("UTS") )
                    else if (aRischiSpeicfici.get(rischioSpecificoIndex).equals("MR"))
                    // { nuovoNonConformitaUnitaOperativa.setIndiceNCI(String.valueOf(nciUTS)); }
                    {
                        if (String.valueOf(nciMR).length() > 10) {
                            nuovoNonConformitaUnitaOperativa.setIndiceNCI(String.valueOf(nciMR).substring(0, 10));
                        } else {
                            nuovoNonConformitaUnitaOperativa.setIndiceNCI(String.valueOf(nciMR));
                        }
                    } else if (aRischiSpeicfici.get(rischioSpecificoIndex).equals("TOTAL")) {
                        if (String.valueOf(nciMR).length() > 10) {
                            nuovoNonConformitaUnitaOperativa.setIndiceNCI(String.valueOf(nciUOR).substring(0, 10));
                        } else {
                            nuovoNonConformitaUnitaOperativa.setIndiceNCI(String.valueOf(nciUOR));
                        }
                        nuovoNonConformitaUnitaOperativa.setNumG((int) sommaG);
                        nuovoNonConformitaUnitaOperativa.setNumGG((int) sommaGG);
                        nuovoNonConformitaUnitaOperativa.setNumGR((int) sommaGR);
                        nuovoNonConformitaUnitaOperativa.setTotaleRisposte((int) totaleRisposte);
                    }

                    try {

                        // Nuovo inserimento
                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .createNonConformitaUnitaOperativa(nuovoNonConformitaUnitaOperativa)
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneMotoreDOM);
                        // new
                        // DefaultInSCANMotoreCalcoloService().createNonConformitaUnitaOperativa(nuovoNonConformitaUnitaOperativa).execute(new
                        // ErpConfigContext("destinazioneMotore"));
                        sJobOutput += "Inserimento riuscito \n";

                    } catch (Exception e) {
                        try {
                            new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                    .updateNonConformitaUnitaOperativa(nuovoNonConformitaUnitaOperativa)
                                    .modifyingEntity()
                                    .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                            .decorate(DefaultErpHttpDestination::new));
                            // .execute(destinazioneMotoreDOM);
                            // new
                            // DefaultInSCANMotoreCalcoloService().updateNonConformitaUnitaOperativa(nuovoNonConformitaUnitaOperativa).modifyingEntity().execute(new
                            // ErpConfigContext("destinazioneMotore"));
                            sJobOutput += "Modifica riuscita \n";
                        } catch (ODataException ODataException) {
                            // ---
                        }
                    }

                }
                ;

            }
            ;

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

        } catch (Exception e) {
            // ---
        }

    }

    // -------------------------------------------------------------------------------------

    private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }

}
