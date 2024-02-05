package com.enel.ipscan.service;

import java.time.LocalDateTime;
import java.time.chrono.ChronoLocalDateTime;
import java.util.ArrayList;
import java.util.List;

import javax.servlet.annotation.HttpConstraint;
import javax.servlet.annotation.ServletSecurity;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.enel.ipscan.constant.Constants;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.inscancontrolli.Controllo;
import vdm.namespaces.inscancontrolli.CorrectiveActions;
import vdm.namespaces.inscancontrolli.RelControlCorrectiveActions;
import vdm.services.DefaultInSCANControlliService;

@WebServlet("/correctiveActionsDelayed")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
@Slf4j
public class CorrectiveActionsDelayed extends HttpServlet {

    private static final long serialVersionUID = 1L;

    protected void doGet(HttpServletRequest request, HttpServletResponse response) {

        log.info("Start CorrectiveActionsDelayed service");
		
		String country = request.getParameter("company");
        log.info("Country request parameter {}", country);

        
        DefaultInSCANControlliService controlliService = new DefaultInSCANControlliService();
        List<CorrectiveActions> listCorrectiveActions = new ArrayList<>();
        
        try {

            listCorrectiveActions = controlliService
            .withServicePath("/v2/odata/v4/CatalogServiceCCO/")
            .getAllCorrectiveActions()
			.filter(CorrectiveActions.COMPANY_CODE.eq(country))
            .filter(CorrectiveActions.STATE.eq(Constants.STATE_IC))
			.execute(DestinationAccessor
                    .getDestination(Constants.DEST_CAT_SERVICE_CCO)
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));

            log.info("ControlliService listCorrectiveActions size {}", listCorrectiveActions.size());

            listCorrectiveActions.forEach(ac -> {
                LocalDateTime today = LocalDateTime.now();
                if (today.isAfter((ChronoLocalDateTime<?>) ac.getDueDate())) {
                    log.info("AC Delayed {}", ac);
                    ac.setState(Constants.STATE_IR);
                try {
                    controlliService.withServicePath("/v2/odata/v4/CatalogServiceCCO/")
                            .updateCorrectiveActions(ac)
                            .execute(DestinationAccessor
                    .getDestination(Constants.DEST_CAT_SERVICE_CCO)
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));

                    } catch (ODataException e) {
                        throw new RuntimeException(e);
                    }

                try {
                    List<RelControlCorrectiveActions> listCorrectiveActionsControls = controlliService.withServicePath("/v2/odata/v4/CatalogServiceCCO/")
                            .getAllRelControlCorrectiveActions()
                            .filter(RelControlCorrectiveActions.COMPANY_CODE.eq(country))
                            .filter(RelControlCorrectiveActions.ID_CORR_ACT.eq(ac.getIdCorrAct()))
                            .execute(DestinationAccessor
                    .getDestination(Constants.DEST_CAT_SERVICE_CCO)
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));

                    String id_controllo = listCorrectiveActionsControls.get(0).getId_controllo();

                    List<Controllo> listControllo = controlliService.withServicePath("/v2/odata/v4/CatalogServiceCCO/")
                            .getAllControllo()
                            .filter(Controllo.COMPANY_CODE.eq(country))
                            .filter(Controllo.ID_CONTROLLO.eq(id_controllo))
                            .execute(DestinationAccessor
                    .getDestination(Constants.DEST_CAT_SERVICE_CCO)
                    .asHttp()
                    .decorate(DefaultErpHttpDestination::new));

                    Controllo controlloupdate = listControllo.get(0);
                    controlloupdate.setCountAC_IC(controlloupdate.getCountAC_IC() - 1);
                    controlloupdate.setCountAC_IR(controlloupdate.getCountAC_IR() + 1);

                    try {
                        controlliService.withServicePath("/v2/odata/v4/CatalogServiceCCO/")
                                .updateControllo(controlloupdate)
                                .execute(DestinationAccessor
                        .getDestination(Constants.DEST_CAT_SERVICE_CCO)
                        .asHttp()
                        .decorate(DefaultErpHttpDestination::new));
    
                        } catch (ODataException e) {
                            throw new RuntimeException(e);
                        }

                    } catch (ODataException e) {
                        throw new RuntimeException(e);
                    }    

                }
            });

            log.info("End CorrectiveActionsDelayed service");

        } catch(ODataException oDataException) {

			log.error("ODataException in {} with message : {}", oDataException.getStackTrace(), oDataException.getMessage());

        }    
    }
}
