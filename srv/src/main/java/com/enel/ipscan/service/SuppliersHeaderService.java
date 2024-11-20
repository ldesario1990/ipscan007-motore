package com.enel.ipscan.service;

import java.util.*;

import com.enel.ipscan.constant.Constants;
import com.sap.cloud.sdk.cloudplatform.connectivity.DestinationAccessor;
import com.sap.cloud.sdk.datamodel.odata.helper.ExpressionFluentHelper;
import com.sap.cloud.sdk.odatav2.connectivity.ODataException;
import com.sap.cloud.sdk.s4hana.connectivity.DefaultErpHttpDestination;

import lombok.extern.slf4j.Slf4j;
import vdm.namespaces.mebusinesspartner.SuppliersHeader;
import vdm.services.DefaultMebusinesspartnerService;

@Slf4j
public class SuppliersHeaderService {
    
    public static List<SuppliersHeader> readSuppliersHeader(String companyCode, ExpressionFluentHelper<SuppliersHeader> totalFilter) throws ODataException {
        log.info("readSuppliersHeader - totalFilter: {}", totalFilter.toString());
        List<SuppliersHeader> suppliersHeaderList = new ArrayList<SuppliersHeader>();
        try {
            suppliersHeaderList = new DefaultMebusinesspartnerService().withServicePath("/v2/odata/v4/CatalogServiceSuppliers")
                    .getAllSuppliersHeader().filter(totalFilter)
                    .select(SuppliersHeader.VENDORMASTERDATACODE, SuppliersHeader.T_A_X_N_U_M_B_E_R_1
                    ).withQueryParameter("companyCode", companyCode)
                    .execute(DestinationAccessor.getDestination(Constants.DEST_CAT_SERVICE_BUS)
                            .asHttp().decorate(DefaultErpHttpDestination::new));
        } catch (Exception e) {
            log.info("Exception in retrieving Data in the db {} with message : {} ", e.getStackTrace(), e.getMessage());
            suppliersHeaderList = new ArrayList<SuppliersHeader>();
            return suppliersHeaderList;
        }
        return suppliersHeaderList;
    }
}
