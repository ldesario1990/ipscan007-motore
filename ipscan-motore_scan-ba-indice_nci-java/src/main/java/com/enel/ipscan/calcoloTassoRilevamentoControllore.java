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
		//String tassoRilevamento_Nck_UTS = "";
		String tassoRilevamento_Nck_MR = "";
		
		// private String controllore = "";
        
    	if ( request.getParameter("controllore") != "") {
			tassoRilevamento_Nck = this.updateRilevamentoNCK(request.getParameter("controllore"), response);
			tassoRilevamento_Nck_EL = this.updateRilevamentoNCK_EL(request.getParameter("controllore"), response);
			tassoRilevamento_Nck_HT = this.updateRilevamentoNCK_HT(request.getParameter("controllore"), response);
			//tassoRilevamento_Nck_UTS = this.updateRilevamentoNCK_UTS(request.getParameter("controllore"), response);
			tassoRilevamento_Nck_MR = this.updateRilevamentoNCK_MR(request.getParameter("controllore"), response);
			
			if(tassoRilevamento_Nck == "ok" 
				&& tassoRilevamento_Nck_EL == "ok" 
					&& tassoRilevamento_Nck_HT == "ok" 
						//&& tassoRilevamento_Nck_UTS == "ok" ) {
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
	
//****************** Insert del tasso Nck Nck-E Nck-I ( senza rischio specifico) 		
	
	private String updateRilevamentoNCK(String controllore, HttpServletResponse response) {
	
		// Dichiarazione del servizio CONTROLLI
		DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();
		String sRisposta = "";
		final String sAnno  = String.valueOf( LocalDate.now().getYear() );
		
		float Nck = 0.000f;
		float NckE = 0.000f;
		float NckI = 0.000f;

		//****************** Insert del tasso Nck Nck-E Nck-I ( senza rischio specifico)
		
		try{
            //Funzione per recuperare Country e Language------
            HttpGet httpget = new HttpGet();
            //HttpClient httpClient = DestSingleton.getInstance().getHttpClient("getCompanyLangu");
            //HttpClient httpClient = HttpClientAccessor.getHttpClient(companyLanguDestination);
            HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor
                    .getDestination("getCompanyLangu")
                    .asHttp());
            HttpResponse httpresponse = httpClient.execute(httpget);
            HttpEntity entity = httpresponse.getEntity();
            String sStringaEntity = EntityUtils.toString(entity);
            JsonParser parser = new JsonParser();
            JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
            String country = oInfoResult.get("country").getAsString();
            //------------------------------------------------

			// Recupero Nck_Globale ( no rischio specifico)
            final List<ViewCalcolo_Globale_Nck> listaCalcolo_Globale_Nck = servizioControlli
                  .withServicePath("/mesafcontrolsV2")
                  .getAllViewCalcolo_Globale_Nck().select()
				  .filter(ViewCalcolo_Globale_Nck.COMPANY_CODE.eq(country))
				  .filter(ViewCalcolo_Globale_Nck.ID_CONTROLLORE.eq(controllore))
				  .filter(ViewCalcolo_Globale_Nck.ANNO.eq(sAnno))
				  .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
				  //.execute(destinazioneControlli);
				  //.execute(new ErpConfigContext("destinazioneControlli"));
				  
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
                .filter(ViewCalcolo_Nck.ID_CONTROLLORE.eq(controllore))
                .filter(ViewCalcolo_Nck.COMPANY_CODE.eq(country))
			    .filter(ViewCalcolo_Nck.ANNO.eq(sAnno))
			    .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));    
			    //.execute(destinazioneControlli);    
			    // .execute(new ErpConfigContext("destinazioneControlli"));     
			    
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
		
			indiciNC.setUser(controllore);
			indiciNC.setNCITotale(String.valueOf(Utility.roundToDecimalPosix(Nck, "8")));
			indiciNC.setNCIEnel(String.valueOf(Utility.roundToDecimalPosix(NckE, "8")));
            indiciNC.setNCIContractor(String.valueOf(Utility.roundToDecimalPosix(NckI, "8")));
            indiciNC.setCompany_code(country);			
			
			try {
                new DefaultInSCANCantieriService()
                .withServicePath("/meworksitesV2")
                .updateControllori(indiciNC)
                .modifyingEntity()
                .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                //.execute(destinazioneCantieri);
				// new DefaultInSCANCantieriService().updateControllori(indiciNC).modifyingEntity().execute(new ErpConfigContext("destinazioneCantieri"));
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
	
	private String updateRilevamentoNCK_EL(String controllore, HttpServletResponse response) {
	
		// Dichiarazione del servizio CONTROLLI
		DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();
		String sRisposta = "";
		final String sAnno  = String.valueOf( LocalDate.now().getYear() );
		
		float Nckh = 0.000f;
		float NckhI = 0.000f;
		float NckhE = 0.000f;
		
		//****************** Insert del tasso Nck Nck-E Nck-I ( senza rischio specifico)
		
		try{

            //Funzione per recuperare Country e Language------
            HttpGet httpget = new HttpGet();
            //HttpClient httpClient = DestSingleton.getInstance().getHttpClient("getCompanyLangu");
            //HttpClient httpClient = HttpClientAccessor.getHttpClient(companyLanguDestination);
            HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor
                    .getDestination("getCompanyLangu")
                    .asHttp());
            HttpResponse httpresponse = httpClient.execute(httpget);
            HttpEntity entity = httpresponse.getEntity();
            String sStringaEntity = EntityUtils.toString(entity);
            JsonParser parser = new JsonParser();
            JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
            String country = oInfoResult.get("country").getAsString();
            //------------------------------------------------

	      // Recupero Nckh_Globale ( con rischio specifico)
			final List<ViewCalcolo_Globale_Nckh> listaCalcolo_Globale_Nckh = servizioControlli
                  .withServicePath("/mesafcontrolsV2").getAllViewCalcolo_Globale_Nckh().select()
                  .filter(ViewCalcolo_Globale_Nckh.ID_CONTROLLORE.eq(controllore))
                  .filter(ViewCalcolo_Globale_Nckh.COMPANY_CODE.eq(country))
			      .filter(ViewCalcolo_Globale_Nckh.ANNO.eq(sAnno))
			      .filter(ViewCalcolo_Globale_Nckh.ID_TIPOLOGIA_RISCHIO.eq("EL"))
			      .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
			      //.execute(destinazioneControlli);
			      //.execute(new ErpConfigContext("destinazioneControlli"));
           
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
                .filter(ViewCalcolo_Nckh.ID_CONTROLLORE.eq(controllore))
                .filter(ViewCalcolo_Nckh.COMPANY_CODE.eq(country))
			    .filter(ViewCalcolo_Nckh.ANNO.eq(sAnno))
                .filter(ViewCalcolo_Nckh.ID_TIPOLOGIA_RISCHIO.eq("EL"))
                .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));   
                //.execute(destinazioneControlli);   
			    // .filter(ViewCalcolo_Nckh.ID_TIPOLOGIA_RISCHIO.eq("EL")).execute(new ErpConfigContext("destinazioneControlli"));     
			    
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
		
			indiciNCh_EL.setUser(controllore);
            indiciNCh_EL.setCodRischio("EL");		
            indiciNCh_EL.setAnno(String.valueOf(sAnno));             
            indiciNCh_EL.setNCIRischioSpecifico(String.valueOf(Utility.roundToDecimalPosix(Nckh, "8")));	
            indiciNCh_EL.setNCIRischioSpecificoE(String.valueOf(Utility.roundToDecimalPosix(NckhE, "8")));
            indiciNCh_EL.setNCIRischioSpecificoC(String.valueOf(Utility.roundToDecimalPosix(NckhI, "8")));
            indiciNCh_EL.setCompany_code(country);
            
			try {
				new DefaultInSCANCantieriService()
                        .withServicePath("/meworksitesV2").createControlloreRischioSpecifico(indiciNCh_EL)
                        .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                        //.execute(destinazioneCantieri);
				// new DefaultInSCANCantieriService().createControlloreRischioSpecifico(indiciNCh_EL).execute(new ErpConfigContext("destinazioneCantieri"));
			}
			catch (ODataException erroreUpdate) {
				erroreUpdate.printStackTrace();
				try {
					new DefaultInSCANCantieriService()
                        .withServicePath("/meworksitesV2").updateControlloreRischioSpecifico(indiciNCh_EL).modifyingEntity()
                        .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                        //.execute(destinazioneCantieri);
					// new DefaultInSCANCantieriService().updateControlloreRischioSpecifico(indiciNCh_EL).modifyingEntity().execute(new ErpConfigContext("destinazioneCantieri"));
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
    private String updateRilevamentoNCK_MR(String controllore, HttpServletResponse response) {
	
		// Dichiarazione del servizio CONTROLLI
		DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();
		
		String sRisposta = "";
		final String sAnno  = String.valueOf( LocalDate.now().getYear() );
		
		//float Nckh_UTS = 0.000f;
		float Nckh_MR = 0.000f;
		//float NckhI_UTS = 0.000f;
		float NckhI_MR = 0.000f;
		//float NckhE_UTS = 0.000f;
		float NckhE_MR = 0.000f;
		
		//****************** Insert del tasso Nck Nck-E Nck-I ( senza rischio specifico)
		
		try{

            //Funzione per recuperare Country e Language------
            HttpGet httpget = new HttpGet();
            //HttpClient httpClient = DestSingleton.getInstance().getHttpClient("getCompanyLangu");
            //HttpClient httpClient = HttpClientAccessor.getHttpClient(companyLanguDestination);
            HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor
                    .getDestination("getCompanyLangu")
                    .asHttp());
            HttpResponse httpresponse = httpClient.execute(httpget);
            HttpEntity entity = httpresponse.getEntity();
            String sStringaEntity = EntityUtils.toString(entity);
            JsonParser parser = new JsonParser();
            JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
            String country = oInfoResult.get("country").getAsString();
            //------------------------------------------------
			
	      // Recupero Nckh_Globale ( con rischio specifico)
			final List<ViewCalcolo_Globale_Nckh> listaCalcolo_Globale_Nckh = servizioControlli
                  .withServicePath("/mesafcontrolsV2").getAllViewCalcolo_Globale_Nckh().select()
                  .filter(ViewCalcolo_Globale_Nckh.ID_CONTROLLORE.eq(controllore))
                  .filter(ViewCalcolo_Globale_Nckh.COMPANY_CODE.eq(country))
			      .filter(ViewCalcolo_Globale_Nckh.ANNO.eq(sAnno))
			      //.filter(ViewCalcolo_Globale_Nckh.ID_TIPOLOGIA_RISCHIO.eq("UTS"))
			      .filter(ViewCalcolo_Globale_Nckh.ID_TIPOLOGIA_RISCHIO.eq("MR"))
			      .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
			      //.execute(destinazioneControlli);
			      //.execute(new ErpConfigContext("destinazioneControlli"));
           
            
            for (int i = 0; i < listaCalcolo_Globale_Nckh.size(); i++ ) {
				if(listaCalcolo_Globale_Nckh.get(i).getNumRispNo().equals(0)){
                  	//Nckh_UTS = 0f;
                  	Nckh_MR = 0f;
             	}else {
             		//Nckh_UTS = listaCalcolo_Globale_Nckh.get(i).getNumRispNo()/(listaCalcolo_Globale_Nckh.get(i).getNumRispSi() + listaCalcolo_Globale_Nckh.get(i).getNumRispNo() + 0f);
             		Nckh_MR = listaCalcolo_Globale_Nckh.get(i).getNumRispNo()/(listaCalcolo_Globale_Nckh.get(i).getNumRispSi() + listaCalcolo_Globale_Nckh.get(i).getNumRispNo() + 0f);
                }
             };
                 
	         // Recupero Nck_I e Nck_E  ( no rischio specifico)
			//final List<ViewCalcolo_Nckh> listaCalcolo_Nckh_UTS = servizioControlli.getAllViewCalcolo_Nckh().select()
			final List<ViewCalcolo_Nckh> listaCalcolo_Nckh_MR = servizioControlli
                .withServicePath("/mesafcontrolsV2").getAllViewCalcolo_Nckh().select()
                .filter(ViewCalcolo_Nckh.ID_CONTROLLORE.eq(controllore))
                .filter(ViewCalcolo_Nckh.COMPANY_CODE.eq(country))
				//.filter(ViewCalcolo_Nckh.ID_TIPOLOGIA_RISCHIO.eq("UTS"))
				.filter(ViewCalcolo_Nckh.ID_TIPOLOGIA_RISCHIO.eq("MR"))
                .filter(ViewCalcolo_Nckh.ANNO.eq(sAnno))
                .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));   
                //.execute(destinazioneControlli);   
			    // .filter(ViewCalcolo_Nckh.ANNO.eq(sAnno)).execute(new ErpConfigContext("destinazioneControlli"));     
			    
			//for (int i = 0; i < listaCalcolo_Nckh_UTS.size(); i++ ) {
			for (int i = 0; i < listaCalcolo_Nckh_MR.size(); i++ ) {
				//if (listaCalcolo_Nckh_UTS.get(i).getTipo().equals("I")) {
				if (listaCalcolo_Nckh_MR.get(i).getTipo().equals("I")) {
					//if(listaCalcolo_Nckh_UTS.get(i).getNumRispNo().equals(0)){
					if(listaCalcolo_Nckh_MR.get(i).getNumRispNo().equals(0)){
						//NckhI_UTS = 0f;
						NckhI_MR = 0f;
	                 }else {
						//NckhI_UTS = listaCalcolo_Nckh_UTS.get(i).getNumRispNo()/(listaCalcolo_Nckh_UTS.get(i).getNumRispSi() + listaCalcolo_Nckh_UTS.get(i).getNumRispNo() + 0f);
						NckhI_MR = listaCalcolo_Nckh_MR.get(i).getNumRispNo()/(listaCalcolo_Nckh_MR.get(i).getNumRispSi() + listaCalcolo_Nckh_MR.get(i).getNumRispNo() + 0f);
					}
				}
				//if (listaCalcolo_Nckh_UTS.get(i).getTipo().equals("E")) {
				if (listaCalcolo_Nckh_MR.get(i).getTipo().equals("E")) {
					//if(listaCalcolo_Nckh_UTS.get(i).getNumRispNo().equals(0)){
					if(listaCalcolo_Nckh_MR.get(i).getNumRispNo().equals(0)){
						//NckhE_UTS = 0f;
						NckhE_MR = 0f;
					}else {
						//NckhE_UTS = listaCalcolo_Nckh_UTS.get(i).getNumRispNo()/(listaCalcolo_Nckh_UTS.get(i).getNumRispSi() + listaCalcolo_Nckh_UTS.get(i).getNumRispNo() + 0f);
						NckhE_MR = listaCalcolo_Nckh_MR.get(i).getNumRispNo()/(listaCalcolo_Nckh_MR.get(i).getNumRispSi() + listaCalcolo_Nckh_MR.get(i).getNumRispNo() + 0f);
					}
				}
		    };
	    	
		    //--------------------------------- SALVATAGGIO DB
	
		    //ControlloreRischioSpecifico indiciNCh_UTS = new ControlloreRischioSpecifico();
		    ControlloreRischioSpecifico indiciNCh_MR = new ControlloreRischioSpecifico();
			
			//indiciNCh_UTS.setUser(String.valueOf(controllore));
			indiciNCh_MR.setUser(String.valueOf(controllore));
	        //indiciNCh_UTS.setCodRischio("UTS");
	        indiciNCh_MR.setCodRischio("MR");
	        //indiciNCh_UTS.setAnno(String.valueOf(sAnno));
	        indiciNCh_MR.setAnno(String.valueOf(sAnno));
	        //indiciNCh_UTS.setNCIRischioSpecifico(String.valueOf(Nckh_UTS));
	        indiciNCh_MR.setNCIRischioSpecifico(String.valueOf(Utility.roundToDecimalPosix(Nckh_MR, "8")));
	        //indiciNCh_UTS.setNCIRischioSpecificoE(String.valueOf(NckhE_UTS));
	        indiciNCh_MR.setNCIRischioSpecificoE(String.valueOf(Utility.roundToDecimalPosix(NckhE_MR, "8")));
	        //indiciNCh_UTS.setNCIRischioSpecificoC(String.valueOf(NckhI_UTS));
            indiciNCh_MR.setNCIRischioSpecificoC(String.valueOf(Utility.roundToDecimalPosix(NckhI_MR, "8")));
            indiciNCh_MR.setCompany_code(country);
				
			try {
				//new DefaultInSCANCantieriService().createControlloreRischioSpecifico(indiciNCh_UTS).execute(new ErpConfigContext("destinazioneCantieri"));
				new DefaultInSCANCantieriService()
                        .withServicePath("/meworksitesV2").createControlloreRischioSpecifico(indiciNCh_MR)
                        .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                        //.execute(destinazioneCantieri);
				// new DefaultInSCANCantieriService().createControlloreRischioSpecifico(indiciNCh_MR).execute(new ErpConfigContext("destinazioneCantieri"));
			}
			catch (ODataException erroreUpdate) {
				
				erroreUpdate.printStackTrace();
				try {
					//new DefaultInSCANCantieriService().updateControlloreRischioSpecifico(indiciNCh_UTS).modifyingEntity().execute(new ErpConfigContext("destinazioneCantieri"));
					new DefaultInSCANCantieriService()
                        .withServicePath("/meworksitesV2").updateControlloreRischioSpecifico(indiciNCh_MR).modifyingEntity()
                        .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                        //.execute(destinazioneCantieri);
					// new DefaultInSCANCantieriService().updateControlloreRischioSpecifico(indiciNCh_MR).modifyingEntity().execute(new ErpConfigContext("destinazioneCantieri"));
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
    
    private String updateRilevamentoNCK_HT(String controllore, HttpServletResponse response) {
	
		// Dichiarazione del servizio CONTROLLI
		DefaultInSCANControlliService servizioControlli = new DefaultInSCANControlliService();
		
		String sRisposta = "";
		final String sAnno  = String.valueOf( LocalDate.now().getYear() );
		
		float Nckh_HT = 0.000f;
		float NckhI_HT = 0.000f;
		float NckhE_HT = 0.000f;
		
		//****************** Insert del tasso Nck Nck-E Nck-I ( senza rischio specifico)
		try{

            //Funzione per recuperare Country e Language------
            HttpGet httpget = new HttpGet();
            //HttpClient httpClient = DestSingleton.getInstance().getHttpClient("getCompanyLangu");
            //HttpClient httpClient = HttpClientAccessor.getHttpClient(companyLanguDestination);
            HttpClient httpClient = HttpClientAccessor.getHttpClient(DestinationAccessor
                    .getDestination("getCompanyLangu")
                    .asHttp());
            HttpResponse httpresponse = httpClient.execute(httpget);
            HttpEntity entity = httpresponse.getEntity();
            String sStringaEntity = EntityUtils.toString(entity);
            JsonParser parser = new JsonParser();
            JsonObject oInfoResult = parser.parse(sStringaEntity).getAsJsonObject();
            String country = oInfoResult.get("country").getAsString();
            //------------------------------------------------
			
	    	// Recupero Nckh_Globale ( con rischio specifico)
	    	
			final List<ViewCalcolo_Globale_Nckh> listaCalcolo_Globale_Nckh = servizioControlli
                  .withServicePath("/mesafcontrolsV2").getAllViewCalcolo_Globale_Nckh().select()
                  .filter(ViewCalcolo_Globale_Nckh.ID_CONTROLLORE.eq(controllore))
                  .filter(ViewCalcolo_Globale_Nckh.COMPANY_CODE.eq(country))
			      .filter(ViewCalcolo_Globale_Nckh.ANNO.eq(sAnno))
			      .filter(ViewCalcolo_Globale_Nckh.ID_TIPOLOGIA_RISCHIO.eq("HT"))
			      .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
			      //.execute(destinazioneControlli);
			      //.execute(new ErpConfigContext("destinazioneControlli"));
           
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
                .filter(ViewCalcolo_Nckh.ID_CONTROLLORE.eq(controllore))
                .filter(ViewCalcolo_Nckh.COMPANY_CODE.eq(country))
			    .filter(ViewCalcolo_Nckh.ID_TIPOLOGIA_RISCHIO.eq("HT"))
			    .filter(ViewCalcolo_Nckh.ANNO.eq(sAnno))
			    .execute(DestinationAccessor
					.getDestination("destinazioneControlli")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
			    //.execute(destinazioneControlli);
			    // .execute(new ErpConfigContext("destinazioneControlli"));     
			    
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
			
			indiciNCh_HT.setUser(String.valueOf(controllore));				
	        indiciNCh_HT.setCodRischio("HT");		
	        indiciNCh_HT.setAnno(String.valueOf(sAnno));             
	        indiciNCh_HT.setNCIRischioSpecifico(String.valueOf(Utility.roundToDecimalPosix(Nckh_HT, "8")));	
	        indiciNCh_HT.setNCIRischioSpecificoE(String.valueOf(Utility.roundToDecimalPosix(NckhE_HT, "8")));
            indiciNCh_HT.setNCIRischioSpecificoC(String.valueOf(Utility.roundToDecimalPosix(NckhI_HT, "8")));
            indiciNCh_HT.setCompany_code(country);
				
			try {
				new DefaultInSCANCantieriService()
                        .withServicePath("/meworksitesV2").createControlloreRischioSpecifico(indiciNCh_HT)
                        .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                        //.execute(destinazioneCantieri);
				// new DefaultInSCANCantieriService().createControlloreRischioSpecifico(indiciNCh_HT).execute(new ErpConfigContext("destinazioneCantieri"));
			}
			catch (ODataException erroreUpdate) {
				erroreUpdate.printStackTrace();
				try {
					new DefaultInSCANCantieriService()
                            .withServicePath("/meworksitesV2").updateControlloreRischioSpecifico(indiciNCh_HT).modifyingEntity()
                            .execute(DestinationAccessor
					.getDestination("destinazioneCantieri")
					.asHttp()
                    .decorate(DefaultErpHttpDestination::new));
                            //.execute(destinazioneCantieri);
					// new DefaultInSCANCantieriService().updateControlloreRischioSpecifico(indiciNCh_HT).modifyingEntity().execute(new ErpConfigContext("destinazioneCantieri"));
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
