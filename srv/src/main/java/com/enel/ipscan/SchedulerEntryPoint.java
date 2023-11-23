package com.enel.ipscan;

import lombok.extern.slf4j.Slf4j;
import com.enel.ipscan.service.DeleteTablesService;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@Slf4j
@WebServlet("/delete-tables")
public class SchedulerEntryPoint {
    private DeleteTablesService deleteTablesService;
    @Override
    public void doGet (HttpServletRequest request, HttpServletResponse response) {
        log.info("START - SchedulerEntryPoint - startSchedulingProcess");
        /*String companyCode = request.getParameter("company");
        fileTransferToIodaService.scheduledFileTransferToIoda(companyCode);*/
        log.info("END - SchedulerEntryPoint - startSchedulingProcess");
    }
    @Override
    public void doDelete (HttpServletRequest request, HttpServletResponse response) {
        log.info("START - SchedulerEntryPoint - startDeleteTablesProcess");
        String companyCode = request.getParameter("company");
        deleteTablesService.deleteFileStagingHandlerRecord();
        log.info("END - SchedulerEntryPoint - endDeleteTablesProcess");
    }
}
