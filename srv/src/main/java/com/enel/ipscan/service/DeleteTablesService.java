package com.enel.ipscan.service;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class DeleteTablesService {

    public void deleteFileStagingHandlerRecord () {
        log.info("START - HandlerRepository - deleteFileStagingHandlerRecord");
        //call Entity finalizar e altre 3 tables

        // filter
        log.info("END - HandlerRepository - deleteFileStagingHandlerRecord");
    }

        private Long countFileRecords () {
            log.info("START - HandlerRepository - countFileRecords");
            //DefaultCatalogservicesolutionService serviceSolution = new DefaultCatalogservicesolutionService();
            Long fileRecords = 0L;
            try {
               // fileRecords = serviceSolution.countFileStagingRequest().execute(applicationService.getDestinationDb());
            }catch (Exception e) {
                log.error("Exception in countFileRecords {} with message : {} ",e.getStackTrace(), e.getMessage());
            }
            log.info("END - HandlerRepository - countFileRecords");
            return fileRecords == 0 ? -1 : fileRecords;
        }
    }


