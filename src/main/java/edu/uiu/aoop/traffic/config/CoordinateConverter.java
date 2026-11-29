package edu.uiu.aoop.traffic.config;

/** Converts WGS84 latitude/longitude coordinates to local planar meters and back (equirectangular projection, north at top). */
public final class CoordinateConverter {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private final double refLat;
    private final double refLon;
    private final double cosRefLat;
    private final double originShiftX;
    private final double originShiftY;

    public CoordinateConverter(double refLat, double refLon) {
        this(refLat, refLon, 0.0, 0.0);
    }

    public CoordinateConverter(double refLat, double refLon, double originShiftX, double originShiftY) {
        if (!Double.isFinite(refLat) || !Double.isFinite(refLon)) {
            throw new IllegalArgumentException("Reference coordinates must be finite");
        }
        this.refLat = refLat;
        this.refLon = refLon;
        this.cosRefLat = Math.cos(Math.toRadians(refLat));
        this.originShiftX = originShiftX;
        this.originShiftY = originShiftY;
    }

    /** Projects (lat, lon) to meters (+x East, +y South so North is at the top). */
    public PointMeters project(double lat, double lon) {
        double x = EARTH_RADIUS_METERS * cosRefLat * Math.toRadians(lon - refLon) - originShiftX;
        double y = -EARTH_RADIUS_METERS * Math.toRadians(lat - refLat) - originShiftY;
        return new PointMeters(x, y);
    }

    /** Converts local planar meters (x, y) back to WGS84 (lat, lon). */
    public LatLon toLatLon(double x, double y) {
        double rawX = x + originShiftX;
        double rawY = y + originShiftY;
        double lat = refLat - Math.toDegrees(rawY / EARTH_RADIUS_METERS);
        double lon = refLon + Math.toDegrees(rawX / (EARTH_RADIUS_METERS * cosRefLat));
        return new LatLon(lat, lon);
    }

    /** Planar coordinate pair in meters. */
    public record PointMeters(double x, double y) {
    }

    /** Geographic coordinate pair in decimal degrees. */
    public record LatLon(double lat, double lon) {
    }
}
