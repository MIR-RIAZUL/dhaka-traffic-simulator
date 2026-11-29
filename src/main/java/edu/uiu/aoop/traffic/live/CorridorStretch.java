package edu.uiu.aoop.traffic.live;

/**
 * Defines the 6 TomTom API sample points for the Dhaka corridor:
 * 3 stretches × 2 directions (southbound and northbound).
 * Midpoints computed from the real OSM geometry polylines in geometry.json.
 */
public enum CorridorStretch {

    FARMGATE_TO_KARWAN_BAZAR_SB("Farmgate → Karwan Bazar (SB)", 23.75418, 90.39159, "R_MAIN_SB_1"),
    FARMGATE_TO_KARWAN_BAZAR_NB("Farmgate → Karwan Bazar (NB)", 23.75412, 90.39177, "R_MAIN_NB_1"),

    KARWAN_BAZAR_TO_BANGLA_MOTOR_SB("Karwan Bazar → Bangla Motor (SB)", 23.74786, 90.39410, "R_MAIN_SB_2"),
    KARWAN_BAZAR_TO_BANGLA_MOTOR_NB("Karwan Bazar → Bangla Motor (NB)", 23.74780, 90.39430, "R_MAIN_NB_2"),

    BANGLA_MOTOR_TO_SHAHBAG_SB("Bangla Motor → Shahbag (SB)", 23.74200, 90.39544, "R_MAIN_SB_3"),
    BANGLA_MOTOR_TO_SHAHBAG_NB("Bangla Motor → Shahbag (NB)", 23.74195, 90.39560, "R_MAIN_NB_3");

    private final String displayName;
    private final double lat;
    private final double lon;
    private final String roadId;

    CorridorStretch(String displayName, double lat, double lon, String roadId) {
        this.displayName = displayName;
        this.lat = lat;
        this.lon = lon;
        this.roadId = roadId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public double getLat() {
        return lat;
    }

    public double getLon() {
        return lon;
    }

    public String getRoadId() {
        return roadId;
    }

    /** Returns the base stretch name (without direction) for grouping SB+NB into one stretch. */
    public String getStretchKey() {
        return switch (this) {
            case FARMGATE_TO_KARWAN_BAZAR_SB, FARMGATE_TO_KARWAN_BAZAR_NB -> "Farmgate-KarwanBazar";
            case KARWAN_BAZAR_TO_BANGLA_MOTOR_SB, KARWAN_BAZAR_TO_BANGLA_MOTOR_NB -> "KarwanBazar-BanglaMotor";
            case BANGLA_MOTOR_TO_SHAHBAG_SB, BANGLA_MOTOR_TO_SHAHBAG_NB -> "BanglaMotor-Shahbag";
        };
    }
}
