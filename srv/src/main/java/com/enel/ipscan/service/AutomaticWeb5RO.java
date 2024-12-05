package com.enel.ipscan.service;

import java.util.*;
import java.util.stream.Collectors;

import com.sap.cloud.sdk.datamodel.odata.helper.ExpressionFluentHelper;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.mebusinesspartner.SuppliersHeader;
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
                    List<String> listIdMKeysTemp = new ArrayList<String>();
                    for (FinalizarActuacionStaging singleActuacion : tempFinalizarActuacionStaging) {
                        String idMKeyActuacion = singleActuacion.getMkey();
                        listIdMKeysTemp.add(idMKeyActuacion);
                    }
                    //Rimozione duplicati
                    List<String> listIdMKeys = new ArrayList<String>();
                    listIdMKeys.addAll(new LinkedHashSet<String>(listIdMKeysTemp));
                    //Creazione lista P.IVA per filtri da usare poi su mebusinesspartner (escludere i casi in cui la P.IVA è blank)
                    List<String> listVatNumberTemp = new ArrayList<String>();
                    for (FinalizarActuacionStaging singleActuacion : tempFinalizarActuacionStaging) {
                        String idVatNumber = singleActuacion.getVatNumber();
                        if (null != idVatNumber && !idVatNumber.equals("")) {
                            listVatNumberTemp.add(idVatNumber);
                        }
                    }
                    List<String> listVatNumber = new ArrayList<String>();
                    listVatNumber.addAll(new LinkedHashSet<String>(listVatNumberTemp));
                    //Costruzione Filtri
                    Optional<ExpressionFluentHelper<SaveJsonStaging>> optValueJson = listIdMKeys.stream()
                            .map(idMKey -> SaveJsonStaging.MKEY.eq(idMKey)).reduce(ExpressionFluentHelper::or);
                    Optional<ExpressionFluentHelper<SaveLogStaging>> optValueLog = listIdMKeys.stream()
                            .map(idMKey -> SaveLogStaging.MKEY.eq(idMKey)).reduce(ExpressionFluentHelper::or);
                    Optional<ExpressionFluentHelper<SaveImageStaging>> optValueImage = listIdMKeys.stream()
                            .map(idMKey -> SaveImageStaging.MKEY.eq(idMKey)).reduce(ExpressionFluentHelper::or);
                    Optional<ExpressionFluentHelper<SuppliersHeader>> optValueVat = listVatNumber.stream()
                            .map(idVat -> SuppliersHeader.T_A_X_N_U_M_B_E_R_1.eq(idVat)).reduce(ExpressionFluentHelper::or);
                    ExpressionFluentHelper<SaveJsonStaging> filterIdMKeyJson = optValueJson.isPresent() ? optValueJson.get() : null;
                    ExpressionFluentHelper<SaveLogStaging> filterIdMKeyLog = optValueLog.isPresent() ? optValueLog.get() : null;
                    ExpressionFluentHelper<SaveImageStaging> filterIdMKeyImage = optValueImage.isPresent() ? optValueImage.get() : null;
                    ExpressionFluentHelper<SuppliersHeader> filterIdVat = optValueVat.isPresent() ? optValueVat.get() : null;

                    if (null != filterIdMKeyJson && null != filterIdMKeyLog && null != filterIdMKeyImage) {
                        List<SaveJsonStaging> tempSaveJsonStaging = SaveJsonStagingService.readSaveJsonStaging(companyCode, filterIdMKeyJson);
                        log.info("automaticDispatch5RO - tempSaveJsonStaging.size(): {}", tempSaveJsonStaging.size());
                        List<SaveLogStaging> tempSaveLogStaging = SaveLogStagingService.readSaveLogStaging(companyCode, filterIdMKeyLog);
                        log.info("automaticDispatch5RO - tempSaveLogStaging.size(): {}", tempSaveLogStaging.size());
                        Long countTempSaveImageStaging = SaveImageStagingService.readSaveImageStagingCount(companyCode, filterIdMKeyImage);
                        log.info("automaticDispatch5RO - countTempSaveImageStaging: {}", countTempSaveImageStaging);
                        List<SaveImageStaging> tempSaveImageStaging = SaveImageStagingService.readSaveImageStaging(companyCode, filterIdMKeyImage, countTempSaveImageStaging);
                        log.info("automaticDispatch5RO - tempSaveImageStaging.size(): {}", tempSaveImageStaging.size());
                        
                        List<SuppliersHeader> tempSuppliersHeader = new ArrayList<SuppliersHeader>();
                        if (null != filterIdVat) {
                            tempSuppliersHeader = SuppliersHeaderService.readSuppliersHeader(companyCode, filterIdVat);
                            log.info("automaticDispatch5RO - tempSuppliersHeader.size(): {}", tempSuppliersHeader.size());
                        }

                        for (String idMKey : listIdMKeys) {
                            //Raggruppamento Record in base all'IdCantiere
                            if (!tempSaveJsonStaging.isEmpty() && !tempSaveLogStaging.isEmpty() && !tempSaveImageStaging.isEmpty()) {
                                List<SaveJsonStaging> filteredTempSaveJsonStaging = tempSaveJsonStaging.stream()
                                        .filter(obj -> obj.getMkey().equals(idMKey))
                                        .collect(Collectors.toList());

                                List<SaveLogStaging> filteredTempSaveLogStaging = tempSaveLogStaging.stream()
                                        .filter(obj -> obj.getMkey().equals(idMKey))
                                        .collect(Collectors.toList());

                                List<SaveImageStaging> filteredTempSaveImageStaging = tempSaveImageStaging.stream()
                                        .filter(obj -> obj.getMkey().equals(idMKey))
                                        .collect(Collectors.toList());

                                List<FinalizarActuacionStaging> filteredTempFinalizarActuacionStaging = tempFinalizarActuacionStaging.stream()
                                        .filter(obj -> obj.getMkey().equals(idMKey))
                                        .collect(Collectors.toList());

                                //Invio di tutti i record del cantiere sulle servlet di Web5RO
                                if (!filteredTempSaveJsonStaging.isEmpty() && !filteredTempSaveLogStaging.isEmpty() && !filteredTempSaveImageStaging.isEmpty() && !filteredTempFinalizarActuacionStaging.isEmpty()) {
                                    sendToWeb5RO(filteredTempSaveJsonStaging.get(0), filteredTempSaveLogStaging.get(0), filteredTempSaveImageStaging, filteredTempFinalizarActuacionStaging.get(0), tempSuppliersHeader);
                                } else {
                                    log.info("At least one of the tables for the MKey is empty");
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

    public void sendToWeb5RO(SaveJsonStaging tempSaveJsonStaging, SaveLogStaging tempSaveLogStaging, List<SaveImageStaging> tempSaveImageStaging, FinalizarActuacionStaging tempFinalizarActuacionStaging, List<SuppliersHeader> tempSuppliersHeader) {
        log.info("START - sendToWeb5RO");
        SaveJsonStagingService.executeRequest(tempSaveJsonStaging, tempSuppliersHeader);
        SaveLogStagingService.executeRequest(tempSaveLogStaging);
        SaveImageStagingService.executeRequest(tempSaveImageStaging);
        FinalizarActuacionStagingService.executeRequest(tempFinalizarActuacionStaging, tempSuppliersHeader);
        log.info("END - sendToWeb5RO");
    }
    
    }
