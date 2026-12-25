package com.kairos.availability;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Set operations on lists of time intervals. All results are <em>normalized</em>: sorted by start,
 * with no overlapping or touching intervals. Every method runs in O(n log n) or better.
 */
public final class Intervals {

    private Intervals() {
    }

    /** Sorts the intervals and merges those that overlap or touch. */
    public static List<TimeInterval> merge(Collection<TimeInterval> intervals) {
        List<TimeInterval> sorted = new ArrayList<>(intervals);
        sorted.sort(Comparator.comparing(TimeInterval::start));

        List<TimeInterval> merged = new ArrayList<>();
        for (TimeInterval next : sorted) {
            if (merged.isEmpty()) {
                merged.add(next);
                continue;
            }
            TimeInterval last = merged.get(merged.size() - 1);
            if (next.start().isAfter(last.end())) {
                merged.add(next);
            } else if (next.end().isAfter(last.end())) {
                merged.set(merged.size() - 1, new TimeInterval(last.start(), next.end()));
            }
        }
        return merged;
    }

    /** The parts of {@code base} that are not covered by {@code removed}. */
    public static List<TimeInterval> subtract(Collection<TimeInterval> base, Collection<TimeInterval> removed) {
        List<TimeInterval> remaining = merge(base);
        List<TimeInterval> cuts = merge(removed);

        List<TimeInterval> result = new ArrayList<>();
        int cut = 0;
        for (TimeInterval interval : remaining) {
            var cursor = interval.start();
            while (cut < cuts.size() && !cuts.get(cut).end().isAfter(cursor)) {
                cut++;
            }
            int i = cut;
            while (i < cuts.size() && cuts.get(i).start().isBefore(interval.end())) {
                TimeInterval c = cuts.get(i);
                if (c.start().isAfter(cursor)) {
                    result.add(new TimeInterval(cursor, c.start()));
                }
                if (c.end().isAfter(cursor)) {
                    cursor = c.end();
                }
                i++;
            }
            if (cursor.isBefore(interval.end())) {
                result.add(new TimeInterval(cursor, interval.end()));
            }
        }
        return result;
    }

    /** The parts covered by both collections. */
    public static List<TimeInterval> intersect(Collection<TimeInterval> first, Collection<TimeInterval> second) {
        List<TimeInterval> a = merge(first);
        List<TimeInterval> b = merge(second);

        List<TimeInterval> result = new ArrayList<>();
        int i = 0;
        int j = 0;
        while (i < a.size() && j < b.size()) {
            a.get(i).intersection(b.get(j)).ifPresent(result::add);
            if (a.get(i).end().isBefore(b.get(j).end())) {
                i++;
            } else {
                j++;
            }
        }
        return result;
    }

    /** The parts covered by every collection. An empty input yields an empty result. */
    public static List<TimeInterval> intersectAll(List<? extends Collection<TimeInterval>> collections) {
        if (collections.isEmpty()) {
            return List.of();
        }
        List<TimeInterval> result = merge(collections.get(0));
        for (int i = 1; i < collections.size() && !result.isEmpty(); i++) {
            result = intersect(result, collections.get(i));
        }
        return result;
    }

    /** Keeps only the intervals that last at least {@code minimum}. */
    public static List<TimeInterval> atLeast(Collection<TimeInterval> intervals, Duration minimum) {
        return intervals.stream().filter(interval -> interval.duration().compareTo(minimum) >= 0).toList();
    }
}
