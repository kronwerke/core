package de.kronwerke.core.event.logic;

import de.kronwerke.core.event.logic.EventData.Car;
import de.kronwerke.core.event.logic.EventData.CarShape;
import de.kronwerke.core.event.logic.EventData.Pos;

/**
 * Places in a train car and in the world: a car is its middle floor block and the way its
 * front looks (0 south, 1 west, 2 north, 3 east); a place in it is across (to the right of the
 * front), up (from the floor block) and along (to the front). Every car is built the same, so
 * the same three numbers are the same spot in every car.
 */
public final class CarMath {
    private CarMath() {
    }

    private static final int[][] STEP = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};

    /** x and z of the way the car's front looks. */
    public static int[] front(Car c) {
        return STEP[Math.floorMod(c.facing(), 4)];
    }

    public static double[] world(Car c, double across, double up, double along) {
        int[] f = front(c);
        double rx = -f[1], rz = f[0];
        Pos a = c.anchor();
        return new double[] {Math.floor(a.x()) + 0.5 + across * rx + along * f[0], Math.floor(a.y()) + up, Math.floor(a.z()) + 0.5 + across * rz + along * f[1]};
    }

    public static double[] local(Car c, double x, double y, double z) {
        int[] f = front(c);
        double rx = -f[1], rz = f[0];
        Pos a = c.anchor();
        double dx = x - (Math.floor(a.x()) + 0.5), dz = z - (Math.floor(a.z()) + 0.5);
        return new double[] {dx * rx + dz * rz, y - Math.floor(a.y()), dx * f[0] + dz * f[1]};
    }

    /** The lower block of the door so many blocks along from the car's middle. */
    public static int[] door(Car c, CarShape shape, int along) {
        double[] w = world(c, shape.doorAcross(), 1.5, along);
        return new int[] {(int) Math.floor(w[0]), (int) Math.floor(w[1]), (int) Math.floor(w[2])};
    }
}
