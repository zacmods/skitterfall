package com.zacmods.skitterfall.core;

import java.util.ArrayList;
import java.util.List;

/**
 * One crawling chain of segments, head first. The head decides where to go; every other segment
 * moves into the square the one ahead just left. Hitting a segment cuts the chain in two.
 */
public final class Creature {
    /** One segment. The id never changes, so the world can keep showing it with the same block. */
    public record Segment(int id, Pos pos) {
    }

    private final List<Segment> segments;
    /** The way the head crawls: 1 right, -1 left. */
    private int direction;

    Creature(List<Segment> segments, int direction) {
        if (segments.isEmpty()) {
            throw new IllegalArgumentException("A creature needs a head");
        }
        this.segments = new ArrayList<>(segments);
        this.direction = direction;
    }

    public List<Segment> segments() {
        return List.copyOf(segments);
    }

    public Pos head() {
        return segments.get(0).pos();
    }

    public int direction() {
        return direction;
    }

    /** The index of the segment at a square, or -1. */
    int indexAt(int x, int y) {
        for (int i = 0; i < segments.size(); i++) {
            Pos p = segments.get(i).pos();
            if (p.x() == x && p.y() == y) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Where the head goes next: straight down while it's still in the sky; otherwise sideways, or
     * down a row (turning round) if a wall or an obstacle is in the way.
     */
    Pos crawl(Field field) {
        Pos head = head();
        Pos next;
        if (head.y() >= field.height()) {
            next = new Pos(head.x(), head.y() - 1);
        } else {
            int x = head.x() + direction;
            if (field.inBounds(x, head.y()) && field.get(x, head.y()) == 0) {
                next = new Pos(x, head.y());
            } else {
                next = new Pos(head.x(), head.y() - 1);
                direction = -direction;
            }
        }
        for (int i = segments.size() - 1; i > 0; i--) {
            segments.set(i, new Segment(segments.get(i).id(), segments.get(i - 1).pos()));
        }
        segments.set(0, new Segment(segments.get(0).id(), next));
        return next;
    }

    /** What's left after losing segment {@code index}: the part ahead of it, the part behind it, or both. */
    List<Creature> without(int index) {
        List<Creature> parts = new ArrayList<>(2);
        if (index > 0) {
            parts.add(new Creature(segments.subList(0, index), direction));
        }
        if (index < segments.size() - 1) {
            List<Segment> rear = segments.subList(index + 1, segments.size());
            parts.add(new Creature(rear, headingOf(index + 1)));
        }
        return parts;
    }

    /** Which way a segment is crawling, from where it and its neighbors are. */
    private int headingOf(int index) {
        int x = segments.get(index).pos().x();
        int ahead = segments.get(index - 1).pos().x();
        if (ahead != x) {
            return ahead > x ? 1 : -1;
        }
        if (index + 1 < segments.size()) {
            int behind = segments.get(index + 1).pos().x();
            if (behind != x) {
                return x > behind ? 1 : -1;
            }
        }
        return direction;
    }
}
