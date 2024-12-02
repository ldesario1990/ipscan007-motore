package com.enel.ipscan.service;

import java.util.*;

import com.enel.ipscan.constant.Constants;
import com.enel.ipscan.dto.PayloadDTO;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.datamodel.odata.helper.ExpressionFluentHelper;
import com.sap.cloud.sdk.datamodel.odata.helper.Order;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.mesafwfactors.FinalizarActuacionStaging;
import vdm.services.DefaultMesafwfactorsService;

@Slf4j
public class FinalizarActuacionStagingService {
    
    public static void executeRequest(FinalizarActuacionStaging finalizarActuacion) {
        log.info("FinalizarActuacionStagingService.executeRequest - START");
        try {
            String infoString = new String(finalizarActuacion.getInfo(), "UTF-8");
            String idWorksite = finalizarActuacion.getIdCantiere();
            log.info("infoString finalizarActuacion: {}", infoString);
            PayloadDTO dto = new PayloadDTO(Constants.FINALIZAR_ACTUATION_ENDPOINT,
                    finalizarActuacion.getCompanyCode(), finalizarActuacion.getMkey(), finalizarActuacion.getMd5())
                    .add("info", infoString);
            
            new Request5ROService().executeRequest(dto, idWorksite, finalizarActuacion);
        } catch (Exception e) {
            log.info("FinalizarActuacionStagingService.executeRequest - ERROR: {}", e.getMessage());
        }
        log.info("FinalizarActuacionStagingService.executeRequest - END");
    }

    public static Long readFinalizarActuacionStagingCount(ExpressionFluentHelper<FinalizarActuacionStaging> totalFilter) throws ODataException {
        return new DefaultMesafwfactorsService().withServicePath("/mesafwsfactorsV2")
                .getAllFinalizarActuacionStaging().filter(totalFilter).count()
                .execute(DestinationAccessor.getDestination(Constants.DEST_CAT_SERVICE_ANAG)
                        .asHttp().decorate(DefaultErpHttpDestination::new));
    }

    public static List<FinalizarActuacionStaging> readFinalizarActuacionStaging(ExpressionFluentHelper<FinalizarActuacionStaging> totalFilter, Integer h, Integer topQueriesStaging) throws ODataException {
        List<FinalizarActuacionStaging> finalizarActuacionStagingList = new ArrayList<FinalizarActuacionStaging>();
        try {
            finalizarActuacionStagingList = new DefaultMesafwfactorsService().withServicePath("/mesafwsfactorsV2")
                    .getAllFinalizarActuacionStaging().orderBy(FinalizarActuacionStaging.DATA, Order.ASC)
                    .filter(totalFilter).skip(h * topQueriesStaging).top(topQueriesStaging)
                    .execute(DestinationAccessor.getDestination(Constants.DEST_CAT_SERVICE_ANAG)
                            .asHttp().decorate(DefaultErpHttpDestination::new));
        } catch (Exception e) {
            log.info("Exception in retrieving Data in the db {} with message : {} ", e.getStackTrace(), e.getMessage());
            finalizarActuacionStagingList = new ArrayList<FinalizarActuacionStaging>();
            return finalizarActuacionStagingList;
        }
        return finalizarActuacionStagingList;
    }

    public static void updateFinalizarActuacionStaging(FinalizarActuacionStaging finalizarActuacion, String responseBody) throws ODataException {
        if (null == responseBody) {
            finalizarActuacion.setSent("X");
        } else {
            finalizarActuacion.setErrormsg(responseBody);
        }
        try {
            new DefaultMesafwfactorsService().withServicePath("/mesafwsfactorsV2")
                .updateFinalizarActuacionStaging(finalizarActuacion)
                .execute(DestinationAccessor.getDestination(Constants.DEST_CAT_SERVICE_ANAG)
                        .asHttp().decorate(DefaultErpHttpDestination::new));
        } catch (Exception e) {
            log.info("Exception in update Data in the db {} with message : {} ", e.getStackTrace(), e.getMessage());
        }
    }
}
