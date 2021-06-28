package com.enel.ipscan;

import java.io.IOException;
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
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

// MICROSERVIZIO CRUSCOTTO CANTIERI
import vdm.namespaces.inscancantieri.ListaPreposti;
// MICROSERVIZIO CONTROLLI
import vdm.namespaces.inscancontrolli.Controllo;
import vdm.namespaces.inscancontrolli.Posizione_Template;
import vdm.namespaces.inscancontrolli.Testata_Template;
// MICROSERVIZIO COEFFICIENTI CORRETTIVI
import vdm.namespaces.inscanindicerischio.Coefficienti;
// MICROSERVIZIO DI SALVATAGGIO MOTORE DI CALCOLO - INDICI
import vdm.namespaces.inscanmotorecalcolo.NonConformitaPreposti;
import vdm.services.DefaultInSCANCantieriService;
import vdm.services.DefaultInSCANControlliService;
import vdm.services.DefaultInSCANIndiceRischioService;
import vdm.services.DefaultInSCANMotoreCalcoloService;

@WebServlet("/calcoloNCIPreposto")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloNCIPreposto extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private float sommaG = 0f, sommaGG = 0f, sommaGR = 0f, totaleIrregolarita = 0f, totaleDomande = 0f,
            nciPreposto = 0f;
    private float paramG = 0f, paramGG = 0f, paramGR = 0f;
    // private int totaleRisposteEL = 0, totaleRisposteHT = 0, totaleRisposteUTS =
    // 0;
    private int totaleRisposteEL = 0, totaleRisposteHT = 0, totaleRisposteMR = 0;
    // private int totaleIrregolaritaEL = 0, totaleIrregolaritaHT = 0,
    // totaleIrregolaritaUTS = 0;
    private int totaleIrregolaritaEL = 0, totaleIrregolaritaHT = 0, totaleIrregolaritaMR = 0;
    // private float nciEL = 0f, nciHT = 0f, nciUTS = 0f;
    private float nciEL = 0f, nciHT = 0f, nciMR = 0f;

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
     * final HttpDestination destinazioneCoefficienti = DestinationAccessor
     * .getDestination("destinazioneCoefficienti") .asHttp()
     * .decorate(DefaultErpHttpDestination::new);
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

        sJobOutput = "";

        List<String> aRischiSpeicfici = new ArrayList<>();
        aRischiSpeicfici.add("EL");
        aRischiSpeicfici.add("HT");
        // aRischiSpeicfici.add("UTS");
        aRischiSpeicfici.add("MR");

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
            // Dichiarazione del servizio recupero coefficienti correttivi
            DefaultInSCANIndiceRischioService servizioCoefficientiCorrettivi = new DefaultInSCANIndiceRischioService();
            // Dichiarazione del servizio dei CANTIERI
            DefaultInSCANCantieriService servizioCantieri = new DefaultInSCANCantieriService();

            // Leggo i coefficienti correttivi

            // Coefficiente irregolarità GRAVI
            List<Coefficienti> listaCoefficienti = servizioCoefficientiCorrettivi.withServicePath("/mesafwsfactorsV2")
                    .getAllCoefficienti().filter(Coefficienti.ID_COEFF.eq("addendoParametroNCG")).select()
                    .filter(Coefficienti.COMPANY_CODE.eq(country))
                    .execute(DestinationAccessor.getDestination("destinazioneCoefficienti").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneCoefficienti);
            // .filter(Coefficienti.ID_COEFF.eq("addendoParametroNCG")).select().execute(new
            // ErpConfigContext("destinazioneCoefficienti"));
            listaCoefficienti.forEach(coefficiente -> {
                paramG = Float.valueOf(coefficiente.getValore().toString());
            });
            // Coefficiente irregolarità GRAVISSIME
            listaCoefficienti = servizioCoefficientiCorrettivi.withServicePath("/mesafwsfactorsV2").getAllCoefficienti()
                    .filter(Coefficienti.ID_COEFF.eq("addendParametroNCGG")).select()
                    .filter(Coefficienti.COMPANY_CODE.eq(country))
                    .execute(DestinationAccessor.getDestination("destinazioneCoefficienti").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneCoefficienti);
            // .filter(Coefficienti.ID_COEFF.eq("addendParametroNCGG")).select().execute(new
            // ErpConfigContext("destinazioneCoefficienti"));
            listaCoefficienti.forEach(coefficiente -> {
                paramGG = Float.valueOf(coefficiente.getValore().toString());
            });
            // Coefficiente irregolarità RILEVANTI
            listaCoefficienti = servizioCoefficientiCorrettivi.withServicePath("/mesafwsfactorsV2").getAllCoefficienti()
                    .filter(Coefficienti.ID_COEFF.eq("addendoParametroNCR")).select()
                    .filter(Coefficienti.COMPANY_CODE.eq(country))
                    .execute(DestinationAccessor.getDestination("destinazioneCoefficienti").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneCoefficienti);
            // .filter(Coefficienti.ID_COEFF.eq("addendoParametroNCR")).select().execute(new
            // ErpConfigContext("destinazioneCoefficienti"));
            listaCoefficienti.forEach(coefficiente -> {
                paramGR = Float.valueOf(coefficiente.getValore().toString());
            });

            // Calcolo la data odierna
            String anno = String.valueOf(LocalDate.now().getYear());
            String mese = String.valueOf(String.format("%02d", LocalDate.now().getMonthValue()));
            String giorno = String.valueOf(String.format("%02d", LocalDate.now().getDayOfMonth()));
            String oggi = anno + mese + giorno;

            // Recupero tutti i preposti che hanno controlli leggendoli dai cantieri in
            // stato PROPOSTO

            // Leggo i preposti dalla view creata sul microservizio cantieri
            final List<ListaPreposti> listaPreposti = servizioCantieri.withServicePath("/meworksitesV2")
                    .getAllListaPreposti().select().filter(ListaPreposti.MATRICOLA_PREPOSTO.ne(""))
                    .execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneCantieri);
            // .execute(new ErpConfigContext("destinazioneCantieri"));

            // Per ogni preposto leggo i controlli autorizzati nei quali è coinvolto

            for (int PrepostiIndex = 0; PrepostiIndex < listaPreposti.size(); PrepostiIndex++) {

                // Reset dei sommatori
                sommaG = 0f;
                sommaGG = 0f;
                sommaGR = 0f;
                totaleIrregolarita = 0f;
                totaleDomande = 0f;
                nciPreposto = 0f;
                // totaleRisposteEL = 0; totaleRisposteHT = 0; totaleRisposteUTS = 0;
                totaleRisposteEL = 0;
                totaleRisposteHT = 0;
                totaleRisposteMR = 0;
                // totaleIrregolaritaEL = 0; totaleIrregolaritaHT = 0; totaleIrregolaritaUTS =
                // 0;
                totaleIrregolaritaEL = 0;
                totaleIrregolaritaHT = 0;
                totaleIrregolaritaMR = 0;
                nciEL = 0f;
                nciHT = 0f;
                // nciUTS = 0f;
                nciMR = 0f;

                try {

                    final List<Controllo> listaControlli = servizioControlli.withServicePath("/mesafcontrolsV2")
                            .getAllControllo().select().filter(Controllo.STATO_CONTROLLO.eq("AU"))
                            .filter(Controllo.COMPANY_CODE.eq(country))
                            .filter(Controllo.PREPOSTO.eq(listaPreposti.get(PrepostiIndex).getMatricola_preposto()))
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

                                    totaleDomande += listaRisposteTOT.size();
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

                                        // Sommo le irregolarità (somma parziale, viene poi spostata ndel sommatore per
                                        // rischio specifico)
                                        totaleIrregolarita = 0;
                                        listaRisposte.forEach(risposta -> {
                                            if (risposta.getRisposta().equals("no")) {
                                                totaleIrregolarita++;
                                            }
                                        });

                                        // SOMMO TUTTE LE RISPOSTE PER RISCHIO SPECIFICO (sia ok che ko) e SALVO LA
                                        // SOMMA IRREGOLARITA'
                                        if (rischioSpecifico.equals("EL")) {
                                            totaleRisposteEL += listaRisposte.size();
                                            totaleIrregolaritaEL += totaleIrregolarita;
                                        } else if (rischioSpecifico.equals("HT")) {
                                            totaleRisposteHT += listaRisposte.size();
                                            totaleIrregolaritaHT += totaleIrregolarita;
                                        }
                                        // else if ( rischioSpecifico.equals("UTS") ) {
                                        else if (rischioSpecifico.equals("MR")) {
                                            // totaleRisposteUTS += listaRisposte.size();
                                            totaleRisposteMR += listaRisposte.size();
                                            // totaleIrregolaritaUTS += totaleIrregolarita;
                                            totaleIrregolaritaMR += totaleIrregolarita;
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

                totaleIrregolarita = sommaG + sommaGG + sommaGR;

                if (totaleDomande > 0) {
                    nciPreposto = ((paramG * sommaG) + (paramGG * sommaGG) + (paramGR * sommaGR))
                            / (totaleDomande + 0.0f);
                }

                if (totaleRisposteEL > 0) {
                    nciEL = totaleIrregolaritaEL / (totaleRisposteEL + 0.0f);
                }

                if (totaleRisposteHT > 0) {
                    nciHT = totaleIrregolaritaHT / (totaleRisposteHT + 0.0f);
                }

                // if ( totaleRisposteUTS > 0 ) {
                if (totaleRisposteMR > 0) {
                    // nciUTS = totaleIrregolaritaUTS/(totaleRisposteUTS + 0.0f);
                    nciMR = totaleIrregolaritaMR / (totaleRisposteMR + 0.0f);
                }

                // ----- SALVATAGGIO DEI DATI A DB

                NonConformitaPreposti nuovoNonConformitaPreposti = new NonConformitaPreposti();

                try {

                    nuovoNonConformitaPreposti.setPreposto(listaPreposti.get(PrepostiIndex).getMatricola_preposto());
                    nuovoNonConformitaPreposti.setTipo(listaPreposti.get(PrepostiIndex).getTipo());
                    nuovoNonConformitaPreposti.setData(oggi);
                    nuovoNonConformitaPreposti.setCompanyCode(country);
                    nuovoNonConformitaPreposti.setSommaG((int) sommaG);
                    nuovoNonConformitaPreposti.setSommaGG((int) sommaGG);
                    nuovoNonConformitaPreposti.setSommaGR((int) sommaGR);
                    nuovoNonConformitaPreposti.setTotaleIrregolarita((int) totaleIrregolarita);
                    nuovoNonConformitaPreposti.setTotaleDomande((int) totaleDomande);
                    if (String.valueOf(nciPreposto).length() > 10) {
                        nuovoNonConformitaPreposti.setNciPreposto(String.valueOf(nciPreposto).substring(0, 10));
                    } else {
                        nuovoNonConformitaPreposti.setNciPreposto(String.valueOf(nciPreposto));
                    }

                    nuovoNonConformitaPreposti.setNumeroRisposteEL((int) totaleRisposteEL);
                    nuovoNonConformitaPreposti.setNumeroIrregEL((int) totaleIrregolaritaEL);
                    if (String.valueOf(nciEL).length() > 10) {
                        nuovoNonConformitaPreposti.setNciEL(String.valueOf(nciEL).substring(0, 10));
                    } else {
                        nuovoNonConformitaPreposti.setNciEL(String.valueOf(nciEL));
                    }

                    nuovoNonConformitaPreposti.setNumeroRisposteHT((int) totaleRisposteHT);
                    nuovoNonConformitaPreposti.setNumeroIrregHT((int) totaleIrregolaritaHT);
                    if (String.valueOf(nciHT).length() > 10) {
                        nuovoNonConformitaPreposti.setNciHT(String.valueOf(nciHT).substring(0, 10));
                    } else {
                        nuovoNonConformitaPreposti.setNciHT(String.valueOf(nciHT));
                    }

                    // nuovoNonConformitaPreposti.setNumeroRisposteUTS((int)totaleRisposteUTS);
                    nuovoNonConformitaPreposti.setNumeroRisposteUTS((int) totaleRisposteMR);
                    // nuovoNonConformitaPreposti.setNumeroIrregUTS((int)totaleIrregolaritaUTS);
                    nuovoNonConformitaPreposti.setNumeroIrregUTS((int) totaleIrregolaritaMR);
                    // nuovoNonConformitaPreposti.setNciUTS(String.valueOf(nciUTS));
                    if (String.valueOf(nciMR).length() > 10) {
                        nuovoNonConformitaPreposti.setNciUTS(String.valueOf(nciMR).substring(0, 10));
                    } else {
                        nuovoNonConformitaPreposti.setNciUTS(String.valueOf(nciMR));
                    }

                    new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                            .createNonConformitaPreposti(nuovoNonConformitaPreposti)
                            .execute(DestinationAccessor.getDestination("destinazioneMotore").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .createNonConformitaPreposti(nuovoNonConformitaPreposti).execute(destinazioneMotore);
                    // new
                    // DefaultInSCANMotoreCalcoloService().createNonConformitaPreposti(nuovoNonConformitaPreposti).execute(new
                    // ErpConfigContext("destinazioneMotore"));

                    sJobOutput += new Gson().toJson(nuovoNonConformitaPreposti) + "\n";

                } catch (Exception e) {
                    try {
                        // Record per update
                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .updateNonConformitaPreposti(nuovoNonConformitaPreposti).modifyingEntity()
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .updateNonConformitaPreposti(nuovoNonConformitaPreposti).modifyingEntity().execute(destinazioneMotoreDOM);
                        // new
                        // DefaultInSCANMotoreCalcoloService().updateNonConformitaPreposti(nuovoNonConformitaPreposti).modifyingEntity().execute(new
                        // ErpConfigContext("destinazioneMotore"));
                    } catch (ODataException erroreOdata) {
                        erroreOdata.printStackTrace();
                    }
                }

            }
            ;

        } catch (Exception e) {
            // ---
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

    // -------------------------------------------------------------------------------------

    private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }

}
