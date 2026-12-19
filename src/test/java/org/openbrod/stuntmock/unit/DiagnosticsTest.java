package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.Stunt.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.Stub;
import org.openbrod.stuntmock.StubPartially;
import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.UnexpectedCallError;
import org.openbrod.stuntmock.fakes.Greeter;
import org.openbrod.stuntmock.fakes.Tools;

/** {@code Stunt.dump()}, the declaration sites in messages, and the debug trace. */
@ExtendWith(StuntExtension.class)
@Stub(Tools.class)
class DiagnosticsTest {

    /** The dump lists declarations with their site, chains with progress, and the calls so far. */
    @Test
    void dumpShowsDeclarationsChainsAndCalls() {
        stubPartially(Greeter.class);
        when(() -> Tools.version()).thenReturn("v");
        verify(Greeter.class, g -> g.greet(arg.anyString())).thenReturn("hi").times(2);
        Tools.version();
        new Greeter().greet("Bob");
        String dump = dump();
        assertTrue(dump.contains("@Stub org.openbrod.stuntmock.fakes.Tools, declared @Stub on class DiagnosticsTest"),
            dump);
        assertTrue(dump.contains("@StubPartially org.openbrod.stuntmock.fakes.Greeter, declared at org.openbrod.stuntmock.unit.DiagnosticsTest."),
            dump);
        assertTrue(dump.contains("when(Tools.version())"), dump);
        assertTrue(dump.contains("thenReturn(\"v\") [1/*]"), dump);
        assertTrue(dump.contains("verify(Greeter.greet(any(String)))"), dump);
        assertTrue(dump.contains("thenReturn(\"hi\") [1/2]"), dump);
        assertTrue(dump.contains("1. Tools.version() -> when(Tools.version()) -> \"v\""), dump);
        assertTrue(dump.matches("(?s).*2\\. Greeter@[0-9a-f]+\\.greet\\(\"Bob\"\\) -> verify.*"), dump);
        new Greeter().greet("Ann");
    }

    /** {@code dump(Class)} restricts the output to one declared class. */
    @Test
    void dumpCanBeFilteredByClass() {
        stubPartially(Greeter.class);
        when(() -> Tools.version()).thenReturn("v");
        String dump = dump(Greeter.class);
        assertTrue(dump.contains("Greeter"), dump);
        assertFalse(dump.contains("when(Tools.version())"), dump);
    }

    /** {@code printMocks()} writes the dump to standard output, for use from production code or a debugger. */
    @Test
    void printMocksWritesToStdout() {
        PrintStream original = System.out;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        System.setOut(new PrintStream(out));
        try {
            printMocks();
        }
        finally {
            System.setOut(original);
        }
        assertTrue(out.toString().contains("Stunt test scope"), out.toString());
    }

    /** Every failure message carries the dump, so the reader sees what was declared. */
    @Test
    void failureMessagesIncludeTheDump() {
        verify(() -> Tools.version()).never();
        UnexpectedCallError e = assertThrows(UnexpectedCallError.class, Tools::version);
        assertTrue(e.getMessage().contains("Declarations:"), e.getMessage());
        assertTrue(e.getMessage().contains("Calls on declared classes:"), e.getMessage());
        TestSupport.clearRecordedFailures();
    }

