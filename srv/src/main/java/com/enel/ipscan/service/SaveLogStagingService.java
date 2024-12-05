package com.enel.ipscan.service;

import java.util.*;

import com.enel.ipscan.constant.Constants;
import com.enel.ipscan.dto.PayloadDTO;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.datamodel.odata.helper.ExpressionFluentHelper;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.mesafwfactors.SaveLogStaging;
import vdm.services.DefaultMesafwfactorsService;

@Slf4j
public class SaveLogStagingService {
    
    public static void executeRequest(SaveLogStaging saveLog) {
        log.info("SaveLogStagingService.executeRequest - START");
        try {
            String logAccion = saveLog.getLogAccion();
            log.info("logAccion saveLog: {}", logAccion);
            String idWorksite = saveLog.getIdCantiere();
            PayloadDTO dto = new PayloadDTO(Constants.SAVE_LOG_ENDPOINT,
            saveLog.getCompanyCode(), saveLog.getMkey(), saveLog.getMd5())
                    .add("logAccion", logAccion);
            
            new Request5ROService().executeRequest(dto, idWorksite, null, null);
        } catch (Exception e) {
            log.info("SaveLogStagingService.executeRequest - ERROR: {}", e.getMessage());
        }
        log.info("SaveLogStagingService.executeRequest - END");
    }

    public static List<SaveLogStaging> readSaveLogStaging(String companyCode, ExpressionFluentHelper filterIdWorkLog) throws ODataException {
        log.info("readSaveLogStaging - filterIdWorkLog: {}", filterIdWorkLog.toString());
        List<SaveLogStaging> saveLogStagingList = new ArrayList<SaveLogStaging>();
        try {
            saveLogStagingList = new DefaultMesafwfactorsService().withServicePath("/mesafwsfactorsV2")
                    .getAllSaveLogStaging()
                    .filter(SaveLogStaging.COMPANY_CODE.eq(companyCode)).filter(filterIdWorkLog)
                    .execute(DestinationAccessor.getDestination(Constants.DEST_CAT_SERVICE_ANAG)
                            .asHttp().decorate(DefaultErpHttpDestination::new));
        } catch (Exception e) {
            log.info("Exception in retrieving Data in the db {} with message : {} ", e.getStackTrace(), e.getMessage());
            saveLogStagingList = new ArrayList<SaveLogStaging>();
            return saveLogStagingList;
        }

        return saveLogStagingList;
    }
}
