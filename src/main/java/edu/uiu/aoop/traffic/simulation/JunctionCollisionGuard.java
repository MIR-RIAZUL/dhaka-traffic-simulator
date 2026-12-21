package edu.uiu.aoop.traffic.simulation;

/**
 * Oriented-body (OBB) collision guard for junction / roundabout conflicts.
 *
 * <p>Poses use the simulation convention: (x, y) is the front bumper and
 * heading is the direction of travel, so the body centre sits half a length
 * behind the pose point. Overlap is tested with the separating-axis theorem
 * on both vehicles' heading/normal axes, using each vehicle's real length
 * and width (a bus therefore blocks far more space than a motorbike).
 *
 * <p>Priority rule: a vehicle already inside the junction box / circulating
 * ring has priority over one still approaching its stop line; two vehicles
 * already inside follow queue order (yield to the body ahead); two vehicles
 * still approaching yield to each other only when their projected bodies
 * would actually meet, with a deterministic id tie-break if both are stopped
 * so the junction can never deadlock.
 */
public final class JunctionCollisionGuard {

    /** Extra body clearance kept between conflicting vehicles, metres. */
    public static final double CLEARANCE_METERS = 0.8;

    private JunctionCollisionGuard() {}

    /** Front-bumper pose of one vehicle body. */
    public record Pose(double frontX, double frontY, double heading, double length, double width) {

        public double centreX() {
            return frontX - Math.cos(heading) * length * 0.5;
        }

        public double centreY() {
            return frontY - Math.sin(heading) * length * 0.5;
        }

        /** Pose projected forward along its heading by {@code dist} metres. */
        public Pose projected(double dist) {
            return new Pose(
                    frontX + Math.cos(heading) * dist,
                    frontY + Math.sin(heading) * dist,
                    heading,
                    length,
                    width);
        }
    }

    /** True when the two oriented bodies overlap (plus clearance). */
    public static boolean bodiesOverlap(Pose a, Pose b) {
        return bodiesOverlap(a, b, CLEARANCE_METERS);
    }

    public static boolean bodiesOverlap(Pose a, Pose b, double clearance) {
        double dx = b.centreX() - a.centreX();
        double dy = b.centreY() - a.centreY();
        double[][] axes = {
            {Math.cos(a.heading()), Math.sin(a.heading())},
            {-Math.sin(a.heading()), Math.cos(a.heading())},
            {Math.cos(b.heading()), Math.sin(b.heading())},
            {-Math.sin(b.heading()), Math.cos(b.heading())}
        };
        for (double[] axis : axes) {
            double dist = Math.abs(dx * axis[0] + dy * axis[1]);
            double ra = projectedRadius(a, axis) + clearance * 0.5;
            double rb = projectedRadius(b, axis) + clearance * 0.5;
            if (dist > ra + rb) {
                return false;
            }
        }
        return true;
    }

    private static double projectedRadius(Pose p, double[] axis) {
        double cosH = Math.cos(p.heading());
        double sinH = Math.sin(p.heading());
        double alongHeading = Math.abs(axis[0] * cosH + axis[1] * sinH);
        double alongNormal = Math.abs(axis[0] * -sinH + axis[1] * cosH);
        return p.length() * 0.5 * alongHeading + p.width() * 0.5 * alongNormal;
    }

    /**
     * Whether {@code mine} must hold for {@code other}. Bodies are tested at
     * their current poses and projected forward by a speed-based lookahead,
     * so a vehicle brakes before entering space another body occupies or is
     * about to occupy — including stopped/queued vehicles, which the old
     * guard ignored.
     */
    public static boolean shouldYield(
            Pose mine,
            double mySpeed,
            boolean myInsideJunction,
            String myId,
            Pose other,
            double otherSpeed,
            boolean otherInsideJunction,
            String otherId) {
        double myLookahead = clamp(mySpeed * 1.6, 6.0, 20.0);
        double otherLookahead = clamp(otherSpeed * 0.8, 0.0, 10.0);
        boolean conflict = bodiesOverlap(mine, other)
                || bodiesOverlap(mine.projected(myLookahead), other)
                || bodiesOverlap(mine, other.projected(otherLookahead))
                || bodiesOverlap(mine.projected(myLookahead), other.projected(otherLookahead));
        if (!conflict) {
            return false;
        }
        if (myInsideJunction && !otherInsideJunction) {
            return false; // already in the box / circulating: I have priority
        }
        if (myInsideJunction && otherInsideJunction) {
            // Queue order inside the junction: yield only to a body ahead of
            // mine, never to one behind (that would deadlock the ring).
            double fwd = (other.centreX() - mine.centreX()) * Math.cos(mine.heading())
                    + (other.centreY() - mine.centreY()) * Math.sin(mine.heading());
            if (fwd > -1.0) {
                return true;
            }
            // Body behind my centre: I clear the junction first. Yielding
            // here would stop the leader and let the follower run into it.
            return bothStopped(mySpeed, otherSpeed) && myId.compareTo(otherId) > 0;
        }
        if (bothStopped(mySpeed, otherSpeed) && !otherInsideJunction) {
            // Both waiting outside with projected bodies touching: lower id
            // proceeds first so one vehicle always clears the conflict.
            return myId.compareTo(otherId) > 0;
        }
        return true;
    }

    private static boolean bothStopped(double a, double b) {
        return a < 0.15 && b < 0.15;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
