package com.enel.ipscan.service;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

import com.enel.ipscan.constant.Constants;
import com.enel.ipscan.dto.PayloadDTO;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.datamodel.odata.helper.ExpressionFluentHelper;
import com.sap.cloud.sdk.datamodel.odata.helper.Order;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.mebusinesspartner.SuppliersHeader;
import vdm.namespaces.mesafwfactors.FinalizarActuacionStaging;
import vdm.services.DefaultMesafwfactorsService;

@Slf4j
public class FinalizarActuacionStagingService {
    
    public static void executeRequest(FinalizarActuacionStaging finalizarActuacion, List<SuppliersHeader> suppliersHeader) {
        log.info("FinalizarActuacionStagingService.executeRequest - START");
        try {
            String newCui = null;
            if (!suppliersHeader.isEmpty() && null != finalizarActuacion.getVatNumber() && !finalizarActuacion.getVatNumber().equals("")) {
                List<SuppliersHeader> filteredTempSuppliersHeader = suppliersHeader.stream()
                        .filter(obj -> obj.getTAX_NUMBER_1().equals(finalizarActuacion.getVatNumber()))
                        .collect(Collectors.toList());
                if (!filteredTempSuppliersHeader.isEmpty()) {
                    SuppliersHeader suppliersHeaderFiltered = filteredTempSuppliersHeader.get(0);
                    newCui = suppliersHeaderFiltered.getVENDOR_MASTER_DATA_CODE();
                }
            }
            String infoString = new String(finalizarActuacion.getInfo(), StandardCharsets.UTF_8);
            log.info("infoString finalizarActuacion: {}", infoString);
            JsonObject jsonObjectInfo = JsonParser.parseString(infoString).getAsJsonObject();
            jsonObjectInfo.addProperty(Constants.CUI, newCui);
            String infoStringModifiedTemp = jsonObjectInfo.toString();
            byte[] utf8Bytes = infoStringModifiedTemp.getBytes(StandardCharsets.UTF_8);
            String infoStringModified = new String(utf8Bytes, StandardCharsets.UTF_8);
            log.info("infoStringModified finalizarActuacion: {}", infoStringModified);
            String idWorksite = finalizarActuacion.getIdCantiere();
            PayloadDTO dto = new PayloadDTO(Constants.FINALIZAR_ACTUATION_ENDPOINT,
                    finalizarActuacion.getCompanyCode(), finalizarActuacion.getMkey(), finalizarActuacion.getMd5())
                    .add("info", infoStringModified);
            
            new Request5ROService().executeRequest(dto, idWorksite, finalizarActuacion, newCui);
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
                    .getAllFinalizarActuacionStaging().orderBy(FinalizarActuacionStaging.DATA, Order.DESC)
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

    public static void updateFinalizarActuacionStaging(FinalizarActuacionStaging finalizarActuacion, String responseBody, String newCui) throws ODataException {
        if (null == responseBody) {
            finalizarActuacion.setSent("X");
            log.info("newCui finalizarActuacion: {}", newCui);
            if (null != newCui && !newCui.equals("")) {
                finalizarActuacion.setCui(newCui);
            } else {
                finalizarActuacion.setCui(Constants.NA);
            }
        } else {
            finalizarActuacion.setSent("N");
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
