package de.kronwerke.core.event.logic;

/**
 * Line of sight on the block grid, for the text players of the hunt's test (event/EventPlay):
 * a ray from the eye to a point walks through every block it crosses, in order, and the first
 * block that stops it is what the eye sees there. Which block stops a ray (a wall, a closed
 * door, the thin panel of a fence) the caller decides; glass and air let it through.
 */
public final class Sight {
    private Sight() {
    }

    /** Whether the ray from (fx, fy, fz) to (tx, ty, tz) is stopped inside the block x y z. */
    public interface Blocks {
        boolean stops(int x, int y, int z, double fx, double fy, double fz, double tx, double ty, double tz);
    }

    /**
     * The first block after the eye's own that stops the ray, as {x, y, z}, or null when the
     * ray reaches its end. The block the ray ends in is looked at too.
     */
    public static int[] first(double fx, double fy, double fz, double tx, double ty, double tz, Blocks blocks) {
        int x = (int) Math.floor(fx), y = (int) Math.floor(fy), z = (int) Math.floor(fz);
        int ex = (int) Math.floor(tx), ey = (int) Math.floor(ty), ez = (int) Math.floor(tz);
        double dx = tx - fx, dy = ty - fy, dz = tz - fz;
        int sx = dx > 0 ? 1 : dx < 0 ? -1 : 0, sy = dy > 0 ? 1 : dy < 0 ? -1 : 0, sz = dz > 0 ? 1 : dz < 0 ? -1 : 0;
        // how far along the ray (0..1) the next border of each axis lies, and how far one block is
        double nx = sx == 0 ? Double.MAX_VALUE : ((sx > 0 ? x + 1 - fx : fx - x) / Math.abs(dx));
        double ny = sy == 0 ? Double.MAX_VALUE : ((sy > 0 ? y + 1 - fy : fy - y) / Math.abs(dy));
        double nz = sz == 0 ? Double.MAX_VALUE : ((sz > 0 ? z + 1 - fz : fz - z) / Math.abs(dz));
        double ux = sx == 0 ? Double.MAX_VALUE : 1 / Math.abs(dx), uy = sy == 0 ? Double.MAX_VALUE : 1 / Math.abs(dy), uz = sz == 0 ? Double.MAX_VALUE : 1 / Math.abs(dz);
        for (int guard = 0; guard < 1000; guard++) {
            if (x == ex && y == ey && z == ez) break;
            if (nx <= ny && nx <= nz) {
                if (nx > 1) break;
                x += sx;
                nx += ux;
            } else if (ny <= nz) {
                if (ny > 1) break;
                y += sy;
                ny += uy;
            } else {
                if (nz > 1) break;
                z += sz;
                nz += uz;
            }
            if (blocks.stops(x, y, z, fx, fy, fz, tx, ty, tz)) return new int[] {x, y, z};
        }
        return null;
    }

    /** Whether the eye sees the block x y z (aiming at the point given in it): nothing stops the ray before it. */
    public static boolean sees(double fx, double fy, double fz, double tx, double ty, double tz, int x, int y, int z, Blocks blocks) {
        int[] hit = first(fx, fy, fz, tx, ty, tz, blocks);
        return hit == null || (hit[0] == x && hit[1] == y && hit[2] == z);
    }
}
