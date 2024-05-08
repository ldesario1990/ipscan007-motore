package com.enel.ipscan.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.mesafwfactors.FinalizarActuacionStaging;
import vdm.namespaces.mesafwfactors.SaveImageStaging;
import vdm.namespaces.mesafwfactors.SaveJsonStaging;
import vdm.namespaces.mesafwfactors.SaveLogStaging;
import vdm.services.DefaultMesafwfactorsService;

@Slf4j
public class DeleteTablesService {

    public void deleteFileStagingHandlerRecord (String companyCode) {
        log.info("START - HandlerRepository - deleteFileStagingHandlerRecord");

        DefaultMesafwfactorsService defaultMesafwfactorsService = new DefaultMesafwfactorsService();


        List<SaveJsonStaging> saveJsonStaging = new ArrayList<>();
        List<SaveImageStaging> saveImageStaging = new ArrayList<>();
        List<SaveLogStaging> saveLogStaging = new ArrayList<>();
        List<FinalizarActuacionStaging> finalizarActuacionStaging = new ArrayList<>();

        //Data di 60 giorni fa in formato '20231205'
        LocalDate today = LocalDate.now();
        //Retrieve tha value & KOSTANT * 30 = num days to delete
        int number_months = Integer.parseInt(System.getenv("NUM_MONTHS"));
        LocalDate sixtyDaysAgo = today.minusDays(number_months * 30);
        DateTimeFormatter formato = DateTimeFormatter.ofPattern("yyyyMMdd");
        String formattedDate = sixtyDaysAgo.format(formato);






        try{
            //Retrieve data from db
            saveJsonStaging = defaultMesafwfactorsService.withServicePath("/mesafwsfactorsV2")
                    .getAllSaveJsonStaging()
                    .filter(SaveJsonStaging.DATA.le(formattedDate))
                    .filter(SaveJsonStaging.COMPANY_CODE.eq(companyCode))
                    .execute(DestinationAccessor.getDestination("CruscottoAnagraficheCC")
                            .asHttp().decorate(DefaultErpHttpDestination::new));

            //Delete data from db
            saveJsonStaging.forEach(saveJsonStaging1 -> {
                try {
                    defaultMesafwfactorsService.withServicePath("/mesafwsfactorsV2")
                            .deleteSaveJsonStaging(saveJsonStaging1)
                            .execute(DestinationAccessor.getDestination("CruscottoAnagraficheCC")
                                    .asHttp().decorate(DefaultErpHttpDestination::new));
                } catch (ODataException e) {
                    throw new RuntimeException(e);
                }
            });

            //Retreive data from db
            saveImageStaging = defaultMesafwfactorsService.withServicePath("/mesafwsfactorsV2")
                    .getAllSaveImageStaging()
                    .filter(SaveImageStaging.DATA.le(formattedDate))
                    .filter(SaveImageStaging.COMPANY_CODE.eq(companyCode))
                    .execute(DestinationAccessor.getDestination("CruscottoAnagraficheCC")
                            .asHttp().decorate(DefaultErpHttpDestination::new));

            //Delete data from db
            saveImageStaging.forEach(saveImageStaging1 -> {
                try {
                    defaultMesafwfactorsService.withServicePath("/mesafwsfactorsV2")
                            .deleteSaveImageStaging(saveImageStaging1)
                            .execute(DestinationAccessor.getDestination("CruscottoAnagraficheCC")
                                    .asHttp().decorate(DefaultErpHttpDestination::new));
                } catch (ODataException e) {
                    throw new RuntimeException(e);
                }
            });


            //Retrieve data from db
            saveLogStaging = defaultMesafwfactorsService.withServicePath("/mesafwsfactorsV2")
                    .getAllSaveLogStaging()
                    .filter(SaveLogStaging.DATA.le(formattedDate))
                    .filter(SaveLogStaging.COMPANY_CODE.eq(companyCode))
                    .execute(DestinationAccessor.getDestination("CruscottoAnagraficheCC")
                            .asHttp().decorate(DefaultErpHttpDestination::new));

            //Delete data from db
            saveLogStaging.forEach(saveLogStaging1 -> {
                try {
                    defaultMesafwfactorsService.withServicePath("/mesafwsfactorsV2")
                            .deleteSaveLogStaging(saveLogStaging1)
                            .execute(DestinationAccessor.getDestination("CruscottoAnagraficheCC")
                                    .asHttp().decorate(DefaultErpHttpDestination::new));
                } catch (ODataException e) {
                    throw new RuntimeException(e);
                }
            });

            //Retrieve data from db
            finalizarActuacionStaging = defaultMesafwfactorsService.withServicePath("/mesafwsfactorsV2")
                    .getAllFinalizarActuacionStaging()
                    .filter(FinalizarActuacionStaging.DATA.le(formattedDate))
                    .filter(FinalizarActuacionStaging.COMPANY_CODE.eq(companyCode))
                    .execute(DestinationAccessor.getDestination("CruscottoAnagraficheCC")
                            .asHttp().decorate(DefaultErpHttpDestination::new));

            //Delete data from db
            finalizarActuacionStaging.forEach(finalizarActuacionStaging1 -> {
                try {
                    defaultMesafwfactorsService.withServicePath("/mesafwsfactorsV2")
                            .deleteFinalizarActuacionStaging(finalizarActuacionStaging1)
                            .execute(DestinationAccessor.getDestination("CruscottoAnagraficheCC")
                                    .asHttp().decorate(DefaultErpHttpDestination::new));
                } catch (ODataException e) {
                    throw new RuntimeException(e);
                }
            });

        }catch (Exception e){
            log.error("Exception in retrieving Data in the db   {} with message : {} ",e.getStackTrace(), e.getMessage());
        }

        log.info("END - HandlerRepository - deleteFileStagingHandlerRecord");
    }

    }


