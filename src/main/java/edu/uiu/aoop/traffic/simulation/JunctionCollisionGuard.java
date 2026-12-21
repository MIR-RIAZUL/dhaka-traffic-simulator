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
            Pose mine, double mySpeed, boolean myInsideJunction, String myId,
            Pose other, double otherSpeed, boolean otherInsideJunction, String otherId) {
        return shouldYieldProjected(mine, null, mySpeed, myInsideJunction, myId,
                other, null, otherSpeed, otherInsideJunction, otherId);
    }

    /**
     * As {@link #shouldYield} but with caller-supplied projected poses that
     * follow each vehicle's actual turning path (glide arc), not a straight
     * chord across the median. Priority is total and antisymmetric: for any
     * conflicting pair exactly one side yields, so two vehicles can never
     * both wait forever (the stuck-sideways-in-the-box deadlock) and never
     * both proceed into the same space.
     */
    public static boolean shouldYieldProjected(
            Pose mine, Pose mineProjected, double mySpeed, boolean myInsideJunction, String myId,
            Pose other, Pose otherProjected, double otherSpeed, boolean otherInsideJunction, String otherId) {
        return shouldYieldProjected(mine, mineProjected, mySpeed, myInsideJunction, myId,
                other, otherProjected, otherSpeed, otherInsideJunction, otherId, CLEARANCE_METERS);
    }

    /** As above with explicit body clearance (0 for same-direction lane neighbours). */
    public static boolean shouldYieldProjected(
            Pose mine, Pose mineProjected, double mySpeed, boolean myInsideJunction, String myId,
            Pose other, Pose otherProjected, double otherSpeed, boolean otherInsideJunction, String otherId,
            double clearance) {
        // Lookahead scales with speed: a stopped vehicle must not project
        // 6 m into the queue ahead and guard-freeze itself (and the whole
        // queue behind it) far from the stop line. Moving vehicles still
        // brake early for space another body occupies.
        double myLookahead = clamp(mySpeed * 1.6, mySpeed < 0.15 ? 0.5 : 6.0, 20.0);
        double otherLookahead = clamp(otherSpeed * 0.8, 0.0, 10.0);
        Pose myProj = mineProjected != null ? mineProjected : mine.projected(myLookahead);
        Pose otherProj = otherProjected != null ? otherProjected : other.projected(otherLookahead);
        double headingCosEarly = Math.cos(mine.heading() - other.heading());
        if (clearance <= 0.0 && headingCosEarly > 0.85
                && (mineProjected == null || Math.cos(mineProjected.heading() - other.heading()) > 0.85)) {
            // Same-direction lane neighbours / queue: IDM following owns
            // longitudinal spacing. Guard only actual body overlap, or a
            // vehicle closing into the body ahead -- otherwise every
            // queued vehicle yields to the one ahead and queues freeze with
            // multi-metre gaps instead of compressing to the stop line.
            double fwd = (other.centreX() - mine.centreX()) * Math.cos(mine.heading())
                    + (other.centreY() - mine.centreY()) * Math.sin(mine.heading());
            if (fwd <= 0.0) {
                return false;
            }
            return bodiesOverlap(mine, other, 0.0)
                    || (mySpeed > 0.15 && bodiesOverlap(myProj, other, 0.0));
        }
        boolean conflict = bodiesOverlap(mine, other, clearance)
                || bodiesOverlap(myProj, other, clearance)
                || bodiesOverlap(mine, otherProj, clearance)
                || bodiesOverlap(myProj, otherProj, clearance);
        if (!conflict) {
            return false;
        }
        // Never drive into a stopped body sitting in my projected path,
        // whatever the priority: stop before it. The stopped vehicle
        // clears first (or, if it is waiting on me, the both-stopped id
        // order below lets exactly one of us move once I have stopped).
        if (otherSpeed < 0.15 && mySpeed >= 0.15
                && bodiesOverlap(myProj, other, 0.0) && !bodiesOverlap(mine, other, 0.0)) {
            return true;
        }
        if (mySpeed < 0.15 && otherSpeed >= 0.15
                && bodiesOverlap(otherProj, mine, 0.0) && !bodiesOverlap(mine, other, 0.0)) {
            return false;
        }
        if (myInsideJunction && !otherInsideJunction) {
            return false; // already in the box / circulating: I have priority
        }
        if (!myInsideJunction && otherInsideJunction) {
            return true;
        }
        // Same inside/outside status. Same-direction queue: yield only to
        // the body ahead. Crossing paths: the moving vehicle proceeds and
        // the stopped one waits; if both stopped or both moving, a
        // deterministic id order decides -- exactly one yields.
        double headingCos = Math.cos(mine.heading() - other.heading());
        if (headingCos > 0.5) {
            double fwd = (other.centreX() - mine.centreX()) * Math.cos(mine.heading())
                    + (other.centreY() - mine.centreY()) * Math.sin(mine.heading());
            double otherFwd = (mine.centreX() - other.centreX()) * Math.cos(other.heading())
                    + (mine.centreY() - other.centreY()) * Math.sin(other.heading());
            if (Math.abs(fwd - otherFwd) > 0.5) {
                return fwd > otherFwd;
            }
            return myId.compareTo(otherId) > 0;
        }
        boolean iStopped = mySpeed < 0.15;
        boolean otherStopped = otherSpeed < 0.15;
        if (iStopped != otherStopped) {
            return iStopped;
        }
        return myId.compareTo(otherId) > 0;
    }

    private static boolean bothStopped(double a, double b) {
        return a < 0.15 && b < 0.15;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
