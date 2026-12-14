package de.kronwerke.core.event;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import de.kronwerke.core.event.logic.CarMath;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Car;
import de.kronwerke.core.event.logic.EventData.CarShape;

/** The car of car.nbt as the trains see it: its doors where the file has them, unturned and turned, and a place in one car is the same place in another. */
class CarGeometryTest {
    static final CarShape SHAPE = CarShape.DEFAULT;

    static Car car(int x, int y, int z, String facing) {
        return new Car(new EventData.Pos("minecraft:overworld", x, y, z), java.util.List.of(EventData.FACINGS).indexOf(facing));
    }

    @Test
    void theDoorsStandWhereCarNbtHasThem() {
        // placed with its minimum corner at 0 100 0, no rotation: middle floor block 6 100 3, front east
        Car c = car(6, 100, 3, "east");
        assertArrayEquals(new int[] {6, 101, 0}, CarMath.door(c, SHAPE, SHAPE.entry()));
        assertArrayEquals(new int[] {2, 101, 0}, CarMath.door(c, SHAPE, SHAPE.exits().get(0)));
        assertArrayEquals(new int[] {10, 101, 0}, CarMath.door(c, SHAPE, SHAPE.exits().get(1)));
        // the same placed turned clockwise_90 at 0 100 0: (x, z) becomes (-z, x)
        Car t = car(-3, 100, 6, "south");
        assertArrayEquals(new int[] {0, 101, 6}, CarMath.door(t, SHAPE, SHAPE.entry()));
        assertArrayEquals(new int[] {0, 101, 2}, CarMath.door(t, SHAPE, SHAPE.exits().get(0)));
        assertArrayEquals(new int[] {0, 101, 10}, CarMath.door(t, SHAPE, SHAPE.exits().get(1)));
    }

    @Test
    void aPlaceInOneCarIsTheSamePlaceInAnother() {
        Car a = car(6, 100, 3, "east"), b = car(-3, 300, 1006, "south");
        double[] l = CarMath.local(a, 2.3, 101.0, 5.2);
        double[] q = CarMath.world(b, l[0], l[1], l[2]);
        double[] back = CarMath.local(b, q[0], q[1], q[2]);
        for (int i = 0; i < 3; i++) assertEquals(l[i], back[i], 1e-9);
        // unturned to unturned is a plain shift, as car.json says
        double[] r = CarMath.world(car(106, 200, 503, "east"), l[0], l[1], l[2]);
        assertEquals(102.3, r[0], 1e-9);
        assertEquals(201.0, r[1], 1e-9);
        assertEquals(505.2, r[2], 1e-9);
        // the inside of the car (car.json: x 1..11, z 1..5) is within the shape
        double[] corner = CarMath.local(a, 1.5, 101, 1.5);
        assertEquals(-2, corner[0], 1e-9);
        assertEquals(-5, corner[2], 1e-9);
    }
}
