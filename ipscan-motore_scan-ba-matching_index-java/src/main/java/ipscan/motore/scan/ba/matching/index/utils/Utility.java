package ipscan.motore.scan.ba.matching.index.utils;

public class Utility {
	
	public static float convertStringToFloat(String s) {
		return ( (null==s) || s.equals("") ) ? 0 : Float.valueOf(s);
	}
	
}
