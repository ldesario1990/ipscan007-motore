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

import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.util.EntityUtils;

import com.enel.ipscan.utils.Utility;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.cloudplatform.connectivity.HttpClientAccessor;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import vdm.namespaces.inscancantieri.ControlloreRischioSpecifico;
// MICROSERVIZIO CANTIERI
import vdm.namespaces.inscancantieri.Controllori;
import vdm.namespaces.inscancontrolli.ViewCalcolo_Globale_Nck;
import vdm.namespaces.inscancontrolli.ViewCalcolo_Globale_Nckh;
import vdm.namespaces.inscancontrolli.ViewCalcolo_Nck;
import vdm.namespaces.inscancontrolli.ViewCalcolo_Nckh;
import vdm.services.DefaultInSCANCantieriService;
import vdm.services.DefaultInSCANControlliService;

@WebServlet("/calcoloTassoRilevamentoControllore")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class calcoloTassoRilevamentoControllore extends HttpServlet {

	private static final long serialVersionUID = 1L;
    
    // ----- DICHIARAZIONE DESTINATION
        /*final HttpDestination companyLanguDestination = DestinationAccessor
                    .getDestination("getCompanyLangu")
                    .asHttp();*/

        /*final HttpDestination destinazioneControlli = DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/

        /*final HttpDestination destinazioneCantieri = DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new);*/

	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		
		String jsonOut = "";
		
		String tassoRilevamento_Nck = "";
		String tassoRilevamento_Nck_EL = "";
		String tassoRilevamento_Nck_HT = "";
		String tassoRilevamento_Nck_MR = "";
        String sUserController = "";
        String country = this.getCountry();
        
    	if ( request.getParameter("controllore") != "") {
			sUserController = this.getUserController(request.getParameter("controllore"), country);
			tassoRilevamento_Nck = this.updateRilevamentoNCK(sUserController, response, country);
			tassoRilevamento_Nck_EL = this.updateRilevamentoNCK_EL(sUserController, response, country);
			tassoRilevamento_Nck_HT = this.updateRilevamentoNCK_HT(sUserController, response, country);
			tassoRilevamento_Nck_MR = this.updateRilevamentoNCK_MR(sUserController, response, country);
			
			if(tassoRilevamento_Nck == "ok" 
				&& tassoRilevamento_Nck_EL == "ok" 
					&& tassoRilevamento_Nck_HT == "ok" 
						&& tassoRilevamento_Nck_MR == "ok" ) {
				jsonOut = new Gson().toJson("OK");
			}
			else {
				jsonOut = new Gson().toJson("KO");
			}
		}
		else {
			jsonOut = new Gson().toJson("0");
		}
		
		response.getWriter().write(jsonOut);
		
	}

    private String getCountry() {
        String country = "";
        try{
            //Funzione per recuperare Country e Language------
            HttpGet httpget = new HttpGet();
            HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor
                    .getDestination("getCompanyLangu")
                    .asHttp());
            HttpResponse httpresponse = httpClient.execute(httpget);
            HttpEntity entity = httpresponse.getEntity();
            String sStringaEntity = EntityUtils.toString(entity);
            JsonParser parser = new JsonParser();
            JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
            country = oInfoResult.get("country").getAsString();
        }
        catch (Exception e) { }

        return country;
    }

    private String getUserController(String sIdUserController, String country) {
        String sUserController = "";
        DefaultInSCANCantieriService serviceWorksites = new DefaultInSCANCantieriService();
        try{
            final List<Controllori> listControllers = serviceWorksites
                .withServicePath("/meworksitesV2").getAllControllori().select()
                .filter(Controllori.USER.eq(sIdUserController))
                .filter(Controllori.COMPANY_CODE.eq(country))
                .execute(DestinationAccessor
                    .getDestination("destinazioneCantieri")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                
            sUserController = listControllers.get(0).getUser();
        }
        catch (ODataException error) { }
		catch (Exception e) { }
 
		return sUserController;
    }
	
//****************** Insert del tasso Nck Nck-E Nck-I ( senza rischio specifico) 		
	
	private String updateRilevamentoNCK(String sIdUserController, HttpServletResponse response, String country) {
	
		// Dichiarazione del servizio CONTROLLI
		DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();
		DefaultInSCANCantieriService serviceWorksites = new DefaultInSCANCantieriService();
		String sRisposta = "";
		final String sAnno  = String.valueOf( LocalDate.now().getYear() );
		
		float Nck = 0.000f;
		float NckE = 0.000f;
		float NckI = 0.000f;

		//****************** Insert del tasso Nck Nck-E Nck-I ( senza rischio specifico)
		
		try{
            // Recupero Nck_Globale ( no rischio specifico)
            final List<ViewCalcolo_Globale_Nck> listaCalcolo_Globale_Nck = servizioControlli
                  .withServicePath("/mesafcontrolsV2")
                  .getAllViewCalcolo_Globale_Nck().select()
				  .filter(ViewCalcolo_Globale_Nck.COMPANY_CODE.eq(country))
				  .filter(ViewCalcolo_Globale_Nck.ID_CONTROLLORE.eq(sIdUserController))
				  .filter(ViewCalcolo_Globale_Nck.ANNO.eq(sAnno))
				  .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
				  
			for (int i = 0; i < listaCalcolo_Globale_Nck.size(); i++ ) {
				if(listaCalcolo_Globale_Nck.get(i).getNumRispNo().equals(0)){
					Nck = 0f;
				}else {
					Nck = listaCalcolo_Globale_Nck.get(i).getNumRispNo()/(listaCalcolo_Globale_Nck.get(i).getNumRispSi() + listaCalcolo_Globale_Nck.get(i).getNumRispNo() + 0f);
				}
			};
                 
	         // Recupero Nck_I e Nck_E  ( no rischio specifico)
			final List<ViewCalcolo_Nck> listaCalcolo_Nck = servizioControlli
                  .withServicePath("/mesafcontrolsV2").getAllViewCalcolo_Nck().select()
                .filter(ViewCalcolo_Nck.ID_CONTROLLORE.eq(sIdUserController))
                .filter(ViewCalcolo_Nck.COMPANY_CODE.eq(country))
			    .filter(ViewCalcolo_Nck.ANNO.eq(sAnno))
			    .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));   
			    
			for (int i = 0; i < listaCalcolo_Nck.size(); i++ ) {
				if (listaCalcolo_Nck.get(i).getTipo().equals("E")) {
					if(listaCalcolo_Nck.get(i).getNumRispNo().equals(0)){
						NckE = 0f;
					}
					else {
						NckE = listaCalcolo_Nck.get(i).getNumRispNo()/(listaCalcolo_Nck.get(i).getNumRispSi() + listaCalcolo_Nck.get(i).getNumRispNo() + 0f);
					}
				}	
				else if (listaCalcolo_Nck.get(i).getTipo().equals("I")) {
					if(listaCalcolo_Nck.get(i).getNumRispNo().equals(0)){
						NckI = 0f;
	                 }
	                 else {
						NckI = listaCalcolo_Nck.get(i).getNumRispNo()/(listaCalcolo_Nck.get(i).getNumRispSi() + listaCalcolo_Nck.get(i).getNumRispNo() + 0f);
					}
					
				}
			
		    };
	    	
	    	//--------------------------------- SALVATAGGIO DB

	      	Controllori indiciNC = new Controllori();
		
			indiciNC.setUser(sIdUserController);
			indiciNC.setNCITotale(String.valueOf(Utility.roundToDecimalPosix(Nck, "8")));
			indiciNC.setNCIEnel(String.valueOf(Utility.roundToDecimalPosix(NckE, "8")));
            indiciNC.setNCIContractor(String.valueOf(Utility.roundToDecimalPosix(NckI, "8")));
            indiciNC.setCompany_code(country);			
			
			try {
                serviceWorksites.withServicePath("/meworksitesV2")
                .updateControllori(indiciNC)
                .modifyingEntity()
                .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                sRisposta = "ok" ;
			}
			catch (ODataException erroreUpdate) {
				erroreUpdate.printStackTrace();
				sRisposta = "Errore update " + erroreUpdate.getMessage();
			}

	    }
	    
	    catch (ODataException errore) { }
		catch (Exception e) { }
 
		return sRisposta;
		
	};
	
