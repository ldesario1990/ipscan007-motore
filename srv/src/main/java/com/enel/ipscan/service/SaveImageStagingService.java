package com.enel.ipscan.service;

import java.util.*;

import com.enel.ipscan.constant.Constants;
import com.enel.ipscan.dto.PayloadDTO;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.datamodel.odata.helper.ExpressionFluentHelper;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.mesafwfactors.SaveImageStaging;
import vdm.services.DefaultMesafwfactorsService;

@Slf4j
public class SaveImageStagingService {
    
    public static void executeRequest(List<SaveImageStaging> saveImages) {
        log.info("SaveImageStagingService.executeRequest - START");
        try {
            if (!saveImages.isEmpty()) {
                for (SaveImageStaging saveImage : saveImages) {
                    String nomPhoto = saveImage.getNomPhoto();
                    log.info("nomPhoto saveImage: {}", nomPhoto);
                    String idWorksite = saveImage.getIdCantiere();
                    String picBase64 = Base64.getEncoder().encodeToString(saveImage.getPicBase64());
                    log.info("picBase64 saveImage: {}", picBase64);
                    PayloadDTO dto = new PayloadDTO(Constants.SAVE_IMAGE_ENDPOINT,
                    saveImage.getCompanyCode(), saveImage.getMkey(), saveImage.getMd5())
                            .add("nomPhoto", nomPhoto)
                            .add("picBase64", picBase64);
                    
                    new Request5ROService().executeRequest(dto, idWorksite);
                }
            } else {
                log.info("SaveImageStagingService.executeRequest - saveImages is empty");
            }
        } catch (Exception e) {
            log.info("SaveImageStagingService.executeRequest - ERROR: {}", e.getMessage());
        }
        log.info("SaveImageStagingService.executeRequest - END");
    }

    public static List<SaveImageStaging> readSaveImageStaging(String companyCode, ExpressionFluentHelper filterIdWorkImage) throws ODataException {
        return new DefaultMesafwfactorsService().withServicePath("/mesafwsfactorsV2")
                .getAllSaveImageStaging()
                .filter(SaveImageStaging.COMPANY_CODE.eq(companyCode)).filter(filterIdWorkImage)
                .execute(DestinationAccessor.getDestination(Constants.DEST_CAT_SERVICE_ANAG)
                        .asHttp().decorate(DefaultErpHttpDestination::new));
    }
}
