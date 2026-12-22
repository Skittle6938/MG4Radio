package android.telephony;

/** Remplace le TelephonyManager d'Android pendant les tests : pays du réseau mobile. */
public class TelephonyManager {
    private final String country;
    public TelephonyManager(String country) { this.country = country; }
    public String getNetworkCountryIso() { return country; }
}
