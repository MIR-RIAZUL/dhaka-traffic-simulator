package edu.uiu.aoop.traffic.config;

/** Converts WGS84 latitude/longitude coordinates into local planar meter coordinates (equirectangular projection, north at top, origin top-left). */
public final class CoordinateConverter {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private final double refLat;
    private final double refLon;
    private final double cosRefLat;

    public CoordinateConverter(double refLat, double refLon) {
        if (!Double.isFinite(refLat) || !Double.isFinite(refLon)) {
            throw new IllegalArgumentException("Reference coordinates must be finite");
        }
        this.refLat = refLat;
        this.refLon = refLon;
        this.cosRefLat = Math.cos(Math.toRadians(refLat));
    }

    /** Projects (lat, lon) to meters relative to the reference center (+x East, +y South so North is at the top). */
    public PointMeters project(double lat, double lon) {
        double x = EARTH_RADIUS_METERS * cosRefLat * Math.toRadians(lon - refLon);
        double y = -EARTH_RADIUS_METERS * Math.toRadians(lat - refLat);
        return new PointMeters(x, y);
    }

    /** Planar coordinate pair in meters. */
    public record PointMeters(double x, double y) {
    }
}
