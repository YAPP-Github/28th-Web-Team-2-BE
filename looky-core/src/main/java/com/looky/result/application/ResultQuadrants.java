package com.looky.result.application;

import com.looky.result.domain.QuadrantWorkStatus;
import com.looky.result.domain.ResultQuadrantType;

import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class ResultQuadrants implements Iterable<ResultQuadrantRecord> {

    private final List<ResultQuadrantRecord> values;

    public ResultQuadrants(List<ResultQuadrantRecord> values) {
        if (values == null) {
            this.values = List.of();
            return;
        }
        this.values = List.copyOf(values);
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    public int size() {
        return values.size();
    }

    public Stream<ResultQuadrantRecord> stream() {
        return values.stream();
    }

    public List<ResultQuadrantRecord> toList() {
        return values;
    }

    public Optional<ResultQuadrantRecord> find(ResultQuadrantType quadrantType) {
        return stream()
                .filter(quadrant -> quadrant.quadrantType() == quadrantType)
                .findFirst();
    }

    public boolean allImagesReady() {
        for (ResultQuadrantRecord quadrant : values) {
            if (quadrant.workStatus() != QuadrantWorkStatus.IMAGE_READY) {
                return false;
            }
        }
        return true;
    }

    public boolean hasExhaustedRetries(int maxAttempts) {
        for (ResultQuadrantRecord quadrant : values) {
            if (quadrant.workStatus() == QuadrantWorkStatus.FAILED
                    && quadrant.attemptCount() >= maxAttempts) {
                return true;
            }
        }
        return false;
    }

    public boolean hasFailed() {
        for (ResultQuadrantRecord quadrant : values) {
            if (quadrant.workStatus() == QuadrantWorkStatus.FAILED) {
                return true;
            }
        }
        return false;
    }

    public List<ResultQuadrantRecord> imageWorkCandidates(int maxAttempts) {
        return values.stream()
                .filter(quadrant -> quadrant.workStatus() == QuadrantWorkStatus.NARRATIVE_READY
                        || isRetryableFailure(quadrant, maxAttempts))
                .toList();
    }

    private static boolean isRetryableFailure(ResultQuadrantRecord quadrant, int maxAttempts) {
        return quadrant.workStatus() == QuadrantWorkStatus.FAILED
                && quadrant.attemptCount() < maxAttempts;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof ResultQuadrants that)) {
            return false;
        }
        List<ResultQuadrantRecord> otherValues = that.values;
        return values.equals(otherValues);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }

    @Override
    public String toString() {
        return values.toString();
    }

    @Override
    public Iterator<ResultQuadrantRecord> iterator() {
        return values.iterator();
    }
}
