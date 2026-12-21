package edu.uiu.aoop.traffic.scenario;

import java.util.List;

/**
 * Defines Dhaka bus stop zones (dwell 8-15 s) and curbside encroachment zones
 * (rickshaw standing, on-street parking, footpath spillover) near Farmgate,
 * Karwan Bazar, and Shahbag. All zone lengths & width reductions are labeled ASSUMPTIONs.
 */
public final class EncroachmentZone {

    public enum ZoneKind {
        BUS_STOP,
        RICKSHAW_STAND,
        ON_STREET_PARKING,
        FOOTPATH_ENCROACHMENT
    }

    private final String roadId;
    private final double startMeters;
    private final double endMeters;
    private final double widthReductionMeters;
    private final ZoneKind kind;

    public EncroachmentZone(
            String roadId,
            double startMeters,
            double endMeters,
            double widthReductionMeters,
            ZoneKind kind) {
        this.roadId = roadId;
        this.startMeters = startMeters;
        this.endMeters = endMeters;
        this.widthReductionMeters = widthReductionMeters;
        this.kind = kind;
    }

    public String getRoadId() {
        return roadId;
    }

    public double getStartMeters() {
        return startMeters;
    }

    public double getEndMeters() {
        return endMeters;
    }

    public double getWidthReductionMeters() {
        return widthReductionMeters;
    }

    public ZoneKind getKind() {
        return kind;
    }

    public boolean contains(double positionMeters) {
        return positionMeters >= startMeters && positionMeters <= endMeters;
    }

    /** Bus stop zones near Farmgate, Karwan Bazar, and Shahbag (ASSUMPTION positions & 8-15s dwell). */
    public static final List<EncroachmentZone> BUS_STOP_ZONES = List.of(
            new EncroachmentZone("R_MAIN_SB_1", 40.0, 75.0, 0.0, ZoneKind.BUS_STOP),   // Farmgate SB bay
            new EncroachmentZone("R_MAIN_NB_1", 920.0, 955.0, 0.0, ZoneKind.BUS_STOP), // Farmgate NB bay
            new EncroachmentZone("R_MAIN_SB_2", 35.0, 70.0, 0.0, ZoneKind.BUS_STOP),   // Karwan Bazar SB bay
            new EncroachmentZone("R_MAIN_SB_3", 760.0, 795.0, 0.0, ZoneKind.BUS_STOP)  // Shahbag SB bay
    );

    /**
     * Curbside width-reducing encroachment zones (ASSUMPTION: 1.4-2.2 m right-curb narrowing
     * from rickshaw stands, on-street parking, and footpath spillover).
     */
    public static final List<EncroachmentZone> ENCROACHMENT_ZONES = List.of(
            new EncroachmentZone("R_MAIN_SB_1", 10.0, 90.0, 2.0, ZoneKind.FOOTPATH_ENCROACHMENT),   // Farmgate market
            new EncroachmentZone("R_CROSS_FG_W", 20.0, 85.0, 1.8, ZoneKind.RICKSHAW_STAND),         // Khamarbari/Green Rd
            new EncroachmentZone("R_MAIN_SB_1", 890.0, 980.0, 2.2, ZoneKind.ON_STREET_PARKING),     // Karwan Bazar N
            new EncroachmentZone("R_CROSS_KB_E", 25.0, 90.0, 2.0, ZoneKind.RICKSHAW_STAND),         // Karwan Bazar FDC
            new EncroachmentZone("R_MAIN_SB_3", 720.0, 825.0, 1.8, ZoneKind.FOOTPATH_ENCROACHMENT), // Shahbag approach
            new EncroachmentZone("R_CROSS_SH_W", 30.0, 95.0, 1.6, ZoneKind.ON_STREET_PARKING)       // Shahbag Rd
    );
}