//****************** Insert del tasso Nckh Nckh-E Nckh-I ( con rischio specifico) ------ EL
	
	private String updateRilevamentoNCK_EL(String sIdUserController, HttpServletResponse response, String country) {
	
		// Dichiarazione del servizio CONTROLLI
		DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();
		DefaultInSCANCantieriService serviceWorksites = new DefaultInSCANCantieriService();
        String sRisposta = "";
		final String sAnno  = String.valueOf( LocalDate.now().getYear() );
		
		float Nckh = 0.000f;
		float NckhI = 0.000f;
		float NckhE = 0.000f;
		
		//****************** Insert del tasso Nck Nck-E Nck-I ( senza rischio specifico)
		
		try{
            // Recupero Nckh_Globale ( con rischio specifico)
			final List<ViewCalcolo_Globale_Nckh> listaCalcolo_Globale_Nckh = servizioControlli
                  .withServicePath("/mesafcontrolsV2").getAllViewCalcolo_Globale_Nckh().select()
                  .filter(ViewCalcolo_Globale_Nckh.ID_CONTROLLORE.eq(sIdUserController))
                  .filter(ViewCalcolo_Globale_Nckh.COMPANY_CODE.eq(country))
			      .filter(ViewCalcolo_Globale_Nckh.ANNO.eq(sAnno))
			      .filter(ViewCalcolo_Globale_Nckh.ID_TIPOLOGIA_RISCHIO.eq("EL"))
			      .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
           
            for (int i = 0; i < listaCalcolo_Globale_Nckh.size(); i++ ) {
				if(listaCalcolo_Globale_Nckh.get(i).getNumRispNo().equals(0)){
                  	Nckh = 0f;
             	}else {
             		Nckh = listaCalcolo_Globale_Nckh.get(i).getNumRispNo()/(listaCalcolo_Globale_Nckh.get(i).getNumRispSi() + listaCalcolo_Globale_Nckh.get(i).getNumRispNo() + 0f);
                }
             };
                 
	         // Recupero Nck_I e Nck_E  ( con rischio specifico)
			final List<ViewCalcolo_Nckh> listaCalcolo_Nckh_EL = servizioControlli
                .withServicePath("/mesafcontrolsV2").getAllViewCalcolo_Nckh().select()
                .filter(ViewCalcolo_Nckh.ID_CONTROLLORE.eq(sIdUserController))
                .filter(ViewCalcolo_Nckh.COMPANY_CODE.eq(country))
			    .filter(ViewCalcolo_Nckh.ANNO.eq(sAnno))
                .filter(ViewCalcolo_Nckh.ID_TIPOLOGIA_RISCHIO.eq("EL"))
                .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));    
			    
			for (int i = 0; i < listaCalcolo_Nckh_EL.size(); i++ ) {
				if (listaCalcolo_Nckh_EL.get(i).getTipo().equals("I")) {
					if(listaCalcolo_Nckh_EL.get(i).getNumRispNo().equals(0)){
						NckhI = 0f;
	                 }else {
						NckhI = listaCalcolo_Nckh_EL.get(i).getNumRispNo()/(listaCalcolo_Nckh_EL.get(i).getNumRispSi() + listaCalcolo_Nckh_EL.get(i).getNumRispNo() + 0f);
					}
				}
				if (listaCalcolo_Nckh_EL.get(i).getTipo().equals("E")) {
					if(listaCalcolo_Nckh_EL.get(i).getNumRispNo().equals(0)){
						NckhE = 0f;
					}else {
						NckhE = listaCalcolo_Nckh_EL.get(i).getNumRispNo()/(listaCalcolo_Nckh_EL.get(i).getNumRispSi() + listaCalcolo_Nckh_EL.get(i).getNumRispNo() + 0f);
					}
				}
		    };
	    	
	    	//--------------------------------- SALVATAGGIO DB

	      	ControlloreRischioSpecifico indiciNCh_EL = new ControlloreRischioSpecifico();
		
			indiciNCh_EL.setUser(sIdUserController);
            indiciNCh_EL.setCodRischio("EL");		
            indiciNCh_EL.setAnno(String.valueOf(sAnno));             
            indiciNCh_EL.setNCIRischioSpecifico(String.valueOf(Utility.roundToDecimalPosix(Nckh, "8")));	
            indiciNCh_EL.setNCIRischioSpecificoE(String.valueOf(Utility.roundToDecimalPosix(NckhE, "8")));
            indiciNCh_EL.setNCIRischioSpecificoC(String.valueOf(Utility.roundToDecimalPosix(NckhI, "8")));
            indiciNCh_EL.setCompany_code(country);
            
			try {
				serviceWorksites
                .withServicePath("/meworksitesV2").createControlloreRischioSpecifico(indiciNCh_EL)
                .execute(DestinationAccessor
                    .getDestination("destinazioneCantieri")
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));
			}
			catch (ODataException erroreUpdate) {
				erroreUpdate.printStackTrace();
				try {
					serviceWorksites
                    .withServicePath("/meworksitesV2").updateControlloreRischioSpecifico(indiciNCh_EL).modifyingEntity()
                    .execute(DestinationAccessor
                        .getDestination("destinazioneCantieri")
                        .asHttp()
                        .decorate(DefaultErpHttpDestination::new));
                    sRisposta = "ok" ;
				}
				catch (ODataException errore) {
					errore.printStackTrace();
					sRisposta = "ko update" ;
				}
			}
 
	    }
	    
	    catch (ODataException errore) {	}
		catch (Exception e) { }
		   
		return sRisposta;
		
	}