    /** With DEBUG enabled for {@code org.openbrod.stuntmock}, every dispatch decision is logged. */
    @Test
    void debugLogTracesEveryDispatchDecision() {
        Logger logger = Logger.getLogger("org.openbrod.stuntmock");
        List< String > records = new ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                records.add(record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        Level before = logger.getLevel();
        logger.setLevel(Level.FINE);
        logger.addHandler(handler);
        try {
            when(() -> Tools.doubled(arg.anyInt())).thenReturn(4);
            Tools.doubled(2);
            Tools.tripled(2);
        }
        finally {
            logger.removeHandler(handler);
            logger.setLevel(before);
        }
        assertTrue(records.stream().anyMatch(r -> r.contains("call Tools.doubled(2) -> when(Tools.doubled(any(int))) -> 4")),
            records.toString());
        assertTrue(records.stream().anyMatch(r -> r.contains("call Tools.tripled(2) -> default 0")), records.toString());
    }

    // ---------------------------------------------------------------- robustness of rendering

    /** Keywords in messages do not depend on the default locale ("VERIFY".toLowerCase() is "verıfy" in Turkish). */
    @Test
    void messagesDoNotDependOnTheDefaultLocale() {
        java.util.Locale original = java.util.Locale.getDefault();
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"));
        try {
            stubPartially(Greeter.class);
            String described = verify(Greeter::getGreeting).anyTimes().toString();
            assertTrue(described.startsWith("verify(Greeter.getGreeting())"), described);
        }
        finally {
            java.util.Locale.setDefault(original);
        }
    }

    /**
     * Every traced call renders its arguments; the rendering of one value is bounded, so that calls with large
     * arguments cost neither memory in proportion to their number nor a dump nobody can read.
     */
    @Test
    void largeArgumentsAreAbbreviated() {
        StringBuilder megabyte = new StringBuilder();
        for (int i = 0; i < 100_000; i++) {
            megabyte.append("0123456789");
        }
        String large = megabyte.toString();
        stubPartially(Greeter.class);
        Greeter greeter = new Greeter();
        for (int i = 0; i < 300; i++) {
            greeter.greet(large + i);                 // 300 different megabyte strings: unbounded, a gigabyte of trace
        }
        String dump = dump();
        assertTrue(dump.length() < 200_000, "dump length " + dump.length());
        assertTrue(dump.contains("\"... (1000001 chars)"), dump.substring(0, 2000));
    }

    /** Fake with parameters of the kinds that render long. */
    static class Sink {

        static int sum(List< Integer > numbers) {
            return numbers.size();
        }

        static String join(String[] words, int[] counts) {
            return words.length + "/" + counts.length;
        }

        static String render(Object first, Object second) {
            return "rendered";
        }
    }

    @Test
    void largeArraysAndCollectionsAreSummarized() {
        stub(Sink.class);
        List< Integer > numbers = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            numbers.add(i);
        }
        String list = when(() -> Sink.sum(numbers)).toString();
        assertTrue(list.startsWith("when(Sink.sum([0, 1, 2, 3, 4, 5, 6, 7, 8, 9, ... (1000 elements)]))"), list);
        String array = when(() -> Sink.join(new String[] {"a", "b"}, new int[12])).toString();
        assertTrue(array.startsWith("when(Sink.join([\"a\", \"b\"], [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, ... (12 elements)]))"), array);
    }

    /** A {@code toString()} that throws, or never returns, does not take the message down with it. */
    @Test
    void aBrokenToStringIsReplacedByTheIdentity() {
        Object throwing = new Object() {
            @Override
            public String toString() {
                throw new IllegalStateException("broken toString");
            }
        };
        Object recursive = new Object() {
            @Override
            public String toString() {
                return "again " + this;
            }
        };
        stub(Sink.class);
        String described = when(() -> Sink.render(throwing, recursive)).toString();
        assertTrue(described.matches("(?s)when\\(Sink\\.render\\(@[0-9a-f]+, @[0-9a-f]+\\)\\).*"), described);
    }

    @Test
    void dumpOutsideAnyScopeSaysSo() throws InterruptedException {
        String[] dumped = new String[1];
        Thread other = new Thread(() -> dumped[0] = dump(), "stunt-no-scope");
        other.start();
        other.join();
        assertEquals("Stunt: no scope open on thread stunt-no-scope\n", dumped[0]);
    }

    @Test
    void sequencesDescribeTheirValuesOrTheirLaziness() {
        String collection = when(() -> Tools.doubled(1)).thenReturns(List.of(1, 2)).toString();
        assertTrue(collection.contains("thenReturns([1, 2])"), collection);
        Iterable< Integer > lazy = () -> List.of(3).iterator();
        String iterable = when(() -> Tools.doubled(2)).thenReturns(lazy).toString();
        assertTrue(iterable.contains("thenReturns(lazy iterable)"), iterable);
        String thrown = when(() -> Tools.doubled(3)).thenThrow(new IllegalStateException()).toString();
        assertTrue(thrown.contains("thenThrow(IllegalStateException)"), thrown);
    }
}
