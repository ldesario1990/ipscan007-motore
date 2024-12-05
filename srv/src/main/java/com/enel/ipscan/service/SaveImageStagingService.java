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
                    PayloadDTO dto = new PayloadDTO(Constants.SAVE_IMAGE_ENDPOINT,
                    saveImage.getCompanyCode(), saveImage.getMkey(), saveImage.getMd5())
                            .add("nomPhoto", nomPhoto)
                            .add("picBase64", picBase64);
                    
                    new Request5ROService().executeRequest(dto, idWorksite, null, null);
                }
            } else {
                log.info("SaveImageStagingService.executeRequest - saveImages is empty");
            }
        } catch (Exception e) {
            log.info("SaveImageStagingService.executeRequest - ERROR: {}", e.getMessage());
        }
        log.info("SaveImageStagingService.executeRequest - END");
    }

    public static Long readSaveImageStagingCount(String companyCode, ExpressionFluentHelper filterIdWorkImage) throws ODataException {
        return new DefaultMesafwfactorsService().withServicePath("/mesafwsfactorsV2")
                .getAllSaveImageStaging().filter(SaveImageStaging.COMPANY_CODE.eq(companyCode))
                .filter(filterIdWorkImage).count()
                .execute(DestinationAccessor.getDestination(Constants.DEST_CAT_SERVICE_ANAG)
                        .asHttp().decorate(DefaultErpHttpDestination::new));
    }

    public static List<SaveImageStaging> readSaveImageStaging(String companyCode, ExpressionFluentHelper filterIdWorkImage, Long countImageStaging) throws ODataException {
        log.info("readSaveImageStaging - filterIdWorkImage: {}", filterIdWorkImage.toString());

        Integer topQueriesStagingImage = Integer.parseInt(System.getenv("TOP_STAGING_IMAGE"));
        Integer countQueriesStagingImage = countImageStaging != null ? countImageStaging.intValue() : 0;
        Integer queries = countQueriesStagingImage / topQueriesStagingImage;
        Integer delta = countQueriesStagingImage % topQueriesStagingImage;
        if (delta != 0) {
            queries++;
        }

        List<SaveImageStaging> saveImageStagingList = new ArrayList<SaveImageStaging>();
        for (Integer h = 0; h < queries; h++) {
            List<SaveImageStaging> tempSaveImageStagingList = new ArrayList<SaveImageStaging>();
            try {
                tempSaveImageStagingList = new DefaultMesafwfactorsService().withServicePath("/mesafwsfactorsV2")
                        .getAllSaveImageStaging()
                        .filter(SaveImageStaging.COMPANY_CODE.eq(companyCode)).filter(filterIdWorkImage)
                        .skip(h * topQueriesStagingImage).top(topQueriesStagingImage)
                        .execute(DestinationAccessor.getDestination(Constants.DEST_CAT_SERVICE_ANAG)
                                .asHttp().decorate(DefaultErpHttpDestination::new));
            } catch (Exception e) {
                log.info("Exception in retrieving Data in the db {} with message : {} ", e.getStackTrace(), e.getMessage());
                tempSaveImageStagingList = new ArrayList<SaveImageStaging>();
                return saveImageStagingList;
            }
            saveImageStagingList.addAll(tempSaveImageStagingList);
        }

        return saveImageStagingList;
    }
}