//****************** Insert del tasso Nckh Nckh-E Nckh-I ( con rischio specifico) ------ MR
    
    //private String updateRilevamentoNCK_UTS(String controllore, HttpServletResponse response) {
    private String updateRilevamentoNCK_MR(String sIdUserController, HttpServletResponse response, String country) {
	
		// Dichiarazione del servizio CONTROLLI
		DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();
		DefaultInSCANCantieriService serviceWorksites = new DefaultInSCANCantieriService();

		String sRisposta = "";
		final String sAnno  = String.valueOf( LocalDate.now().getYear() );
		
		float Nckh_MR = 0.000f;
		float NckhI_MR = 0.000f;
		float NckhE_MR = 0.000f;
		
		//****************** Insert del tasso Nck Nck-E Nck-I ( senza rischio specifico)
		
		try{
            // Recupero Nckh_Globale ( con rischio specifico)
			final List<ViewCalcolo_Globale_Nckh> listaCalcolo_Globale_Nckh = servizioControlli
                  .withServicePath("/mesafcontrolsV2").getAllViewCalcolo_Globale_Nckh().select()
                  .filter(ViewCalcolo_Globale_Nckh.ID_CONTROLLORE.eq(sIdUserController))
                  .filter(ViewCalcolo_Globale_Nckh.COMPANY_CODE.eq(country))
			      .filter(ViewCalcolo_Globale_Nckh.ANNO.eq(sAnno))
			      .filter(ViewCalcolo_Globale_Nckh.ID_TIPOLOGIA_RISCHIO.eq("MR"))
			      .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
           
            
            for (int i = 0; i < listaCalcolo_Globale_Nckh.size(); i++ ) {
				if(listaCalcolo_Globale_Nckh.get(i).getNumRispNo().equals(0)){
                  	Nckh_MR = 0f;
             	}else {
             		Nckh_MR = listaCalcolo_Globale_Nckh.get(i).getNumRispNo()/(listaCalcolo_Globale_Nckh.get(i).getNumRispSi() + listaCalcolo_Globale_Nckh.get(i).getNumRispNo() + 0f);
                }
             };
                 
	         // Recupero Nck_I e Nck_E  ( no rischio specifico)
			//final List<ViewCalcolo_Nckh> listaCalcolo_Nckh_UTS = servizioControlli.getAllViewCalcolo_Nckh().select()
			final List<ViewCalcolo_Nckh> listaCalcolo_Nckh_MR = servizioControlli
                .withServicePath("/mesafcontrolsV2").getAllViewCalcolo_Nckh().select()
                .filter(ViewCalcolo_Nckh.ID_CONTROLLORE.eq(sIdUserController))
                .filter(ViewCalcolo_Nckh.COMPANY_CODE.eq(country))
				.filter(ViewCalcolo_Nckh.ID_TIPOLOGIA_RISCHIO.eq("MR"))
                .filter(ViewCalcolo_Nckh.ANNO.eq(sAnno))
                .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));

			for (int i = 0; i < listaCalcolo_Nckh_MR.size(); i++ ) {
				if (listaCalcolo_Nckh_MR.get(i).getTipo().equals("I")) {
					if(listaCalcolo_Nckh_MR.get(i).getNumRispNo().equals(0)){
						NckhI_MR = 0f;
	                 }else {
						NckhI_MR = listaCalcolo_Nckh_MR.get(i).getNumRispNo()/(listaCalcolo_Nckh_MR.get(i).getNumRispSi() + listaCalcolo_Nckh_MR.get(i).getNumRispNo() + 0f);
					}
				}
				if (listaCalcolo_Nckh_MR.get(i).getTipo().equals("E")) {
					if(listaCalcolo_Nckh_MR.get(i).getNumRispNo().equals(0)){
						NckhE_MR = 0f;
					}else {
						NckhE_MR = listaCalcolo_Nckh_MR.get(i).getNumRispNo()/(listaCalcolo_Nckh_MR.get(i).getNumRispSi() + listaCalcolo_Nckh_MR.get(i).getNumRispNo() + 0f);
					}
				}
		    };
	    	
		    //--------------------------------- SALVATAGGIO DB
	
		    ControlloreRischioSpecifico indiciNCh_MR = new ControlloreRischioSpecifico();
			
			indiciNCh_MR.setUser(String.valueOf(sIdUserController));
	        indiciNCh_MR.setCodRischio("MR");
	        indiciNCh_MR.setAnno(String.valueOf(sAnno));
	        indiciNCh_MR.setNCIRischioSpecifico(String.valueOf(Utility.roundToDecimalPosix(Nckh_MR, "8")));
	        indiciNCh_MR.setNCIRischioSpecificoE(String.valueOf(Utility.roundToDecimalPosix(NckhE_MR, "8")));
	        indiciNCh_MR.setNCIRischioSpecificoC(String.valueOf(Utility.roundToDecimalPosix(NckhI_MR, "8")));
            indiciNCh_MR.setCompany_code(country);
				
			try {
				serviceWorksites
                .withServicePath("/meworksitesV2").createControlloreRischioSpecifico(indiciNCh_MR)
                .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
			}
			catch (ODataException erroreUpdate) {
				
				erroreUpdate.printStackTrace();
				try {
					serviceWorksites
                    .withServicePath("/meworksitesV2").updateControlloreRischioSpecifico(indiciNCh_MR).modifyingEntity()
                    .execute(DestinationAccessor
                        .getDestination("destinazioneCantieri")
                        .asHttp()
                        .decorate(DefaultErpHttpDestination::new));
                    sRisposta = "ok" ;
				}
				catch (ODataException errore) {
					errore.printStackTrace();
					sRisposta = "ko update" ;
				}
			}
			
	    }
	    catch (ODataException errore) { }
		catch (Exception e) { }
		   
		return sRisposta;
		
	}

