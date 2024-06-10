package com.enel.ipscan;

import javax.servlet.annotation.HttpConstraint;
import javax.servlet.annotation.ServletSecurity;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.enel.ipscan.service.AutomaticWeb5RO;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@WebServlet("/dispatch5ro")
@ServletSecurity(@HttpConstraint(rolesAllowed = { "MotoreScanRun_SC", "JOBSCHEDULER" }))
public class SchedulerWeb5RO extends HttpServlet {
    AutomaticWeb5RO automaticWeb5RO = new AutomaticWeb5RO();
    @Override
    public void doGet (HttpServletRequest request, HttpServletResponse response) {
        log.info("START - SchedulerWeb5RO - startAutomaticDispatch5RO");
        String companyCode = request.getParameter("company");
        automaticWeb5RO.automaticDispatch5RO(companyCode);
        log.info("END - SchedulerWeb5RO - endAutomaticDispatch5RO");
    }
}
