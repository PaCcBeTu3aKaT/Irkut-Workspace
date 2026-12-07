package org.irkut.idea.color;

import java.awt.Color;
import java.util.List;

final class IrkutColorHistoryChecks {
    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    static void alphaIndependentOfRgb() {
        var first = new Color(51, 102, 204, 128);
        var next = new Color(3, 255, 0);
        equal(new Color(3, 255, 0, 128), IrkutColorHistory.withAlpha(next, first.getAlpha()));
        equal(new Color(3, 255, 0, 0), IrkutColorHistory.withAlpha(next, 0));
        equal(next, IrkutColorHistory.withAlpha(next, 255));
        equal("3366CC80", IrkutColorHistory.hex(first));
    }

    static void sameRgbDifferentAlpha() {
        var opaque = new Color(3, 255, 0);
        var half = new Color(3, 255, 0, 128);
        var clear = new Color(3, 255, 0, 0);
        var history = IrkutColorHistory.remember(List.of(half, opaque), clear);
        equal(List.of(clear, half, opaque), history);
        equal(history, IrkutColorHistory.decode(IrkutColorHistory.encode(history)));
        equal(0, history.get(0).getAlpha());
        equal(128, history.get(1).getAlpha());
        equal(255, history.get(2).getAlpha());
        equal(List.of(half, clear, opaque), IrkutColorHistory.remember(history, half));
    }

    static void boundedAndDeduplicated() {
        List<Color> history = List.of();
        for (int i = 0; i < 30; i++) history = IrkutColorHistory.remember(history, new Color(i, 0, 0, i));
        equal(20, history.size());
        equal(new Color(29, 0, 0, 29), history.getFirst());
        equal(new Color(10, 0, 0, 10), history.getLast());
        equal(history, IrkutColorHistory.decode(IrkutColorHistory.encode(history)));
        equal(List.of(Color.RED, Color.BLUE), IrkutColorHistory.remember(List.of(Color.RED, Color.BLUE, Color.BLUE), Color.RED));
    }

    static void corruptAndLegacyHistory() {
        equal(List.of(), IrkutColorHistory.decode(null));
        equal(List.of(), IrkutColorHistory.decode("x".repeat(4097)));
        equal(List.of(new Color(1, 2, 3, 4), Color.RED), IrkutColorHistory.decode("nothex,01020304,01020304,FF0000FF,1122"));
        equal(List.of(new Color(3, 255, 0, 128), Color.RED), IrkutColorHistory.decodeLegacy("255-0-0-255,,,999-0-0-0,,,3-255-0-128"));
        equal(List.of(), IrkutColorHistory.decodeLegacy("invalid"));
    }

    static void alphaWidgetsSynchronize() {
        Runnable check = () -> {
            var changes = new java.util.concurrent.atomic.AtomicInteger();
            var controls = new IrkutColorAlphaControls(changes::incrementAndGet);
            controls.setValue(128);
            equal(128, controls.number.getValue());
            controls.number.setValue(0);
            equal(0, controls.slider.getValue());
            controls.slider.setValue(64);
            equal(64, controls.number.getValue());
            controls.setValue(255);
            equal(255, controls.value());
            equal(255, controls.number.getValue());
            equal(4, changes.get());
            var field = ((javax.swing.JSpinner.DefaultEditor)controls.number.getEditor()).getTextField();
            field.setText("17");
            controls.setValue(255);
            try { controls.commit(); } catch (java.text.ParseException e) { throw new AssertionError(e); }
            equal(255, controls.value());
        };
        if (javax.swing.SwingUtilities.isEventDispatchThread()) check.run();
        else try { javax.swing.SwingUtilities.invokeAndWait(check); }
        catch (Exception e) { throw new AssertionError(e); }
    }

    public static void main(String[] args) {
        alphaIndependentOfRgb();
        sameRgbDifferentAlpha();
        boundedAndDeduplicated();
        corruptAndLegacyHistory();
        alphaWidgetsSynchronize();
        System.out.println("5/5 color history and alpha checks passed");
    }
}
