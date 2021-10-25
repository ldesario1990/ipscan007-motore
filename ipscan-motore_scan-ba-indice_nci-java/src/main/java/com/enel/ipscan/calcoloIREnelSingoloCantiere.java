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
import javax.servlet.http.HttpSession;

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
import com.sap.cloud.sdk.datamodel.odata.helper.Order;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import vdm.namespaces.inscancantieri.Attivita_Cantiere;
// MICROSERVIZIO CANTIERI
import vdm.namespaces.inscancantieri.Cantiere;
import vdm.namespaces.inscanindicerischio.AttivitaRischio;
// MICROSERVIZIO COEFFICIENTI CORRETTIVI
import vdm.namespaces.inscanindicerischio.Coefficienti;
import vdm.namespaces.inscanindicerischio.Impianto;
import vdm.namespaces.inscanmotorecalcolo.FrequenzaInfortuniUORischioSpec;
import vdm.namespaces.inscanmotorecalcolo.FrequenzaInfortuniUnitaOperativa;
import vdm.namespaces.inscanmotorecalcolo.IndiceRischioInfortuni;
// MICROSERVIZIO MOTORE CALCOLO
// import vdm.namespaces.inscanmotorecalcolo.IndiciNonConformita;
import vdm.namespaces.inscanmotorecalcolo.NonConformitaPreposti;
import vdm.namespaces.inscanmotorecalcolo.NonConformitaUnitaOperativa;
import vdm.services.DefaultInSCANCantieriService;
import vdm.services.DefaultInSCANIndiceRischioService;
import vdm.services.DefaultInSCANMotoreCalcoloService;

