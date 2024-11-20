package com.enel.ipscan.service;

import java.util.*;

import com.enel.ipscan.constant.Constants;
import com.enel.ipscan.dto.PayloadDTO;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.datamodel.odata.helper.ExpressionFluentHelper;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.mesafwfactors.SaveJsonStaging;
import vdm.services.DefaultMesafwfactorsService;

@Slf4j
public class SaveJsonStagingService {

    public static void executeRequest(SaveJsonStaging saveJson) {
        log.info("SaveJsonStagingService.executeRequest - START");
        try {
            String infoString = new String(saveJson.getInfo(), "UTF-8");
            log.info("infoString saveJson: {}", infoString);
            String idWorksite = saveJson.getIdCantiere();
            PayloadDTO dto = new PayloadDTO(Constants.SAVE_JSON_ENDPOINT,
                    saveJson.getCompanyCode(), saveJson.getMkey(), saveJson.getMd5())
                    .add("info", infoString);
            
            new Request5ROService().executeRequest(dto, idWorksite, null);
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
