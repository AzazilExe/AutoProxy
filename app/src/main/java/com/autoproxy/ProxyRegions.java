package com.autoproxy;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class ProxyRegions {

    private static final String PREFS_NAME = "proxy_prefs";
    private static final String KEY_REGION = "region_idx";
    private static final String KEY_SUBREGION = "subregion_idx";

    public static final String[] REGIONS = {
            "All",
            "Africa",
            "Americas",
            "Asia",
            "Europe",
            "Oceania",
            "Antarctica"
    };

    public static final String[][] SUBREGIONS = {
            // 0: All
            {},
            // 1: Africa
            {
                    "All Africa",
                    "Eastern Africa",
                    "Middle Africa",
                    "Northern Africa",
                    "Southern Africa",
                    "Western Africa"
            },
            // 2: Americas
            {
                    "All Americas",
                    "Northern America",
                    "Latin America and the Caribbean",
                    "Caribbean",
                    "Central America",
                    "South America"
            },
            // 3: Asia
            {
                    "All Asia",
                    "Central Asia",
                    "Eastern Asia",
                    "Southeastern Asia",
                    "Southern Asia",
                    "Western Asia"
            },
            // 4: Europe
            {
                    "All Europe",
                    "Eastern Europe",
                    "Northern Europe",
                    "Southern Europe",
                    "Western Europe"
            },
            // 5: Oceania
            {
                    "All Oceania",
                    "Australia and New Zealand",
                    "Melanesia",
                    "Micronesia",
                    "Polynesia"
            },
            // 6: Antarctica (single region, no subregions)
            {}
    };

    // ISO 3166-1 alpha-2 country codes per UN M49 subregion
    private static final String AF_EAST = "BI,KM,DJ,ER,ET,KE,MG,MW,MU,YT,MZ,RE,RW,SC,SO,SS,UG,TZ,ZM,ZW";
    private static final String AF_MID = "AO,CM,CF,TD,CG,CD,GQ,GA,ST";
    private static final String AF_NORTH = "DZ,EG,LY,MA,SD,TN,EH";
    private static final String AF_SOUTH = "BW,SZ,LS,NA,ZA";
    private static final String AF_WEST = "BJ,BF,CV,CI,GM,GH,GN,GW,LR,ML,MR,NE,NG,SH,SN,SL,TG";

    private static final String AM_NORTH = "BM,CA,GL,PM,US";
    private static final String AM_CARIB = "AI,AG,AW,BS,BB,BQ,VG,KY,CU,CW,DM,DO,GD,GP,HT,JM,MQ,MS,PR,BL,KN,LC,MF,VC,SX,TT,TC,VI";
    private static final String AM_CENT = "BZ,CR,SV,GT,HN,MX,NI,PA";
    private static final String AM_SOUTH = "AR,BO,BR,CL,CO,EC,FK,GF,GY,PY,PE,SR,UY,VE";
    private static final String AM_LAC = AM_CARIB + "," + AM_CENT + "," + AM_SOUTH;

    private static final String AS_CENT = "KZ,KG,TJ,TM,UZ";
    private static final String AS_EAST = "CN,HK,MO,KP,JP,MN,KR,TW";
    private static final String AS_SE = "BN,KH,ID,LA,MY,MM,PH,SG,TH,TL,VN";
    private static final String AS_SOUTH = "AF,BD,BT,IN,IR,MV,NP,PK,LK";
    private static final String AS_WEST = "AM,AZ,BH,CY,GE,IQ,IL,JO,KW,LB,OM,QA,SA,PS,SY,TR,AE,YE";

    private static final String EU_EAST = "BY,BG,CZ,HU,PL,MD,RO,RU,SK,UA";
    private static final String EU_NORTH = "AX,DK,EE,FO,FI,GG,IS,IE,IM,JE,LV,LT,NO,SJ,SE,GB";
    private static final String EU_SOUTH = "AL,AD,BA,HR,GI,GR,VA,IT,MT,ME,MK,PT,SM,RS,SI,ES";
    private static final String EU_WEST = "AT,BE,FR,DE,LI,LU,MC,NL,CH";

    private static final String OC_ANZ = "AU,CX,CC,HM,NZ,NF";
    private static final String OC_MEL = "FJ,NC,PG,SB,VU";
    private static final String OC_MIC = "GU,KI,MH,FM,NR,MP,PW,UM";
    private static final String OC_POL = "AS,CK,PF,NU,PN,WS,TK,TO,TV,WF";

    private static final String AQ_ALL = "AQ";

    private ProxyRegions() {}

    public static int getRegionIndex(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int idx = sp.getInt(KEY_REGION, 0);
        if (idx < 0 || idx >= REGIONS.length) return 0;
        return idx;
    }

    public static int getSubregionIndex(Context ctx, int regionIdx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int subIdx = sp.getInt(KEY_SUBREGION, 0);
        String[] subs = getSubregions(regionIdx);
        if (subs.length == 0 || subIdx < 0 || subIdx >= subs.length) return 0;
        return subIdx;
    }

    public static void saveSelection(Context ctx, int regionIdx, int subregionIdx) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_REGION, regionIdx)
                .putInt(KEY_SUBREGION, subregionIdx)
                .apply();
    }

    public static String[] getSubregions(int regionIdx) {
        if (regionIdx < 0 || regionIdx >= SUBREGIONS.length) return new String[0];
        return SUBREGIONS[regionIdx];
    }

    public static String getSelectionLabel(Context ctx) {
        int r = getRegionIndex(ctx);
        String[] subs = getSubregions(r);
        if (subs.length == 0) {
            return REGIONS[r];
        }
        int s = getSubregionIndex(ctx, r);
        return subs[s];
    }

    // Returns comma-separated ISO alpha-2 country codes, or null if "All"
    public static String getCountryCodesCsv(Context ctx) {
        int r = getRegionIndex(ctx);
        int s = getSubregionIndex(ctx, r);
        switch (r) {
            case 0: // All
                return null;
            case 1: // Africa
                switch (s) {
                    case 1: return AF_EAST;
                    case 2: return AF_MID;
                    case 3: return AF_NORTH;
                    case 4: return AF_SOUTH;
                    case 5: return AF_WEST;
                    default: return AF_EAST + "," + AF_MID + "," + AF_NORTH + "," + AF_SOUTH + "," + AF_WEST;
                }
            case 2: // Americas
                switch (s) {
                    case 1: return AM_NORTH;
                    case 2: return AM_LAC;
                    case 3: return AM_CARIB;
                    case 4: return AM_CENT;
                    case 5: return AM_SOUTH;
                    default: return AM_NORTH + "," + AM_LAC;
                }
            case 3: // Asia
                switch (s) {
                    case 1: return AS_CENT;
                    case 2: return AS_EAST;
                    case 3: return AS_SE;
                    case 4: return AS_SOUTH;
                    case 5: return AS_WEST;
                    default: return AS_CENT + "," + AS_EAST + "," + AS_SE + "," + AS_SOUTH + "," + AS_WEST;
                }
            case 4: // Europe
                switch (s) {
                    case 1: return EU_EAST;
                    case 2: return EU_NORTH;
                    case 3: return EU_SOUTH;
                    case 4: return EU_WEST;
                    default: return EU_EAST + "," + EU_NORTH + "," + EU_SOUTH + "," + EU_WEST;
                }
            case 5: // Oceania
                switch (s) {
                    case 1: return OC_ANZ;
                    case 2: return OC_MEL;
                    case 3: return OC_MIC;
                    case 4: return OC_POL;
                    default: return OC_ANZ + "," + OC_MEL + "," + OC_MIC + "," + OC_POL;
                }
            case 6: // Antarctica
                return AQ_ALL;
            default:
                return null;
        }
    }

    public static Set<String> getCountryCodeSet(String csv) {
        if (csv == null || csv.isEmpty()) return null;
        return new HashSet<>(Arrays.asList(csv.split(",")));
    }
}
