package com.enel.ipscan.utils;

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

}
