package com.enel.ipscan;

import java.io.IOException;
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

import com.enel.ipscan.utils.Utility;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import vdm.namespaces.inscancontrolli.Controllo;
import vdm.namespaces.inscancontrolli.Posizione_Template;
// MICROSERVIZIO CONTROLLI
import vdm.namespaces.inscancontrolli.SoggettiControllati;
import vdm.namespaces.inscancontrolli.Testata_Template;
// MICROSERVIZIO COEFFICIENTI CORRETTIVI
import vdm.namespaces.inscanindicerischio.Coefficienti;
// MICROSERVIZIO DI SALVATAGGIO MOTORE DI CALCOLO - INDICI
import vdm.namespaces.inscanmotorecalcolo.IndiciNonConformita;
import vdm.services.DefaultInSCANControlliService;
import vdm.services.DefaultInSCANIndiceRischioService;
import vdm.services.DefaultInSCANMotoreCalcoloService;

@WebServlet("/calcoloNCI")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloNCI extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private float coeffG = 0.000f, coeffGG = 0.000f, coeffGR = 0.000f;

    private float sommaG = 0f, sommaGG = 0f, sommaGR = 0f, totRisposte = 0f;
    private float nciSoggettoControllato = 0.000f;

    private float sommaGEL = 0f, sommaGGEL = 0f, sommaGREL = 0f, totaleEL = 0f;
    private float sommaGHT = 0f, sommaGGHT = 0f, sommaGRHT = 0f, totaleHT = 0f;
    // private float sommaGUTS = 0f, sommaGGUTS = 0f, sommaGRUTS = 0f, totaleUTS =
    // 0f;
    private float sommaGMR = 0f, sommaGGMR = 0f, sommaGRMR = 0f, totaleMR = 0f;
    // private float NCRischioEL = 0f, NCRischioHT = 0f, NCRischioUTS = 0f;
    private float NCRischioEL = 0f, NCRischioHT = 0f, NCRischioMR = 0f;
    private float nciSoggettoControllatoEL = 0.000f;
    private float nciSoggettoControllatoHT = 0.000f;
    // private float nciSoggettoControllatoUTS = 0.000f;
    private float nciSoggettoControllatoMR = 0.000f;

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

            // ----- DICHIARAZIONE DEI SERVIZI

            // Dichiarazione del servizio recupero coefficienti correttivi
            DefaultInSCANIndiceRischioService servizioCoefficientiCorrettivi = new DefaultInSCANIndiceRischioService();

            // Dichiarazione del servizio CONTROLLI
            DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();

            // ----- LOGICA ESECUTIVA

            // Coefficiente irregolarità GRAVI
            List<Coefficienti> listaCoefficienti = servizioCoefficientiCorrettivi.withServicePath("/mesafwsfactorsV2")
                    .getAllCoefficienti().filter(Coefficienti.ID_COEFF.eq("coeffG")).select()
                    .filter(Coefficienti.COMPANY_CODE.eq(country))
                    .execute(DestinationAccessor.getDestination("destinazioneCoefficienti").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneCoefficienti);
            // .filter(Coefficienti.ID_COEFF.eq("coeffG")).select().execute(new
            // ErpConfigContext("destinazioneCoefficienti"));
            listaCoefficienti.forEach(coefficiente -> {
                coeffG = Float.valueOf(coefficiente.getValore().toString());
            });
            // Coefficiente irregolarità GRAVISSIME
            listaCoefficienti = servizioCoefficientiCorrettivi.withServicePath("/mesafwsfactorsV2").getAllCoefficienti()
                    .filter(Coefficienti.ID_COEFF.eq("coeffGG")).select().filter(Coefficienti.COMPANY_CODE.eq(country))
                    .execute(DestinationAccessor.getDestination("destinazioneCoefficienti").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneCoefficienti);
            // .filter(Coefficienti.ID_COEFF.eq("coeffGG")).select().execute(new
            // ErpConfigContext("destinazioneCoefficienti"));
            listaCoefficienti.forEach(coefficiente -> {
                coeffGG = Float.valueOf(coefficiente.getValore().toString());
            });
            // Coefficiente irregolarità RILEVANTI
            listaCoefficienti = servizioCoefficientiCorrettivi.withServicePath("/mesafwsfactorsV2").getAllCoefficienti()
                    .filter(Coefficienti.ID_COEFF.eq("coeffGR")).select().filter(Coefficienti.COMPANY_CODE.eq(country))
                    .execute(DestinationAccessor.getDestination("destinazioneCoefficienti").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneCoefficienti);
            // .filter(Coefficienti.ID_COEFF.eq("coeffGR")).select().execute(new
            // ErpConfigContext("destinazioneCoefficienti"));
            listaCoefficienti.forEach(coefficiente -> {
                coeffGR = Float.valueOf(coefficiente.getValore().toString());
            });

            // Recupero i soggetti controllati (IMPRESE)
            final List<SoggettiControllati> listaSoggettiControllati = servizioControlli
                    .withServicePath("/mesafcontrolsV2").getAllSoggettiControllati()
                    .filter(SoggettiControllati.SOGGETTO_CONTROLLO.ne("")).select().execute(DestinationAccessor
                            .getDestination("destinazioneControlli").asHttp().decorate(DefaultErpHttpDestination::new));
            // .select().execute(destinazioneControlli);
            // .select().execute(new ErpConfigContext("destinazioneControlli"));

            // Per ogni soggetto controllato (impresa)
            listaSoggettiControllati.forEach(soggettoControllato -> {

                sJobOutput += "Impresa: " + soggettoControllato.getSoggetto_controllo() + "\n";

                // Inizializzo i totalizzatori per il calcolo dell' indice di non conformità NCI
                sommaG = 0;
                sommaGG = 0;
                sommaGR = 0;
                totRisposte = 0;
                nciSoggettoControllato = 0.000f;

                // Inizializzo i totalizzatorei per il calcolo dell'indice di non conformità per
                // rischio specifico
                sommaGEL = 0;
                sommaGGEL = 0;
                sommaGREL = 0;
                sommaGHT = 0;
                sommaGGHT = 0;
                sommaGRHT = 0;
                // sommaGUTS = 0; sommaGGUTS = 0; sommaGRUTS = 0;
                sommaGMR = 0;
                sommaGGMR = 0;
                sommaGRMR = 0;
                // totaleEL = 0; totaleHT = 0; totaleUTS = 0;
                totaleEL = 0;
                totaleHT = 0;
                totaleMR = 0;
                // NCRischioEL = 0; NCRischioHT = 0; NCRischioUTS = 0;
                NCRischioEL = 0;
                NCRischioHT = 0;
                NCRischioMR = 0;
                nciSoggettoControllatoEL = 0.000f;
                nciSoggettoControllatoHT = 0.000f;
                // nciSoggettoControllatoUTS = 0.000f;
                nciSoggettoControllatoMR = 0.000f;

                // Leggo i controlli in stato AUTORIZZATO
                try {

                    final List<Controllo> listaControlli = servizioControlli.withServicePath("/mesafcontrolsV2")
                            .getAllControllo().select().filter(Controllo.STATO_CONTROLLO.eq("AU"))
                            .filter(Controllo.SOGGETTO_CONTROLLO.eq(soggettoControllato.getSoggetto_controllo()))
                            .filter(Controllo.COMPANY_CODE.eq(country))
                            .execute(DestinationAccessor.getDestination("destinazioneControlli").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneControlli);
                    // .execute(new ErpConfigContext("destinazioneControlli"));

                    // Per ogni controllo leggo le testate delle checklist (template) rilevanti ai
                    // fini del calcolo dell NCI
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

                            listaTestataTemplate.forEach(testataTemplateRilevante -> {

                                sommaG += testataTemplateRilevante.getNum_G();
                                sommaGG += testataTemplateRilevante.getNum_GG();
                                sommaGR += testataTemplateRilevante.getNum_GR();

                                // Con la coppia controllo/checklist recupero tutte le risposte diverse da NA
                                // (non applicabile)
                                // e le sommo in un totalizzatore di tutte le risposte ( spaccato per soggetto
                                // controllato (totale risposte per calcolo NCI) )

                                try {

                                    final List<Posizione_Template> listaRisposte = servizioControlli
                                            .withServicePath("/mesafcontrolsV2").getAllPosizione_Template().select()
                                            .filter(Posizione_Template.ID_CONTROLLO.eq(controllo.getId_controllo()))
                                            .filter(Posizione_Template.ID_TEMPLATE
                                                    .eq(testataTemplateRilevante.getIdTemplate()))
                                            .filter(Posizione_Template.RISPOSTA.ne("na"))
                                            .filter(Posizione_Template.COMPANY_CODE.eq(country))
                                            .execute(DestinationAccessor.getDestination("destinazioneControlli")
                                                    .asHttp().decorate(DefaultErpHttpDestination::new));
                                    // .execute(destinazioneControlli);
                                    // .execute(new ErpConfigContext("destinazioneControlli"));

                                    totRisposte += listaRisposte.size();

                                    // Uso tutte le risposte per il calcolo dell' indice di non conformità per
                                    // rischio specifico

                                    listaRisposte.forEach(risposta -> {
                                        switch (risposta.getPesoDomanda()) {

                                        // gestione irregolarità GRAVI
                                        case "G":
                                            if (risposta.getTipoRischio().equals("EL")) {
                                                if (risposta.getRisposta().equals("no")) {
                                                    sommaGEL++;
                                                }
                                                if (!risposta.getRisposta().equals("")
                                                        && !risposta.getRisposta().equals(null)) {
                                                    totaleEL++;
                                                }
                                            } else if (risposta.getTipoRischio().equals("HT")) {
                                                if (risposta.getRisposta().equals("no")) {
                                                    sommaGHT++;
                                                }
                                                if (!risposta.getRisposta().equals("")
                                                        && !risposta.getRisposta().equals(null)) {
                                                    totaleHT++;
                                                }
                                            }
                                            // else if (risposta.getTipoRischio().equals("UTS") ) {
                                            else if (risposta.getTipoRischio().equals("MR")) {
                                                if (risposta.getRisposta().equals("no")) {
                                                    // sommaGUTS++;
                                                    sommaGMR++;
                                                }
                                                // totaleUTS++;
                                                if (!risposta.getRisposta().equals("")
                                                        && !risposta.getRisposta().equals(null)) {
                                                    totaleMR++;
                                                }
                                            }
                                            break;

                                        // gestione irregolarità GRAVISSIME
                                        case "GG":
                                            if (risposta.getTipoRischio().equals("EL")) {
                                                if (risposta.getRisposta().equals("no")) {
                                                    sommaGGEL++;
                                                }
                                                if (!risposta.getRisposta().equals("")
                                                        && !risposta.getRisposta().equals(null)) {
                                                    totaleEL++;
                                                }
                                            } else if (risposta.getTipoRischio().equals("HT")) {
                                                if (risposta.getRisposta().equals("no")) {
                                                    sommaGGHT++;
                                                }
                                                if (!risposta.getRisposta().equals("")
                                                        && !risposta.getRisposta().equals(null)) {
                                                    totaleHT++;
                                                }
                                            }
                                            // else if (risposta.getTipoRischio().equals("UTS") ) {
                                            else if (risposta.getTipoRischio().equals("MR")) {
                                                if (risposta.getRisposta().equals("no")) {
                                                    // sommaGGUTS++;
                                                    sommaGGMR++;
                                                }
                                                // totaleUTS++;
                                                if (!risposta.getRisposta().equals("")
                                                        && !risposta.getRisposta().equals(null)) {
                                                    totaleMR++;
                                                }
                                            }
                                            break;

                                        // gestione irregolarità RILEVANTI
                                        case "GR":
                                            if (risposta.getTipoRischio().equals("EL")) {
                                                if (risposta.getRisposta().equals("no")) {
                                                    sommaGREL++;
                                                }
                                                if (!risposta.getRisposta().equals("")
                                                        && !risposta.getRisposta().equals(null)) {
                                                    totaleEL++;
                                                }
                                            } else if (risposta.getTipoRischio().equals("HT")) {
                                                if (risposta.getRisposta().equals("no")) {
                                                    sommaGRHT++;
                                                }
                                                if (!risposta.getRisposta().equals("")
                                                        && !risposta.getRisposta().equals(null)) {
                                                    totaleHT++;
                                                }
                                            }
                                            // else if (risposta.getTipoRischio().equals("UTS") ) {
                                            else if (risposta.getTipoRischio().equals("MR")) {
                                                if (risposta.getRisposta().equals("no")) {
                                                    // sommaGRUTS++;
                                                    sommaGRMR++;
                                                }
                                                // totaleUTS++;
                                                if (!risposta.getRisposta().equals("")
                                                        && !risposta.getRisposta().equals(null)) {
                                                    totaleMR++;
                                                }
                                            }
                                            break;
                                        }
                                    });

                                } catch (ODataException erroreOdata) {
                                    erroreOdata.printStackTrace();
                                }

                            });

                        } catch (ODataException erroreOdata) {
                            erroreOdata.printStackTrace();
                        }

                    });

                    // INDICE DI NON CONFORMITA' NCI GLOBALE

                    if (totRisposte > 0) {
                        nciSoggettoControllato = ((sommaG * coeffG) + (sommaGG * coeffGG) + (sommaGR * coeffGR))
                                / (totRisposte + 0.000f);
                    } else {
                        nciSoggettoControllato = 0.000f;
                    }

                    sJobOutput += "Irregolarità Gravi: " + sommaG + "\n";
                    sJobOutput += "Irregolarità Gravissime: " + sommaGG + "\n";
                    sJobOutput += "Irregolarità Rilevanti: " + sommaGR + "\n";
                    sJobOutput += "Totale risposte: " + totRisposte + "\n";

                    // INDICE DI NON CONFORMITA' NCI PER RISCHIO SPECIFICO

                    // ELETTRICO
                    if (totaleEL > 0) {
                        nciSoggettoControllatoEL = ((sommaGEL * coeffG) + (sommaGGEL * coeffGG) + (sommaGREL * coeffGR))
                                / (totaleEL + 0.000f);
                        NCRischioEL = (sommaGEL + sommaGGEL + sommaGREL) / (totaleEL + 0.000f);
                    } else {
                        nciSoggettoControllatoEL = 0.000f;
                    }
                    // CADUTA DALL'ALTO
                    if (totaleHT > 0) {
                        nciSoggettoControllatoHT = ((sommaGHT * coeffG) + (sommaGGHT * coeffGG) + (sommaGRHT * coeffGR))
                                / (totaleHT + 0.000f);
                        NCRischioHT = (sommaGHT + sommaGGHT + sommaGRHT) / (totaleHT + 0.000f);
                    } else {
                        nciSoggettoControllatoHT = 0.000f;
                    }
                    // URTO - TAGLIO - SCHIACCIAMENTO
                    // if ( totaleUTS > 0 ) {
                    if (totaleMR > 0) {
                        // nciSoggettoControllatoUTS = ( (sommaGUTS * coeffG) + (sommaGGUTS * coeffGG) +
                        // (sommaGRUTS * coeffGR) )/(totaleUTS + + 0.000f);
                        nciSoggettoControllatoMR = ((sommaGMR * coeffG) + (sommaGGMR * coeffGG) + (sommaGRMR * coeffGR))
                                / (totaleMR + +0.000f);
                        // NCRischioUTS = ( sommaGUTS + sommaGGUTS + sommaGRUTS) / ( totaleUTS + 0.000f
                        // );
                        NCRischioMR = (sommaGMR + sommaGGMR + sommaGRMR) / (totaleMR + 0.000f);
                    } else {
                        // nciSoggettoControllatoUTS = 0.000f;
                        nciSoggettoControllatoMR = 0.000f;
                    }

                    sJobOutput += "Somma Gravi Elettrici: " + sommaGEL + "\n";
                    sJobOutput += "Somma Gravissimi Elettrici: " + sommaGGEL + "\n";
                    sJobOutput += "Somma Rilevanti Elettrici: " + sommaGREL + "\n";
                    sJobOutput += "Totale Elettrici: " + totaleEL + "\n";
                    sJobOutput += "NC Rischio Elettrico: " + NCRischioEL + "\n";
                    sJobOutput += "NCI EL: " + nciSoggettoControllatoEL + "\n";
                    sJobOutput += "Somma Gravi Altezza: " + sommaGHT + "\n";
                    sJobOutput += "Somma Gravissimi Altezza: " + sommaGGHT + "\n";
                    sJobOutput += "Somma Rilevanti Altezza: " + sommaGRHT + "\n";
                    sJobOutput += "Totale Altezza: " + totaleHT + "\n";
                    sJobOutput += "NC Rischio Altezza: " + NCRischioHT + "\n";
                    sJobOutput += "NCI HT: " + nciSoggettoControllatoHT + "\n";
                    // sJobOutput += "NCI UTS: " + nciSoggettoControllatoUTS + "\n";
                    sJobOutput += "Somma Gravi Meccanico: " + sommaGMR + "\n";
                    sJobOutput += "Somma Gravissimi Meccanico: " + sommaGGMR + "\n";
                    sJobOutput += "Somma Rilevanti Meccanico: " + sommaGRMR + "\n";
                    sJobOutput += "Totale Meccanico: " + totaleMR + "\n";
                    sJobOutput += "NC Rischio Meccanico: " + NCRischioMR + "\n";
                    sJobOutput += "NCI UTS: " + nciSoggettoControllatoMR + "\n";

                    // ----- SALVATAGGIO DEI DATI A DB
                    IndiciNonConformita indiciNCI = new IndiciNonConformita();

                    try {

                        indiciNCI.setSoggetto_controllo(soggettoControllato.getSoggetto_controllo());
                        indiciNCI.setRagioneSociale(soggettoControllato.getRagione_sociale());
                        indiciNCI.setCompanyCode(country);
                        indiciNCI.setTipo(soggettoControllato.getTipo());

                        indiciNCI.setIndiceNCI(Utility.roundToDecimalPosix(nciSoggettoControllato, "8"));
                        indiciNCI.setNumG((int) sommaG);
                        indiciNCI.setNumGG((int) sommaGG);
                        indiciNCI.setNumGR((int) sommaGR);
                        indiciNCI.setTotRisposte((int) totRisposte);

                        indiciNCI.setIndiceNCIEL(Utility.roundToDecimalPosix(nciSoggettoControllatoEL, "8"));
                        indiciNCI.setNumGEL((int) sommaGEL);
                        indiciNCI.setNumGGEL((int) sommaGGEL);
                        indiciNCI.setNumGREL((int) sommaGREL);
                        indiciNCI.setNCRischioEL(Utility.roundToDecimalPosix(NCRischioEL, "8"));

                        indiciNCI.setIndiceNCIHT(Utility.roundToDecimalPosix(nciSoggettoControllatoHT, "8"));
                        indiciNCI.setNumGHT((int) sommaGHT);
                        indiciNCI.setNumGGHT((int) sommaGGHT);
                        indiciNCI.setNumGRHT((int) sommaGRHT);
                        indiciNCI.setNCRischioHT(Utility.roundToDecimalPosix(NCRischioHT, "8"));

                        // indiciNCI.setIndiceNCIUTS( String.valueOf(nciSoggettoControllatoUTS) );
                        indiciNCI.setIndiceNCIUTS(Utility.roundToDecimalPosix(nciSoggettoControllatoMR, "8"));
                        // indiciNCI.setNumGUTS((int)sommaGUTS);
                        indiciNCI.setNumGUTS((int) sommaGMR);
                        // indiciNCI.setNumGGUTS((int)sommaGGUTS);
                        indiciNCI.setNumGGUTS((int) sommaGGMR);
                        // indiciNCI.setNumGRUTS((int)sommaGRUTS);
                        indiciNCI.setNumGRUTS((int) sommaGRMR);
                        // indiciNCI.setNCRischioUTS( String.valueOf(NCRischioUTS) );
                        indiciNCI.setNCRischioUTS(Utility.roundToDecimalPosix(NCRischioMR, "8"));

                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .createIndiciNonConformita(indiciNCI)
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneMotoreDOM);
                        // new
                        // DefaultInSCANMotoreCalcoloService().createIndiciNonConformita(indiciNCI).execute(new
                        // ErpConfigContext("destinazioneMotore"));

                    } catch (Exception e) {
                        new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                .updateIndiciNonConformita(indiciNCI).modifyingEntity()
                                .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneMotoreDOM);
                        // new
                        // DefaultInSCANMotoreCalcoloService().updateIndiciNonConformita(indiciNCI).modifyingEntity().execute(new
                        // ErpConfigContext("destinazioneMotore"));
                    }

                } catch (ODataException erroreOdata) {
                    erroreOdata.printStackTrace();
                }

            });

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

            // response.setStatus(202);

            // Cambio lo stato della schedulazione al termine del JOB
            HttpResponse postResponse = httpClientJob.execute(putRequest);

            // --- --- --- --- FINE GESTIONE JOB ASINCRONO

        }

        catch (Exception e) {
            // ---
        }

    }

    // -------------------------------------------------------------------------------------

    private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }

}
