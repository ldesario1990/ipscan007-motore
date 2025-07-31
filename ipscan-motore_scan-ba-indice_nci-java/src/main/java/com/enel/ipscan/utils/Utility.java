package com.enel.ipscan.utils;

import java.time.LocalDateTime;
import java.util.Date;

import com.enel.ipscan.bean.IndiceNCI;

public class Utility {
	
	public static float evaluateNciSoggettoControllato(IndiceNCI indiceNCI, float coeffG, float coeffGG, float coeffGR){
		return ( (indiceNCI.sommaG * coeffG) + (indiceNCI.sommaGG * coeffGG) + (indiceNCI.sommaGR * coeffGR) )/(indiceNCI.totRisposte + 0.000f);
	}
	
	public static float evaluateNCRischio(IndiceNCI indiceNCI){
		return ( indiceNCI.sommaG + indiceNCI.sommaGG + indiceNCI.sommaGR) / ( indiceNCI.totRisposte + 0.000f );
	}
	
	public static boolean checkIsActive(String[] codTipoRischi, String tipoRischio){
		for(int i=0; i<codTipoRischi.length; i++){
			if(codTipoRischi[i].equals(tipoRischio))
				return true;
		}
		return false;
	}
	
	public static String roundToDecimalPosix(Float number, String posix){
        return String.format("%."+posix+"f", number);
    }

	public static String getDateFromLocalDateTime(LocalDateTime dDateTime) {
        String sDate = "";
        if (null != dDateTime) {
            int iDayOfMonth = dDateTime.getDayOfMonth();
            String sDayOfMonth = "" + iDayOfMonth;
            if (sDayOfMonth.length() < 2) {
                sDayOfMonth = "0" + sDayOfMonth;
            }
            int iMonth = dDateTime.getMonthValue();
            String sMonth = "" + iMonth;
            if (sMonth.length() < 2) {
                sMonth = "0" + sMonth;
            }
            int iYear = dDateTime.getYear();
            sDate = iYear + sMonth + sDayOfMonth;
        }
        return sDate;
    }

	public static String getHour() {
        Date date = new Date();
        String sHours = "" + date.getHours();
        if (sHours.length() < 2) {
            sHours = "0" + sHours;
        }
        String sMinutes = "" + date.getMinutes();
        if (sMinutes.length() < 2) {
            sMinutes = "0" + sMinutes;
        }
        String sSeconds = "" + date.getSeconds();
        if (sSeconds.length() < 2) {
            sSeconds = "0" + sSeconds;
        }
        String sHourFinal = sHours + sMinutes + sSeconds;
        return sHourFinal;
    }

}
