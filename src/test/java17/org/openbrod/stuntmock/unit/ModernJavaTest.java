package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.Stunt.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.StuntException;
import org.openbrod.stuntmock.StuntExtension;

/**
 * Language features newer than Stunt's own baseline, in the classes a test declares: records, enums and sealed
 * types (Java 17). This class is compiled and run on Java 17 and newer only.
 */
@ExtendWith(StuntExtension.class)
class ModernJavaTest {

    record Point(int x, int y) {

        int sum() {
            return x + y;
        }

        static Point origin() {
            return new Point(0, 0);
        }
    }

    enum Level {
        LOW, HIGH;

        int weight() {
            return ordinal() + 1;
        }

        static Level strongest() {
            return HIGH;
        }
    }

    sealed interface Shape permits Circle, Square {
        double area();
    }

    record Circle(double radius) implements Shape {
        @Override
        public double area() {
            return Math.PI * radius * radius;
        }
    }

    record Square(double side) implements Shape {
        @Override
        public double area() {
            return side * side;
        }
    }

    /** A record's accessors and methods are ordinary methods; its generated toString/equals read the fields. */
    @Test
    void recordAccessorsAndMethodsCanBeMapped() {
        stubPartially(Point.class);
        when(Point::sum).thenReturn(99);
        when(Point::x).thenReturn(7);
        Point point = new Point(1, 2);
        assertEquals(99, point.sum());
        assertEquals(7, point.x());
        assertEquals(2, point.y());
        assertEquals("Point[x=1, y=2]", point.toString());
        assertEquals(new Point(1, 2), point);

        Point elsewhere = new Point(5, 5);
        when(() -> Point.origin()).thenReturn(elsewhere);
        assertSame(elsewhere, Point.origin());
    }

    @Test
    void aStubbedRecordAnswersDefaults() {
        stub(Point.class);
        Point point = new Point(1, 2);
        assertEquals(0, point.x());
        assertEquals(0, point.sum());
        assertEquals("Point[x=1, y=2]", point.toString(), "toString() is never stubbed implicitly");
    }

    @Test
    void enumMethodsCanBeMapped() {
        stubPartially(Level.class);
        when(Level::weight).thenReturn(10);
        when(() -> Level.strongest()).thenReturn(Level.LOW);
        assertEquals(10, Level.LOW.weight());
        assertEquals(10, Level.HIGH.weight());
        assertSame(Level.LOW, Level.strongest());
        assertSame(Level.HIGH, Level.valueOf("HIGH"));
        assertEquals(2, Level.values().length);
    }

    @Test
    void oneEnumConstantCanBeDeclaredAsAnObject() {
        stub(Level.HIGH);
        assertEquals(0, Level.HIGH.weight());
        assertEquals(1, Level.LOW.weight());
    }

    @Test
    void theImplementationsOfASealedInterfaceCanBeDeclared() {
        stub(Circle.class);
        Shape circle = new Circle(1);
        Shape square = new Square(2);
        assertEquals(0d, circle.area());
        assertEquals(4d, square.area());
        when(Circle.class, c -> c.area()).thenReturn(3d);
        assertEquals(3d, circle.area());
    }

    /** Nothing but the permitted classes may implement a sealed interface, so there is no proxy for it. */
    @Test
    void aSealedInterfaceCannotBeAnInstanceMock() {
        StuntException e = assertThrows(StuntException.class, () -> stubProxy(Shape.class));
        assertEquals(Shape.class.getName() + " is sealed: only Circle, Square may extend it, so an instance mock is"
            + " not possible. Declare one of those classes instead", e.getMessage());
    }
}
