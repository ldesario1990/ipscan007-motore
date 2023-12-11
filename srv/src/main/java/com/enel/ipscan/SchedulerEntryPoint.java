package com.enel.ipscan;

import javax.servlet.annotation.HttpConstraint;
import javax.servlet.annotation.ServletSecurity;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.enel.ipscan.service.DeleteTablesService;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@WebServlet("/delete-tables")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class SchedulerEntryPoint extends HttpServlet {
    DeleteTablesService deleteTablesService = new DeleteTablesService();
    @Override
    public void doDelete (HttpServletRequest request, HttpServletResponse response) {
        log.info("START - SchedulerEntryPoint - startDeleteTablesProcess");
        String companyCode = request.getParameter("company");
        deleteTablesService.deleteFileStagingHandlerRecord(companyCode);
        log.info("END - SchedulerEntryPoint - endDeleteTablesProcess");
    }
}