@WebServlet("/calcoloIREnelSingoloCantiere")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloIREnelSingoloCantiere extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private int oreTimeout = 2;

    private String sJobOutput = "";

    // I Addendo
    private float valoreNCIEnel = 0.00f;
    private float nciMax = 0.00f;

    // II Addendo
    private float coeffCorrettivoEL = 0.00f;
    private float coeffCorrettivoHT = 0.00f;
    // private float coeffCorrettivoUTS = 0.00f;
    private float coeffCorrettivoMR = 0.00f;
    private float presenzaEL = 0.00f;
    private float presenzaHT = 0.00f;
    // private float presenzaUTS = 0.00f;
    private float presenzaMR = 0.00f;
    private float valoreNCIEL = 0.00f;
    private float valoreNCIHT = 0.00f;
    // private float valoreNCIUTS = 0.00f;
    private float valoreNCIMR = 0.00f;

    // III Addendo
    private float valoreNCIPreposto = 0.00f;

    // V Addendo
    private float friEnel = 0.00f;

    // VII
    private float indicePreposto = 0.00f;
    private float indiceMax = 0.00f;

    // VIII
    private float iMaxEL = 0.00f;
    private float iMaxHT = 0.00f;
    // private float iMaxUTS = 0.00f;
    private float iMaxMR = 0.00f;

    // IX
    private float fMaxImpianto = 0.00f;

    // X
    private float fDurataCantiere = 0.00f;

    // ----- DICHIARAZIONE DESTINATION
    /*
     * final HttpDestination companyLanguDestination = DestinationAccessor
     * .getDestination("getCompanyLangu") .asHttp();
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

    // ------------------------------------------------------------------------------------------------------------------------------

    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        // Setto il timeout della servlet
        HttpSession session = request.getSession();
        session.setMaxInactiveInterval(oreTimeout * 60 * 60);

        // Recupero i parametri di lancio del JOB
        String sJobID = this.getHeaderParam(request, "x-sap-job-id");
        String sJobScheduleID = this.getHeaderParam(request, "x-sap-job-schedule-id");
        String sJobRunID = this.getHeaderParam(request, "x-sap-job-run-id");
        // String sSchedulerHost = this.getHeaderParam(request, "x-sap-scheduler-host");
        // String sRunAt = this.getHeaderParam(request, "x-sap-run-at");

        DefaultInSCANCantieriService servizioCantieri = new DefaultInSCANCantieriService();
        DefaultInSCANMotoreCalcoloService servizioMotore = new DefaultInSCANMotoreCalcoloService();
        DefaultInSCANIndiceRischioService servizioCoefficientiCorrettivi = new DefaultInSCANIndiceRischioService();

        final HttpDestination destinazioneSiteID = DestinationAccessor.getDestination("destinazioneSiteID").asHttp();

        HttpClient oHttpClientSiteID = HttpClientAccessor.getHttpClient(destinazioneSiteID);
        // HttpClient oHttpClientSiteID =
        // DestSingleton.getInstance().getHttpClient("destinazioneSiteID");
        // HttpClient oHttpClientSiteID =
        // HttpClientAccessor.getHttpClient(DestinationAccessor.getDestination("destinazioneSiteID"));

        // Calcolo la data odierna
        String anno = String.valueOf(LocalDate.now().getYear());
        String mese = String.valueOf(String.format("%02d", LocalDate.now().getMonthValue()));
        String giorno = String.valueOf(String.format("%02d", LocalDate.now().getDayOfMonth()));
        String oggi = anno + mese + giorno;

        float friMAX = 0.00f;

        sJobOutput = "";

        String sCantiere = request.getParameter("cantiere");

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

            // Estraggo tutti i cantieri ENEL

            final List<Cantiere> listaCantieri = servizioCantieri.withServicePath("/meworksitesV2").getAllCantiere()
                    .select().filter(Cantiere.ID_CANTIERE.eq(sCantiere)).filter(Cantiere.STATO.ne("CH"))
                    .filter(Cantiere.TIPO.eq("E")).filter(Cantiere.COMPANY_CODE.eq(country)).execute(DestinationAccessor
                            .getDestination("destinazioneCantieri").asHttp().decorate(DefaultErpHttpDestination::new));
            // .execute(destinazioneCantieri);
            // .execute(new ErpConfigContext("destinazioneCantieri"));

            // Estraggo tutti i coefficienti dell'indice di rischio dal DB
            List<Coefficienti> listaCoefficienti = this.leggiTabellaCoefficientiDB();

            // Leggo i singoli coefficienti dalla tabella interna

            float coeffCorrettivo1 = this.leggiCoefficienteInternal(listaCoefficienti, "Add1IndRischioE", country);

            float coeffCorrettivo2 = this.leggiCoefficienteInternal(listaCoefficienti, "Add2IndRischioE", country);
            float Add2IndRischioE_EL = this.leggiCoefficienteInternal(listaCoefficienti, "Add2IndRischioE_EL", country);
            float Add2IndRischioE_HT = this.leggiCoefficienteInternal(listaCoefficienti, "Add2IndRischioE_HT", country);
            // float Add2IndRischioE_UTS = this.leggiCoefficienteInternal(listaCoefficienti,
            // "Add2IndRischioE_UTS", country);
            float Add2IndRischioE_MR = this.leggiCoefficienteInternal(listaCoefficienti, "Add2IndRischioE_MR", country);

            float coeffCorrettivo3 = this.leggiCoefficienteInternal(listaCoefficienti, "Add3IndRischioE", country);
            float coeffCorrettivo4 = this.leggiCoefficienteInternal(listaCoefficienti, "Add4IndRischioE", country);
            float coeffCorrettivo5 = this.leggiCoefficienteInternal(listaCoefficienti, "Add5IndRischioE", country);

            float coeffCorrettivo6 = this.leggiCoefficienteInternal(listaCoefficienti, "Add6IndRischioE", country);
            float PesoInfortunioEEL = this.leggiCoefficienteInternal(listaCoefficienti, "PesoInfortunioEEL", country);
            float PesoInfortunioEHT = this.leggiCoefficienteInternal(listaCoefficienti, "PesoInfortunioEHT", country);
            float PesoInfortunioEMR = this.leggiCoefficienteInternal(listaCoefficienti, "PesoInfortunioEMR", country);

            float coeffCorrettivo7 = this.leggiCoefficienteInternal(listaCoefficienti, "Add7IndRischioE", country);
            float coeffCorrettivo8 = this.leggiCoefficienteInternal(listaCoefficienti, "Add8IndRischioE", country);
            float coeffCorrettivo9 = this.leggiCoefficienteInternal(listaCoefficienti, "Add9IndRischioE", country);

            float coeffCorrettivo10 = this.leggiCoefficienteInternal(listaCoefficienti, "Add10IndRischioE", country);
            float sogliadurata = this.leggiCoefficienteInternal(listaCoefficienti, "sogliadurata", country);
            float coeffDurataMin = this.leggiCoefficienteInternal(listaCoefficienti, "coeffDurataMin", country);
            float coeffDurataMax = this.leggiCoefficienteInternal(listaCoefficienti, "coeffDurataMax", country);

            // Per ogni cantiere calcolo l'indice di rischio

            for (int indexCantiere = 0; indexCantiere < listaCantieri.size(); indexCantiere++) {

                float indiceDiRischioFinale = 0.00f;
                float addendo1 = 0.00f;
                float addendo2 = 0.00f;
                float addendo3 = 0.00f;
                float addendo4 = 0.00f;
                float addendo5 = 0.00f;
                float addendo6 = 0.00f;
                float addendo7 = 0.00f;
                float addendo8 = 0.00f;
                float addendo9 = 0.00f;
                float addendo10 = 0.00f;
                float addendo11 = 0.00f;

                try {

                    Cantiere cantiereDaModificare = new Cantiere();
                    cantiereDaModificare.setId_cantiere(listaCantieri.get(indexCantiere).getId_cantiere());
                    cantiereDaModificare.setCompany_code(country);

                    sJobOutput += "Cantiere: " + listaCantieri.get(indexCantiere).getId_cantiere() + "\n";

                    // ------ COEFFICIENTE 1

                    float coeffCorrettivo = coeffCorrettivo1;
                    valoreNCIEnel = 0.00f;
                    valoreNCIEL = 0.00f;
                    valoreNCIHT = 0.00f;
                    // valoreNCIUTS = 0.00f;
                    valoreNCIMR = 0.00f;

                    nciMax = 0.00f;
                    addendo1 = 0.00f;

                    // Leggo l'indice di non conformità per l'unità operativa

                    List<NonConformitaUnitaOperativa> listaNCIEnel = servizioMotore.withServicePath("/mewskpiriskV2")
                            .getAllNonConformitaUnitaOperativa().select()
                            .filter(NonConformitaUnitaOperativa.UNITA_OPERATIVA
                                    .eq(listaCantieri.get(indexCantiere).getUnita_operativa()))
                            .filter(NonConformitaUnitaOperativa.COMPANY_CODE.eq(country))
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));

                    listaNCIEnel.forEach(nciEnel -> {
                        switch (nciEnel.getRischioSpecifico()) {
                        case "TOTAL":
                            valoreNCIEnel = Float.valueOf(nciEnel.getIndiceNCI());
                            break;
                        case "EL":
                            valoreNCIEL = Float.valueOf(nciEnel.getIndiceNCI());
                            break;
                        case "HT":
                            valoreNCIHT = Float.valueOf(nciEnel.getIndiceNCI());
                            break;
                        // case "UTS":
                        case "MR":
                            // valoreNCIUTS = Float.valueOf(nciEnel.getIndiceNCI());
                            valoreNCIMR = Float.valueOf(nciEnel.getIndiceNCI());
                            break;
                        }
                    });

                    // Leggo il massimo NCI in tabella per l'unità operativa

                    List<NonConformitaUnitaOperativa> listaNCIMaggiore = servizioMotore
                            .withServicePath("/mewskpiriskV2").getAllNonConformitaUnitaOperativa().top(1)
                            .orderBy(NonConformitaUnitaOperativa.INDICE_NCI, Order.DESC)
                            .filter(NonConformitaUnitaOperativa.RISCHIO_SPECIFICO.eq("TOTAL"))
                            .filter(NonConformitaUnitaOperativa.COMPANY_CODE.eq(country))
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));

                    listaNCIMaggiore.forEach(NCIMaggiore -> {
                        nciMax = Float.valueOf(NCIMaggiore.getIndiceNCI());
                    });

                    // Calcolo il primo coefficiente
                    if (Float.valueOf(nciMax) > 0) {
                        addendo1 = coeffCorrettivo * (valoreNCIEnel / nciMax);
                    }

                    if (String.valueOf(addendo1).length() > 10) {
                        cantiereDaModificare.setCoefficiente1(String.valueOf(addendo1).substring(0, 10));
                    } else {
                        cantiereDaModificare.setCoefficiente1(String.valueOf(addendo1));
                    }
                    sJobOutput += addendo1 + "\n";
                    indiceDiRischioFinale += addendo1;

                    // ------ COEFFICIENTE 2

                    coeffCorrettivo = 0.00f;
                    coeffCorrettivoEL = 0.00f;
                    coeffCorrettivoHT = 0.00f;
                    // coeffCorrettivoUTS = 0.00f;
                    coeffCorrettivoMR = 0.00f;
                    presenzaEL = 0.00f;
                    presenzaHT = 0.00f;
                    // presenzaUTS = 0.00f;
                    presenzaMR = 0.00f;

                    addendo2 = 0.00f;

                    iMaxEL = 0.00f;
                    iMaxHT = 0.00f;
                    // iMaxUTS = 0.00f;
                    iMaxMR = 0.00f;

                    fMaxImpianto = 0.00f;

                    coeffCorrettivo = coeffCorrettivo2;
                    coeffCorrettivoEL = Add2IndRischioE_EL;
                    coeffCorrettivoHT = Add2IndRischioE_HT;
                    // coeffCorrettivoUTS = Add2IndRischioE_UTS;
                    coeffCorrettivoMR = Add2IndRischioE_MR;

                    // Leggo le attività dichiarate attive sul cantiere
                    // Tutte se il cantiere e proposto, solo quelle selezionate dal preposto se è da
                    // aperto in poi
                    List<Attivita_Cantiere> listaAttiviaCantiere = new ArrayList<>();
                    if (listaCantieri.get(indexCantiere).getStato().equals("SC")) {
                        listaAttiviaCantiere = servizioCantieri.withServicePath("/meworksitesV2")
                                .getAllAttivita_Cantiere().select()
                                .filter(Attivita_Cantiere.ID_CANTIERE
                                        .eq(listaCantieri.get(indexCantiere).getId_cantiere()))
                                .filter(Attivita_Cantiere.COMPANY_CODE.eq(country))
                                .execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneCantieri);
                        // .execute(new ErpConfigContext("destinazioneCantieri"));
                    } else {
                        listaAttiviaCantiere = servizioCantieri.withServicePath("/meworksitesV2")
                                .getAllAttivita_Cantiere().select()
                                .filter(Attivita_Cantiere.ID_CANTIERE
                                        .eq(listaCantieri.get(indexCantiere).getId_cantiere()))
                                .filter(Attivita_Cantiere.SELEZIONATO_PREPOSTO.eq("X"))
                                .filter(Attivita_Cantiere.COMPANY_CODE.eq(country))
                                .execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
                                        .decorate(DefaultErpHttpDestination::new));
                        // .execute(destinazioneCantieri);
                        // .execute(new ErpConfigContext("destinazioneCantieri"));
                    }

                    // Per ogni attività leggo i rischi specifici per determinare se presenti o meno
                    // sul cantiere

                    listaAttiviaCantiere.forEach(attivitaCantiere -> {
                        try {

                            List<AttivitaRischio> listaAttivitaRischio = servizioCoefficientiCorrettivi
                                    .withServicePath("/mesafwsfactorsV2").getAllAttivitaRischio().select()
                                    .filter(AttivitaRischio.ID_ATTIVITA.eq(attivitaCantiere.getCodice_attivita()))
                                    .filter(AttivitaRischio.COMPANY_CODE.eq(country))
                                    .execute(DestinationAccessor.getDestination("destinazioneCoefficienti").asHttp()
                                            .decorate(DefaultErpHttpDestination::new));
                            // .execute(destinazioneCoefficienti);
                            // .execute(new ErpConfigContext("destinazioneCoefficienti"));

                            listaAttivitaRischio.forEach(attivitaRischio -> {
                                if (Float.valueOf(attivitaRischio.getPesoRischio()) > 0) {

                                    // Rischio Elettrico
                                    if (attivitaRischio.getIdRischio().equals("EL")) {
                                        presenzaEL = 1.00f;
                                        if (Float.valueOf(attivitaRischio.getPesoRischio()) > iMaxEL) {
                                            iMaxEL = attivitaRischio.getPesoRischio();
                                        }
                                    }

                                    // Rischio Caduta dall'alto
                                    else if (attivitaRischio.getIdRischio().equals("HT")) {
                                        presenzaHT = 1.00f;
                                        if (Float.valueOf(attivitaRischio.getPesoRischio()) > iMaxHT) {
                                            iMaxHT = attivitaRischio.getPesoRischio();
                                        }
                                    }

                                    // Rischio Urto - Taglio - Schiacciamento
                                    // else if ( attivitaRischio.getIdRischio().equals("UTS") ) {
                                    else if (attivitaRischio.getIdRischio().equals("MR")) {
                                        // presenzaUTS = 1.00f;
                                        presenzaMR = 1.00f;
                                        // if ( Float.valueOf(attivitaRischio.getPesoRischio()) > iMaxUTS) {
                                        if (Float.valueOf(attivitaRischio.getPesoRischio()) > iMaxMR) {
                                            // iMaxUTS = attivitaRischio.getPesoRischio();
                                            iMaxMR = attivitaRischio.getPesoRischio();
                                        }
                                    }

                                }
                            });

                            // Richiamo SITE ID con la sede tecnica per verificare la presenza di un indice
                            // di rischio per l'impianto

                            String sIR = "";

                            try {
								// START MOD INSSC006-7 ANTONIO MANCUSO
								String sImpianto= attivitaCantiere.getCodice_impianto();
								if(sImpianto != "") {
									String serviceURLsiteID = "/IRI/" + sImpianto;
								
                            	// String sSedeTecnica = attivitaCantiere.getSedeTecnica();
                                // String serviceURLsiteID = "/" + sSedeTecnica;
          
                                HttpGet getSiteID = new HttpGet(serviceURLsiteID);
                                HttpResponse responseSiteID = oHttpClientSiteID.execute(getSiteID);
                                

                                // Recupero la response
                                HttpEntity siteIDEntity = responseSiteID.getEntity();
                                String entityToString = EntityUtils.toString(siteIDEntity);

                                // Se la response è diversa da KO recupero il valore dell'indice di rischio da
                                // siteID
                                if (!entityToString.equals("KO")) {
                                    JsonObject jsonObjSiteID = (JsonObject) new JsonParser().parse(entityToString);
                                    sIR = jsonObjSiteID.get("iri").getAsString();
                                }
								}
								
								//END INSSC006-7 ANTONIO MANCUSO

                            } catch (Exception e) {
                                System.out.println("IRI Exception: " + e);
                            }

                            // Se siteID non risponde correttamente oppure non ha un indice per l'impianto,
                            // recupero l'indice di rischio dall'anagrafica SCAN
                            if (sIR.equals("")) {

                                // Per ogni attività leggo l'impianto e trovo quello con rischio maggiore
                                List<Impianto> listaImpianti = servizioCoefficientiCorrettivi
                                        .withServicePath("/mesafwsfactorsV2").getAllImpianto().select()
                                        .filter(Impianto.TIPOLOGIA_IMPIANTO.eq(attivitaCantiere.getTipologiaImpianto()))
                                        .filter(Impianto.SEZIONE.eq(attivitaCantiere.getSezione()))
                                        .filter(Impianto.PARTE.eq(attivitaCantiere.getParte()))
                                        .filter(Impianto.COMPANY_CODE.eq(country))
                                        .execute(DestinationAccessor.getDestination("destinazioneCoefficienti").asHttp()
                                                .decorate(DefaultErpHttpDestination::new));
                                // .execute(destinazioneCoefficienti);
                                // .execute(new ErpConfigContext("destinazioneCoefficienti"));

                                listaImpianti.forEach(impianto -> {
                                    if (Float.valueOf(impianto.getRischio()) > fMaxImpianto) {
                                        fMaxImpianto = Float.valueOf(impianto.getRischio());
                                    }
                                });

                            }
                            // Se siteID ha restituito un valore di indice di rischio per l'impianto
                            // verifico se è il maggiore fra tutti
                            else {
                                if ((Float.valueOf(sIR) * 100) > fMaxImpianto) {
                                    fMaxImpianto = (Float.valueOf(sIR) * 100);
                                }
                            }

                        } catch (Exception e) {
                            System.out.println("fMaxImpianto Exception: " + e);
                        }
                    });

                    // Calcolo il secondo coefficiente

                    addendo2 = coeffCorrettivo * ((presenzaEL * coeffCorrettivoEL * valoreNCIEL)
                            + (presenzaHT * coeffCorrettivoHT * valoreNCIHT) +
                            // (presenzaUTS * coeffCorrettivoUTS * valoreNCIUTS)
                            (presenzaMR * coeffCorrettivoMR * valoreNCIMR));

                    if (String.valueOf(addendo2).length() > 10) {
                        cantiereDaModificare.setCoefficiente2(String.valueOf(addendo2).substring(0, 10));
                    } else {
                        cantiereDaModificare.setCoefficiente2(String.valueOf(addendo2));
                    }
                    sJobOutput += addendo2 + "\n";
                    indiceDiRischioFinale += addendo2;

                    // ------ COEFFICIENTE 3

                    coeffCorrettivo = 0.00f;

                    valoreNCIPreposto = 0.00f;
                    valoreNCIEL = 0.00f;
                    valoreNCIHT = 0.00f;
                    // valoreNCIUTS = 0.00f;
                    valoreNCIMR = 0.00f;

                    nciMax = 0.00f;
                    addendo3 = 0.00f;

                    coeffCorrettivo = coeffCorrettivo3;

                    // Leggo l'indice di non conformità per il preposto Enel

                    List<NonConformitaPreposti> listaNCIPreposti = servizioMotore.withServicePath("/mewskpiriskV2")
                            .getAllNonConformitaPreposti().select()
                            .filter(NonConformitaPreposti.PREPOSTO
                                    .eq(listaCantieri.get(indexCantiere).getMatricola_preposto()))
                            .filter(NonConformitaPreposti.COMPANY_CODE.eq(country))
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));

                    listaNCIPreposti.forEach(nciPreposto -> {
                        valoreNCIPreposto = Float.valueOf(nciPreposto.getNciPreposto());
                        valoreNCIEL = Float.valueOf(nciPreposto.getNciEL());
                        valoreNCIHT = Float.valueOf(nciPreposto.getNciHT());
                        // valoreNCIUTS = Float.valueOf(nciPreposto.getNciUTS());
                        valoreNCIMR = Float.valueOf(nciPreposto.getNciUTS());
                    });

                    // Leggo il massimo NCI in tabella assegnato ad un preposto ENEL oggi

                    List<NonConformitaPreposti> listaNCIMaggioreCoeff3 = servizioMotore
                            .withServicePath("/mewskpiriskV2").getAllNonConformitaPreposti().top(1)
                            .orderBy(NonConformitaPreposti.NCI_PREPOSTO, Order.DESC)
                            .filter(NonConformitaPreposti.TIPO.eq("E")).filter(NonConformitaPreposti.DATA.eq(oggi))
                            .filter(NonConformitaPreposti.COMPANY_CODE.eq(country))
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));

                    listaNCIMaggioreCoeff3.forEach(NCIMaggiore -> {
                        nciMax = Float.valueOf(NCIMaggiore.getNciPreposto());
                    });

                    // Calcolo il terzo coefficiente

                    if (Float.valueOf(nciMax) > 0) {
                        addendo3 = coeffCorrettivo * (valoreNCIPreposto / nciMax);
                    }

                    if (String.valueOf(addendo3).length() > 10) {
                        cantiereDaModificare.setCoefficiente3(String.valueOf(addendo3).substring(0, 10));
                    } else {
                        cantiereDaModificare.setCoefficiente3(String.valueOf(addendo3));
                    }
                    sJobOutput += addendo3 + "\n";
                    indiceDiRischioFinale += addendo3;

                    // --- COEFFICIENTE 4

                    coeffCorrettivo = 0.00f;
                    addendo4 = 0.00f;

                    coeffCorrettivo = coeffCorrettivo4;

                    // Calcolo il quarto coefficiente

                    addendo4 = coeffCorrettivo * ((presenzaEL * coeffCorrettivoEL * valoreNCIEL)
                            + (presenzaHT * coeffCorrettivoHT * valoreNCIHT) +
                            // (presenzaUTS * coeffCorrettivoUTS * valoreNCIUTS)
                            (presenzaMR * coeffCorrettivoMR * valoreNCIMR));

                    if (String.valueOf(addendo4).length() > 10) {
                        cantiereDaModificare.setCoefficiente4(String.valueOf(addendo4).substring(0, 10));
                    } else {
                        cantiereDaModificare.setCoefficiente4(String.valueOf(addendo4));
                    }
                    sJobOutput += addendo4 + "\n";
                    indiceDiRischioFinale += addendo4;

                    // --- COEFFICIENTE 5

                    coeffCorrettivo = 0.00f;
                    friEnel = 0.00f;
                    friMAX = 0.00f;
                    addendo5 = 0.00f;

                    coeffCorrettivo = coeffCorrettivo5;

                    // Recupero la frequenza degli infortuni dell' unità operativa

                    List<FrequenzaInfortuniUnitaOperativa> listaFRI = servizioMotore.withServicePath("/mewskpiriskV2")
                            .getAllFrequenzaInfortuniUnitaOperativa().select().top(1)
                            .filter(FrequenzaInfortuniUnitaOperativa.UNITA_OPERATIVA
                                    .eq(listaCantieri.get(indexCantiere).getUnita_operativa()))
                            .filter(FrequenzaInfortuniUnitaOperativa.COMPANY_CODE.eq(country))
                            .orderBy(FrequenzaInfortuniUnitaOperativa.DATA, Order.DESC)
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));

                    listaFRI.forEach(record -> {
                        friEnel = Float.valueOf(record.getValoreFRi());
                    });

                    // Recupero la peggiore impresa della giornata

                    listaFRI = servizioMotore.withServicePath("/mewskpiriskV2").getAllFrequenzaInfortuniUnitaOperativa()
                            .filter(FrequenzaInfortuniUnitaOperativa.DATA.eq(oggi))
                            .filter(FrequenzaInfortuniUnitaOperativa.COMPANY_CODE.eq(country))
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));

                    for (int i = 0; i < listaFRI.size(); i++) {
                        if (Float.valueOf(listaFRI.get(i).getValoreFRi()) > friMAX) {
                            friMAX = Float.valueOf(listaFRI.get(i).getValoreFRi());
                        }
                    }

                    // Calcolo il quinto coefficiente

                    if (friMAX > 0) {
                        addendo5 = coeffCorrettivo * (friEnel / friMAX);
                    }

                    if (String.valueOf(addendo5).length() > 10) {
                        cantiereDaModificare.setCoefficiente5(String.valueOf(addendo5).substring(0, 10));
                    } else {
                        cantiereDaModificare.setCoefficiente5(String.valueOf(addendo5));
                    }
                    sJobOutput += addendo5 + "\n";
                    indiceDiRischioFinale += addendo5;

                    // --- COEFFICIENTE 6

                    coeffCorrettivo = 0.00f;
                    addendo6 = 0.00f;

                    // Recupero dei coefficienti
                    float fPesoInfortunioEL = PesoInfortunioEEL;
                    float fPesoInfortunioHT = PesoInfortunioEHT;
                    float fPesoInfortunioMR = PesoInfortunioEMR;

                    coeffCorrettivo = coeffCorrettivo6;

                    // Se presente il rischio ELETTRICO recupero il tasso di frequenza infortuni EL
                    // e il peggiore di giornata
                    if (Float.valueOf(presenzaEL) > 0) {
                        addendo6 += fPesoInfortunioEL * this
                                .leggiFRiRischioSpecifico(listaCantieri.get(indexCantiere).getUnita_operativa(), "EL");
                    }

                    // Se presente il rischio CADUTA DALL'ALTO recupero il tasso di frequenza
                    // infortuni HT e il peggiore di giornata
                    if (Float.valueOf(presenzaHT) > 0) {
                        addendo6 += fPesoInfortunioHT * this
                                .leggiFRiRischioSpecifico(listaCantieri.get(indexCantiere).getUnita_operativa(), "HT");
                    }

                    // Se presente il rischio MECCANICO recupero il tasso di frequenza infortuni MR
                    // e il peggiore di giornata
                    if (Float.valueOf(presenzaMR) > 0) {
                        addendo6 += fPesoInfortunioMR * this
                                .leggiFRiRischioSpecifico(listaCantieri.get(indexCantiere).getUnita_operativa(), "MR");
                    }

                    addendo6 = coeffCorrettivo * addendo6;

                    if (String.valueOf(addendo6).length() > 10) {
                        cantiereDaModificare.setCoefficiente6(String.valueOf(addendo6).substring(0, 10));
                    } else {
                        cantiereDaModificare.setCoefficiente6(String.valueOf(addendo6));
                    }
                    sJobOutput += addendo6 + "\n";
                    indiceDiRischioFinale += addendo6;

                    // --- COEFFICIENTE 7

                    coeffCorrettivo = 0.00f;
                    indicePreposto = 0.00f;
                    indiceMax = 0.00f;
                    addendo7 = 0.00f;

                    coeffCorrettivo = coeffCorrettivo7;

                    // Leggo l'indice di rischio infortuni del preposto

                    List<IndiceRischioInfortuni> listaIndiceRischioInfortuni = servizioMotore
                            .withServicePath("/mewskpiriskV2").getAllIndiceRischioInfortuni().select()
                            .filter(IndiceRischioInfortuni.SOGGETTO_CONTROLLO
                                    .eq(listaCantieri.get(indexCantiere).getMatricola_preposto().toUpperCase()))
                            .filter(IndiceRischioInfortuni.COMPANY_CODE.eq(country))
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));
                    listaIndiceRischioInfortuni.forEach(item -> {
                        indicePreposto = Float.valueOf(item.getIndiceDiRischio());
                    });

                    // Leggo il preposto col massimo indice di rischio infortuni

                    List<IndiceRischioInfortuni> massimoIndiceRischioInfortuni = servizioMotore
                            .withServicePath("/mewskpiriskV2").getAllIndiceRischioInfortuni().select()
                            .filter(IndiceRischioInfortuni.DATA.eq(oggi))
                            .filter(IndiceRischioInfortuni.COMPANY_CODE.eq(country))
                            .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneMotoreDOM);
                    // .execute(new ErpConfigContext("destinazioneMotore"));

                    massimoIndiceRischioInfortuni.forEach(item -> {
                        if (Float.valueOf(item.getIndiceDiRischio()) > indiceMax) {
                            indiceMax = Float.valueOf(item.getIndiceDiRischio());
                        }
                    });

                    if (Float.valueOf(indiceMax) > 0) {
                        addendo7 = indicePreposto / indiceMax;
                    }

                    addendo7 = coeffCorrettivo * addendo7;

                    if (String.valueOf(addendo7).length() > 10) {
                        cantiereDaModificare.setCoefficiente7(String.valueOf(addendo7).substring(0, 10));
                    } else {
                        cantiereDaModificare.setCoefficiente7(String.valueOf(addendo7));
                    }
                    sJobOutput += addendo7 + "\n";
                    indiceDiRischioFinale += addendo7;

                    // --- COEFFICIENTE 8 --- ATTIVITA'

                    coeffCorrettivo = 0.00f;
                    addendo8 = 0.00f;

                    coeffCorrettivo = coeffCorrettivo8;

                    // addendo8 = coeffCorrettivo * ( ( iMaxEL + iMaxHT + iMaxUTS ) / (300 + 0f) );
                    addendo8 = coeffCorrettivo * ((iMaxEL + iMaxHT + iMaxMR) / (300 + 0f));

                    if (String.valueOf(addendo8).length() > 10) {
                        cantiereDaModificare.setCoefficiente8(String.valueOf(addendo8).substring(0, 10));
                    } else {
                        cantiereDaModificare.setCoefficiente8(String.valueOf(addendo8));
                    }
                    sJobOutput += addendo8 + "\n";
                    indiceDiRischioFinale += addendo8;

                    // --- COEFFICIENTE 9 --- IMPIANTO

                    coeffCorrettivo = 0.00f;
                    addendo9 = 0.00f;

                    coeffCorrettivo = coeffCorrettivo9;

                    addendo9 = coeffCorrettivo * (fMaxImpianto / (100 + 0f));

                    if (String.valueOf(addendo9).length() > 10) {
                        cantiereDaModificare.setCoefficiente9(String.valueOf(addendo9).substring(0, 10));
                    } else {
                        cantiereDaModificare.setCoefficiente9(String.valueOf(addendo9));
                    }
                    sJobOutput += addendo9 + "\n";
                    indiceDiRischioFinale += addendo9;

                    // --- COEFFICIENTE 10 --- DURATA

                    coeffCorrettivo = 0.00f;
                    fDurataCantiere = 0.00f;
                    addendo10 = 0.00f;

                    // Coefficiente correttivo
                    coeffCorrettivo = coeffCorrettivo10;

                    fDurataCantiere = Float.valueOf(listaCantieri.get(indexCantiere).getDurata_cantiere());

                    if (Float.valueOf(fDurataCantiere * 60) >= Float.valueOf(sogliadurata)) {
                        addendo10 = coeffDurataMax;
                    } else {
                        addendo10 = coeffDurataMin;
                    }

                    addendo10 = coeffCorrettivo * addendo10;

                    if (String.valueOf(addendo10).length() > 10) {
                        cantiereDaModificare.setCoefficiente10(String.valueOf(addendo10).substring(0, 10));
                    } else {
                        cantiereDaModificare.setCoefficiente10(String.valueOf(addendo10));
                    }
                    sJobOutput += addendo10 + "\n";
                    indiceDiRischioFinale += addendo10;

                    // --- COEFFICIENTE 11

                    coeffCorrettivo = 0.00f;
                    addendo11 = 0.00f;

                    addendo11 = coeffCorrettivo * addendo11;

                    cantiereDaModificare.setCoefficiente11(String.valueOf(addendo11));
                    sJobOutput += addendo11 + "\n";
                    indiceDiRischioFinale += addendo11;

                    // --- INDICE DI RISCHIO

                    if (String.valueOf(indiceDiRischioFinale).length() > 10) {
                        cantiereDaModificare.setIndice_rischio(String.valueOf(indiceDiRischioFinale).substring(0, 10));
                    } else {
                        cantiereDaModificare.setIndice_rischio(String.valueOf(indiceDiRischioFinale));
                    }

                    // MODIFICA CANTIERE
                    new DefaultInSCANCantieriService().withServicePath("/meworksitesV2")
                            .updateCantiere(cantiereDaModificare).modifyingEntity()
                            .execute(DestinationAccessor.getDestination("destinazioneCantieri").asHttp()
                                    .decorate(DefaultErpHttpDestination::new));
                    // .execute(destinazioneCantieri);
                    // new
                    // DefaultInSCANCantieriService().updateCantiere(cantiereDaModificare).modifyingEntity().execute(new
                    // ErpConfigContext("destinazioneCantieri"));

                    sJobOutput += "IR: " + String.valueOf(indiceDiRischioFinale) + "\n";

                }

                catch (ODataException erroreLetturaServizio) {
                }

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

        } catch (ODataException erroreLetturaServizio) {
            // ---
        }

    }

    // -------------------------------------------------------------------------------------

    private float leggiFRiRischioSpecifico(String unitOperativa, String rischioSpecifico) {

        float fFRiOut = 0f;
        float fFrh = 0f;
        float fFriMAX = 0f;
        int i = 0;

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

            DefaultInSCANMotoreCalcoloService servizioMotoreCalcolo = new DefaultInSCANMotoreCalcoloService();

            String anno = String.valueOf(LocalDate.now().getYear());
            String mese = String.valueOf(String.format("%02d", LocalDate.now().getMonthValue()));
            String giorno = String.valueOf(String.format("%02d", LocalDate.now().getDayOfMonth()));
            String oggi = anno + mese + giorno;

            // Leggo la frequenza infortuni su rischio specifico dell' Unità Operativa
            List<FrequenzaInfortuniUORischioSpec> listaFRiRischioSpecifico = servizioMotoreCalcolo
                    .withServicePath("/mewskpiriskV2").getAllFrequenzaInfortuniUORischioSpec()
                    .filter(FrequenzaInfortuniUORischioSpec.UNITA_OPERATIVA.eq(unitOperativa))
                    .filter(FrequenzaInfortuniUORischioSpec.RISCHIO_SPECIFICO.eq(rischioSpecifico))
                    .filter(FrequenzaInfortuniUORischioSpec.DATA.eq(oggi))
                    .filter(FrequenzaInfortuniUORischioSpec.COMPANY_CODE.eq(country)).select()
                    .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .select().execute(destinazioneMotoreDOM);
            // .select().execute(new ErpConfigContext("destinazioneMotore"));

            for (i = 0; i < listaFRiRischioSpecifico.size(); i++) {
                fFrh = Float.valueOf(listaFRiRischioSpecifico.get(i).getValoreFRi());
            }
            ;

            // Leggo il massimo degli infortuni su rischio specifico di oggi
            List<FrequenzaInfortuniUORischioSpec> listaFRiRischioSpecifico2 = servizioMotoreCalcolo
                    .withServicePath("/mewskpiriskV2").getAllFrequenzaInfortuniUORischioSpec()
                    .filter(FrequenzaInfortuniUORischioSpec.RISCHIO_SPECIFICO.eq(rischioSpecifico))
                    .filter(FrequenzaInfortuniUORischioSpec.DATA.eq(oggi))
                    .filter(FrequenzaInfortuniUORischioSpec.COMPANY_CODE.eq(country)).select()
                    .execute(DestinationAccessor.getDestination("destinazioneMotoreDOM").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .select().execute(destinazioneMotoreDOM);
            // .select().execute(new ErpConfigContext("destinazioneMotore"));

            for (i = 0; i < listaFRiRischioSpecifico2.size(); i++) {
                if (Float.valueOf(listaFRiRischioSpecifico2.get(i).getValoreFRi()) > fFriMAX) {
                    fFriMAX = Float.valueOf(listaFRiRischioSpecifico2.get(i).getValoreFRi());
                }
            }
            ;

            // Calcolo il rapporto
            if (fFriMAX > 0) {
                fFRiOut = fFrh / (fFriMAX + 0f);
            }

        } catch (ODataException | IOException erroreLetturaServizio) {
            // ---
        }

        return fFRiOut;

    }

    // -------------------------------------------------------------------------------------

    private String getHeaderParam(HttpServletRequest request, String valore) {
        return request.getHeader(valore);
    }

    // -------------------------------------------------------------------------------------

    private List<Coefficienti> leggiTabellaCoefficientiDB() {

        // Dichiarazione dei servizi
        DefaultInSCANIndiceRischioService servizioCoefficientiCorrettivi = new DefaultInSCANIndiceRischioService();

        List<Coefficienti> listaCoefficienti = new ArrayList<>();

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

            listaCoefficienti = servizioCoefficientiCorrettivi.withServicePath("/mesafwsfactorsV2").getAllCoefficienti()
                    .filter(Coefficienti.ID_COEFF.eq("Add1IndRischioE").or(Coefficienti.ID_COEFF.eq("Add2IndRischioE"))
                            .or(Coefficienti.ID_COEFF.eq("Add2IndRischioE_EL"))
                            .or(Coefficienti.ID_COEFF.eq("Add2IndRischioE_HT"))
                            // .or(Coefficienti.ID_COEFF.eq("Add2IndRischioE_UTS"))
                            .or(Coefficienti.ID_COEFF.eq("Add2IndRischioE_MR"))
                            .or(Coefficienti.ID_COEFF.eq("Add3IndRischioE"))
                            .or(Coefficienti.ID_COEFF.eq("Add4IndRischioE"))
                            .or(Coefficienti.ID_COEFF.eq("Add5IndRischioE"))
                            .or(Coefficienti.ID_COEFF.eq("Add6IndRischioE"))
                            .or(Coefficienti.ID_COEFF.eq("PesoInfortunioEEL"))
                            .or(Coefficienti.ID_COEFF.eq("PesoInfortunioEHT"))
                            .or(Coefficienti.ID_COEFF.eq("PesoInfortunioEMR"))
                            .or(Coefficienti.ID_COEFF.eq("Add7IndRischioE"))
                            .or(Coefficienti.ID_COEFF.eq("Add8IndRischioE"))
                            .or(Coefficienti.ID_COEFF.eq("Add9IndRischioE"))
                            .or(Coefficienti.ID_COEFF.eq("Add10IndRischioE"))
                            .or(Coefficienti.ID_COEFF.eq("sogliadurata")).or(Coefficienti.ID_COEFF.eq("coeffDurataMin"))
                            .or(Coefficienti.ID_COEFF.eq("coeffDurataMax")))
                    .filter(Coefficienti.COMPANY_CODE.eq(country)).select()
                    .execute(DestinationAccessor.getDestination("destinazioneCoefficienti").asHttp()
                            .decorate(DefaultErpHttpDestination::new));
            // .select().execute(destinazioneCoefficienti);
            // .select().execute(new ErpConfigContext("destinazioneCoefficienti"));

        } catch (ODataException | IOException erroreLetturaServizio) {
            // ---
        }

        return listaCoefficienti;
    }

    private float leggiCoefficienteInternal(List<Coefficienti> tabellaCoefficienti, String chiaveRicerca,
            String country) {

        float fValoreCoefficiente = 0.00f;

        // Loop sulle righe lette da DB
        for (int i = 0; i < tabellaCoefficienti.size(); i++) {
            // Se trovo la chiave desiderata
            if (tabellaCoefficienti.get(i).getId_Coeff().equals(chiaveRicerca)
                    && tabellaCoefficienti.get(i).getCompanyCode().equals(country)) {
                // Restituisco il valore del campo
                fValoreCoefficiente = Float.valueOf(tabellaCoefficienti.get(i).getValore().toString());
            }
        }

        return fValoreCoefficiente;
    }

}
