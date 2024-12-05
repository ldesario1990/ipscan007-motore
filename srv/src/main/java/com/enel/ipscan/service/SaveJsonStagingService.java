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
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.mebusinesspartner.SuppliersHeader;
import vdm.namespaces.mesafwfactors.SaveJsonStaging;
import vdm.services.DefaultMesafwfactorsService;

@Slf4j
public class SaveJsonStagingService {

    public static void executeRequest(SaveJsonStaging saveJson, List<SuppliersHeader> suppliersHeader) {
        log.info("SaveJsonStagingService.executeRequest - START");
        try {
            String newCui = null;
            if (!suppliersHeader.isEmpty() && null != saveJson.getVatNumber() && !saveJson.getVatNumber().equals("")) {
                List<SuppliersHeader> filteredTempSuppliersHeader = suppliersHeader.stream()
                        .filter(obj -> obj.getTAX_NUMBER_1().equals(saveJson.getVatNumber()))
                        .collect(Collectors.toList());
                if (!filteredTempSuppliersHeader.isEmpty()) {
                    SuppliersHeader suppliersHeaderFiltered = filteredTempSuppliersHeader.get(0);
                    newCui = suppliersHeaderFiltered.getVENDOR_MASTER_DATA_CODE();
                }
            }
            String infoString = new String(saveJson.getInfo(), StandardCharsets.UTF_8);
            log.info("infoString saveJson: {}", infoString);
            JsonObject jsonObjectInfo = JsonParser.parseString(infoString).getAsJsonObject();
            jsonObjectInfo.addProperty(Constants.CUI, newCui);
            String infoStringModifiedTemp = jsonObjectInfo.toString();
            byte[] utf8Bytes = infoStringModifiedTemp.getBytes(StandardCharsets.UTF_8);
            String infoStringModified = new String(utf8Bytes, StandardCharsets.UTF_8);
            log.info("infoStringModified saveJson: {}", infoStringModified);
            String idWorksite = saveJson.getIdCantiere();
            PayloadDTO dto = new PayloadDTO(Constants.SAVE_JSON_ENDPOINT,
                    saveJson.getCompanyCode(), saveJson.getMkey(), saveJson.getMd5())
                    .add("info", infoStringModified);
            
            new Request5ROService().executeRequest(dto, idWorksite, null, null);
        } catch (Exception e) {
            log.info("SaveJsonStagingService.executeRequest - ERROR: {}", e.getMessage());
        }
        log.info("SaveJsonStagingService.executeRequest - END");
    }

    public static List<SaveJsonStaging> readSaveJsonStaging(String companyCode, ExpressionFluentHelper filterIdWorkJson) throws ODataException {
        log.info("readSaveJsonStaging - filterIdWorkJson: {}", filterIdWorkJson.toString());
        List<SaveJsonStaging> saveJsonStagingList = new ArrayList<SaveJsonStaging>();
        try {
            saveJsonStagingList = new DefaultMesafwfactorsService().withServicePath("/mesafwsfactorsV2")
                    .getAllSaveJsonStaging()
                    .filter(SaveJsonStaging.COMPANY_CODE.eq(companyCode)).filter(filterIdWorkJson)
                    .execute(DestinationAccessor.getDestination(Constants.DEST_CAT_SERVICE_ANAG)
                            .asHttp().decorate(DefaultErpHttpDestination::new));
        } catch (Exception e) {
            log.info("Exception in retrieving Data in the db {} with message : {} ", e.getStackTrace(), e.getMessage());
            saveJsonStagingList = new ArrayList<SaveJsonStaging>();
            return saveJsonStagingList;
        }

        return saveJsonStagingList;
    }
}
