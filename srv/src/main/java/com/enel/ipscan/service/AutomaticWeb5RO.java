package com.enel.ipscan.service;

import java.util.*;
import java.util.stream.Collectors;

import com.sap.cloud.sdk.datamodel.odata.helper.ExpressionFluentHelper;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.mesafwfactors.FinalizarActuacionStaging;
import vdm.namespaces.mesafwfactors.SaveImageStaging;
import vdm.namespaces.mesafwfactors.SaveJsonStaging;
import vdm.namespaces.mesafwfactors.SaveLogStaging;

@Slf4j
public class AutomaticWeb5RO {

    public void automaticDispatch5RO (String companyCode) {
        log.info("START - automaticDispatch5RO");

        log.info("automaticDispatch5RO - companyCode: {}", companyCode);
        ExpressionFluentHelper<FinalizarActuacionStaging> totalFilter = FinalizarActuacionStaging.COMPANY_CODE.eq(companyCode);
        totalFilter = totalFilter.and(FinalizarActuacionStaging.SENT.eq(""));
        totalFilter = totalFilter.and(FinalizarActuacionStaging.COMPANY_CODE.ne(""));

        log.info("automaticDispatch5RO - totalFilter: {}", totalFilter.toString());

        try {            
            Long countFinalizarActuacion = FinalizarActuacionStagingService.readFinalizarActuacionStagingCount(totalFilter);
            log.info("countFinalizarActuacion: {}", countFinalizarActuacion);
            Integer topQueriesStaging = Integer.parseInt(System.getenv("TOP_STAGING"));
            Integer countQueriesStaging = countFinalizarActuacion != null ? countFinalizarActuacion.intValue() : 0;
            Integer queries = countQueriesStaging / topQueriesStaging;
            Integer delta = countQueriesStaging % topQueriesStaging;
            if (delta != 0) {
                queries++;
            }
            log.info("automaticDispatch5RO - queries: {}", queries);

            for (Integer h = 0; h < queries; h++) {
                List<FinalizarActuacionStaging> tempFinalizarActuacionStaging = FinalizarActuacionStagingService.readFinalizarActuacionStaging(totalFilter, h, topQueriesStaging);

                log.info("automaticDispatch5RO - tempFinalizarActuacionStaging.size(): {}", tempFinalizarActuacionStaging.size());
                
                if (!tempFinalizarActuacionStaging.isEmpty()) {
                    List<String> listIdWorksitesTemp = new ArrayList<String>();
                    for (FinalizarActuacionStaging singleActuacion : tempFinalizarActuacionStaging) {
                        String idWorksiteActuacion = singleActuacion.getIdCantiere();
                        listIdWorksitesTemp.add(idWorksiteActuacion);
                    }
                    //Rimozione duplicati
                    List<String> listIdWorksites = new ArrayList<String>();
                    listIdWorksites.addAll(new LinkedHashSet<String>(listIdWorksitesTemp));
                    //Costruzione Filtri
                    Optional<ExpressionFluentHelper<SaveJsonStaging>> optValueJson = listIdWorksites.stream()
                            .map(idWork -> SaveJsonStaging.ID_CANTIERE.eq(idWork)).reduce(ExpressionFluentHelper::or);
                    Optional<ExpressionFluentHelper<SaveLogStaging>> optValueLog = listIdWorksites.stream()
                            .map(idWork -> SaveLogStaging.ID_CANTIERE.eq(idWork)).reduce(ExpressionFluentHelper::or);
                    Optional<ExpressionFluentHelper<SaveImageStaging>> optValueImage = listIdWorksites.stream()
                            .map(idWork -> SaveImageStaging.ID_CANTIERE.eq(idWork)).reduce(ExpressionFluentHelper::or);
                    ExpressionFluentHelper<SaveJsonStaging> filterIdWorkJson = optValueJson.isPresent() ? optValueJson.get() : null;
                    ExpressionFluentHelper<SaveLogStaging> filterIdWorkLog = optValueLog.isPresent() ? optValueLog.get() : null;
                    ExpressionFluentHelper<SaveImageStaging> filterIdWorkImage = optValueImage.isPresent() ? optValueImage.get() : null;

                    if (null != filterIdWorkJson && null != filterIdWorkLog && null != filterIdWorkImage) {
                        List<SaveJsonStaging> tempSaveJsonStaging = SaveJsonStagingService.readSaveJsonStaging(companyCode, filterIdWorkJson);
                        List<SaveLogStaging> tempSaveLogStaging = SaveLogStagingService.readSaveLogStaging(companyCode, filterIdWorkLog);
                        Long countTempSaveImageStaging = SaveImageStagingService.readSaveImageStagingCount(companyCode, filterIdWorkImage);
                        List<SaveImageStaging> tempSaveImageStaging = SaveImageStagingService.readSaveImageStaging(companyCode, filterIdWorkImage, countTempSaveImageStaging);

                        for (String idWorksite : listIdWorksites) {
                            //Raggruppamento Record in base all'IdCantiere
                            if (!tempSaveJsonStaging.isEmpty() && !tempSaveLogStaging.isEmpty() && !tempSaveImageStaging.isEmpty()) {
                                List<SaveJsonStaging> filteredTempSaveJsonStaging = tempSaveJsonStaging.stream()
                                        .filter(obj -> obj.getIdCantiere().equals(idWorksite))
                                        .collect(Collectors.toList());

                                List<SaveLogStaging> filteredTempSaveLogStaging = tempSaveLogStaging.stream()
                                        .filter(obj -> obj.getIdCantiere().equals(idWorksite))
                                        .collect(Collectors.toList());

                                List<SaveImageStaging> filteredTempSaveImageStaging = tempSaveImageStaging.stream()
                                        .filter(obj -> obj.getIdCantiere().equals(idWorksite))
                                        .collect(Collectors.toList());

                                List<FinalizarActuacionStaging> filteredTempFinalizarActuacionStaging = tempFinalizarActuacionStaging.stream()
                                        .filter(obj -> obj.getIdCantiere().equals(idWorksite))
                                        .collect(Collectors.toList());

                                //Invio di tutti i record del cantiere sulle servlet di Web5RO
                                if (!filteredTempSaveJsonStaging.isEmpty() && !filteredTempSaveLogStaging.isEmpty() && !filteredTempSaveImageStaging.isEmpty() && !filteredTempFinalizarActuacionStaging.isEmpty()) {
                                    sendToWeb5RO(filteredTempSaveJsonStaging.get(0), filteredTempSaveLogStaging.get(0), filteredTempSaveImageStaging, filteredTempFinalizarActuacionStaging.get(0));
                                }
                                
                            } else {
                                log.info("At least one of the staging tables is empty");
                            }
                        }
                    } else {
                        log.info("At least one of the ExpressionFluentHelper is null");
                    }
                } else {
                    log.info("tempFinalizarActuacionStaging is empty");
                }
            }
        } catch (Exception e) {
            log.info("Exception in retrieving Data in the db {} with message : {} ", e.getStackTrace(), e.getMessage());
        }

        log.info("END - automaticDispatch5RO");

    }

    public void sendToWeb5RO(SaveJsonStaging tempSaveJsonStaging, SaveLogStaging tempSaveLogStaging, List<SaveImageStaging> tempSaveImageStaging, FinalizarActuacionStaging tempFinalizarActuacionStaging) {
        log.info("START - sendToWeb5RO");
        SaveJsonStagingService.executeRequest(tempSaveJsonStaging);
        SaveLogStagingService.executeRequest(tempSaveLogStaging);
        SaveImageStagingService.executeRequest(tempSaveImageStaging);
        FinalizarActuacionStagingService.executeRequest(tempFinalizarActuacionStaging);
        log.info("END - sendToWeb5RO");
    }
    
    }
