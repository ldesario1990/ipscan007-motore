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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpDestination;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

// MICROSERVIZIO CONTROLLI
import vdm.namespaces.inscancontrolli.SoggettiControllati;
import vdm.namespaces.inscancontrolli.ViewCalcoloCQIperContratto;
// MICROSERVIZIO DI SALVATAGGIO MOTORE DI CALCOLO
import vdm.namespaces.inscanmotorecalcolo.CqiImpresa;
import vdm.services.DefaultInSCANControlliService;
import vdm.services.DefaultInSCANMotoreCalcoloService;

@WebServlet("/calcoloCQI")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloCQI extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private int regolaritaCQITotale = 0, irregolaritaCQITotale = 0;
    private int regolaritaCQIParziale = 0, irregolaritaCQIParziale = 0;

    private String sJobOutput = "";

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

            // ----- DICHIARAZIONE DEI SERVIZI

            // Dichiarazione del servizio CONTROLLI
            DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();

            // ----- LOGICA ESECUTIVA

            /*
             * final HttpDestination destinazioneControlli =
             * DestinationAccessor.getDestination("destinazioneControlli")
             * .asHttp().decorate(DefaultErpHttpDestination::new);
             */

            // Recupero i soggetti controlalti (IMPRESE)
            final List<SoggettiControllati> listaSoggettiControllati = servizioControlli
                    .withServicePath("/mesafcontrolsV2").getAllSoggettiControllati()
                    .filter(SoggettiControllati.SOGGETTO_CONTROLLO.ne("")).select().execute(DestinationAccessor
                            .getDestination("destinazioneControlli").asHttp().decorate(DefaultErpHttpDestination::new));
            // .select().execute(destinazioneControlli);

            // Per ogni soggetto controllato (IMRPESA)
            listaSoggettiControllati.forEach(soggettoControllato -> {

                // Leggo la view contenete i controlli in stato AUTORIZZATO e le informazioni
                // sulle irregolarità per ogni contratto
                try {

                    // ------ ESTRAZIONE

                    final List<ViewCalcoloCQIperContratto> listaCalcoloCQI = servizioControlli
                            .withServicePath("/mesafcontrolsV2").getAllViewCalcoloCQIperContratto()
                            .filter(ViewCalcoloCQIperContratto.SOGGETTO_CONTROLLO
                                    .eq(soggettoControllato.getSoggetto_controllo()))
                            // .select().execute(DestSingleton.getInstance().getErpHttpDestination("destinazioneControlli"));
                            .select().execute(DestinationAccessor.getDestination("destinazioneControlli").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .select().execute(destinazioneControlli);

                    regolaritaCQITotale = 0;
                    irregolaritaCQITotale = 0;

                    // Ogni item conserva [ IMPRESA - CONTRATTO - REGOLARITA' - IRREGOLARITA' ] per
                    // SICUREZZA, AMBIENTE, QUALITA'

                    listaCalcoloCQI.forEach(item -> {

                        int conformitaSicurezza = 0, conformitaQualita = 0, conformitaAmbiente = 0;
                        int nonConformitaSicurezza = 0, nonConformitaQualita = 0, nonConformitaAmbiente = 0;

                        if (item.getSommaCSicurezza() != null) {
                            conformitaSicurezza = item.getSommaCSicurezza();
                        }
                        if (item.getSommaCQualita() != null) {
                            conformitaQualita = item.getSommaCQualita();
                        }
                        if (item.getSommaCAmbiente() != null) {
                            conformitaAmbiente = item.getSommaCAmbiente();
                        }
                        if (item.getSommaNCSicurezza() != null) {
                            nonConformitaSicurezza = item.getSommaNCSicurezza();
                        }
                        if (item.getSommaNCQualita() != null) {
                            nonConformitaQualita = item.getSommaNCQualita();
                        }
                        if (item.getSommaNCAmbiente() != null) {
                            nonConformitaAmbiente = item.getSommaNCAmbiente();
                        }

                        regolaritaCQIParziale = conformitaSicurezza + conformitaQualita + conformitaAmbiente;
                        irregolaritaCQIParziale = nonConformitaSicurezza + nonConformitaQualita + nonConformitaAmbiente;

                        regolaritaCQITotale += regolaritaCQIParziale;
                        irregolaritaCQITotale += irregolaritaCQIParziale;

                        // ------ SALVATAGGIO A DB DEL CQI PER CONTRATTO

                        CqiImpresa cqiImpresaContratto = new CqiImpresa();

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

                            cqiImpresaContratto.setCompanyCode(country);
                            cqiImpresaContratto.setImpresa(soggettoControllato.getSoggetto_controllo());
                            cqiImpresaContratto.setContratto(item.getContratto());
                            if (regolaritaCQIParziale > 0) {
                                cqiImpresaContratto.setCqi(String.valueOf(regolaritaCQIParziale
                                        / (regolaritaCQIParziale + irregolaritaCQIParziale + 0.000f)));
                            } else {
                                cqiImpresaContratto.setCqi(String.valueOf(0 + 0.000f));
                            }

                            // SALVATAGGIO
                            try {

                                /*
                                 * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                                 * .getDestination("destinazioneMotoreDOM").asHttp()
                                 * .decorate(DefaultErpHttpDestination::new);
                                 */

                                new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                        .createCqiImpresa(cqiImpresaContratto)
                                        .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                                .decorate(DefaultErpHttpDestination::new));
                                // .createCqiImpresa(cqiImpresaContratto).execute(destinazioneMotoreDOM);

                            }
                            // MODIFICA in caso di record esistente
                            catch (Exception e) {
                                try {

                                    /*
                                     * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                                     * .getDestination("destinazioneMotoreDOM").asHttp()
                                     * .decorate(DefaultErpHttpDestination::new);
                                     */

                                    new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                            .updateCqiImpresa(cqiImpresaContratto).modifyingEntity()
                                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM")
                                                    .asHttp().decorate(DefaultErpHttpDestination::new));
                                    // .execute(destinazioneMotoreDOM);

                                } catch (ODataException erroreOdata) {
                                }
                            }
                        } catch (IOException e) {
                        }
                    });

                    // ------ SALVATAGGIO A DB DEL CQI TOTALE PER IMPRESA

                    CqiImpresa cqiImpresaTotale = new CqiImpresa();

                    try {

                        final HttpDestination companyLanguDestination = DestinationAccessor
                                .getDestination("getCompanyLangu").asHttp();

                        // Funzione per recuperare Country e Language------
                        HttpGet httpget = new HttpGet();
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

                        cqiImpresaTotale.setCompanyCode(country);
                        cqiImpresaTotale.setImpresa(soggettoControllato.getSoggetto_controllo());
                        cqiImpresaTotale.setContratto("TOTALE");
                        if (regolaritaCQITotale > 0) {
                            cqiImpresaTotale.setCqi(String.valueOf(
                                    regolaritaCQITotale / (regolaritaCQITotale + irregolaritaCQITotale + 0.000f)));
                        } else {
                            cqiImpresaTotale.setCqi(String.valueOf(0 + 0.000f));
                        }

                        // SALVATAGGIO
                        try {

                            /*
                             * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                             * .getDestination("destinazioneMotoreDOM").asHttp()
                             * .decorate(DefaultErpHttpDestination::new);
                             */

                            new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                    .createCqiImpresa(cqiImpresaTotale)
                                    .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                            .decorate(DefaultErpHttpDestination::new));
                            // .createCqiImpresa(cqiImpresaTotale).execute(destinazioneMotoreDOM);

                        }
                        // MODIFICA
                        catch (Exception e) {

                            /*
                             * final HttpDestination destinazioneMotoreDOM = DestinationAccessor
                             * .getDestination("destinazioneMotoreDOM").a+sHttp()
                             * .decorate(DefaultErpHttpDestination::new);
                             */

                            new DefaultInSCANMotoreCalcoloService().withServicePath("/mewskpiriskV2")
                                    .updateCqiImpresa(cqiImpresaTotale).modifyingEntity()
                                    .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                            .decorate(DefaultErpHttpDestination::new));
                            // .execute(destinazioneMotoreDOM);

                        }

                        sJobOutput += "Impresa: " + soggettoControllato.getSoggetto_controllo() + " OK \n";
                    }

                    catch (IOException e) {
                    }
                } catch (ODataException erroreOdata) {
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
            /*
             * final HttpDestination destinazioneJobAsync =
             * DestinationAccessor.getDestination("destinazioneJobAsync") .asHttp();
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

        catch (Exception e) {
        }

    }

    // -------------------------------------------------------------------------------------

    private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }

}