//****************** Insert del tasso Nckh Nckh-E Nckh-I ( con rischio specifico) ------ HT
    
    private String updateRilevamentoNCK_HT(String sIdUserController, HttpServletResponse response, String country) {
	
		// Dichiarazione del servizio CONTROLLI
		DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();
		DefaultInSCANCantieriService serviceWorksites = new DefaultInSCANCantieriService();

		String sRisposta = "";
		final String sAnno  = String.valueOf( LocalDate.now().getYear() );
		
		float Nckh_HT = 0.000f;
		float NckhI_HT = 0.000f;
		float NckhE_HT = 0.000f;
		
		//****************** Insert del tasso Nck Nck-E Nck-I ( senza rischio specifico)
		try{
            // Recupero Nckh_Globale ( con rischio specifico)
			final List<ViewCalcolo_Globale_Nckh> listaCalcolo_Globale_Nckh = servizioControlli
                  .withServicePath("/mesafcontrolsV2").getAllViewCalcolo_Globale_Nckh().select()
                  .filter(ViewCalcolo_Globale_Nckh.ID_CONTROLLORE.eq(sIdUserController))
                  .filter(ViewCalcolo_Globale_Nckh.COMPANY_CODE.eq(country))
			      .filter(ViewCalcolo_Globale_Nckh.ANNO.eq(sAnno))
			      .filter(ViewCalcolo_Globale_Nckh.ID_TIPOLOGIA_RISCHIO.eq("HT"))
			      .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
           
            for (int i = 0; i < listaCalcolo_Globale_Nckh.size(); i++ ) {
				if(listaCalcolo_Globale_Nckh.get(i).getNumRispNo().equals(0)){
                  	Nckh_HT = 0f;
             	}
             	else {
             		Nckh_HT = listaCalcolo_Globale_Nckh.get(i).getNumRispNo()/(listaCalcolo_Globale_Nckh.get(i).getNumRispSi() + listaCalcolo_Globale_Nckh.get(i).getNumRispNo() + 0f);
                }
             };
                 
	         // Recupero Nck_I e Nck_E  ( no rischio specifico)
	         
			final List<ViewCalcolo_Nckh> listaCalcolo_Nckh_HT = servizioControlli
                .withServicePath("/mesafcontrolsV2").getAllViewCalcolo_Nckh().select()
                //.filter(ViewCalcolo_Nckh.ID_CONTROLLORE.eq(controllore))
                .filter(ViewCalcolo_Nckh.ID_CONTROLLORE.eq(sIdUserController))
                .filter(ViewCalcolo_Nckh.COMPANY_CODE.eq(country))
			    .filter(ViewCalcolo_Nckh.ID_TIPOLOGIA_RISCHIO.eq("HT"))
			    .filter(ViewCalcolo_Nckh.ANNO.eq(sAnno))
			    .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));   
			    
			for (int i = 0; i < listaCalcolo_Nckh_HT.size(); i++ ) {
				if (listaCalcolo_Nckh_HT.get(i).getTipo().equals("I")) {
					if(listaCalcolo_Nckh_HT.get(i).getNumRispNo().equals(0)){
						NckhI_HT = 0f;
	                 }else {
						NckhI_HT = listaCalcolo_Nckh_HT.get(i).getNumRispNo()/(listaCalcolo_Nckh_HT.get(i).getNumRispSi() + listaCalcolo_Nckh_HT.get(i).getNumRispNo() + 0f);
					}
				}
				if (listaCalcolo_Nckh_HT.get(i).getTipo().equals("E")) {
					if(listaCalcolo_Nckh_HT.get(i).getNumRispNo().equals(0)){
						NckhE_HT = 0f;
					}else {
						NckhE_HT = listaCalcolo_Nckh_HT.get(i).getNumRispNo()/(listaCalcolo_Nckh_HT.get(i).getNumRispSi() + listaCalcolo_Nckh_HT.get(i).getNumRispNo() + 0f);
					}
				}
		    };
	    	
		    //--------------------------------- SALVATAGGIO DB
	
		    ControlloreRischioSpecifico indiciNCh_HT = new ControlloreRischioSpecifico();
			
			indiciNCh_HT.setUser(String.valueOf(sIdUserController));				
	        indiciNCh_HT.setCodRischio("HT");		
	        indiciNCh_HT.setAnno(String.valueOf(sAnno));             
	        indiciNCh_HT.setNCIRischioSpecifico(String.valueOf(Utility.roundToDecimalPosix(Nckh_HT, "8")));	
	        indiciNCh_HT.setNCIRischioSpecificoE(String.valueOf(Utility.roundToDecimalPosix(NckhE_HT, "8")));
            indiciNCh_HT.setNCIRischioSpecificoC(String.valueOf(Utility.roundToDecimalPosix(NckhI_HT, "8")));
            indiciNCh_HT.setCompany_code(country);
				
			try {
				serviceWorksites
                .withServicePath("/meworksitesV2").createControlloreRischioSpecifico(indiciNCh_HT)
                .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
			}
			catch (ODataException erroreUpdate) {
				erroreUpdate.printStackTrace();
				try {
					serviceWorksites
                    .withServicePath("/meworksitesV2").updateControlloreRischioSpecifico(indiciNCh_HT).modifyingEntity()
                    .execute(DestinationAccessor
                        .getDestination("destinazioneCantieri")
                        .asHttp()
                        .decorate(DefaultErpHttpDestination::new));
					sRisposta = "ok" ;
				}
				catch (ODataException errore) {
					errore.printStackTrace();
					sRisposta = "ko update" ;
				}
			}
 
	    }
	    
	    catch (ODataException errore) { }
		catch (Exception e) { }
		   
		return sRisposta;
		
	}

}
