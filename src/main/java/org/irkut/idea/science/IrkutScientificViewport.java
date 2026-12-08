package org.irkut.idea.science;

final class IrkutScientificViewport {
    private static final double MIN_SPAN = 1e-4;

    record Axis(double start, double span) {
        static Axis full() { return new Axis(0, 1); }

        Axis zoom(double factor, double anchor) {
            double at = Math.max(0, Math.min(1, anchor));
            double size = Math.max(MIN_SPAN, Math.min(1, span * factor));
            return bounded(start + (span - size) * at, size);
        }

        Axis pan(double fraction) {
            return bounded(start + fraction * span, span);
        }

        double project(double normalized) {
            return (normalized - start) / span;
        }

        double valueAt(double fraction) {
            return Math.max(0, Math.min(1, start + fraction * span));
        }

        private static Axis bounded(double origin, double size) {
            return new Axis(Math.max(0, Math.min(1 - size, origin)), size);
        }
    }

    private IrkutScientificViewport() {}
}
