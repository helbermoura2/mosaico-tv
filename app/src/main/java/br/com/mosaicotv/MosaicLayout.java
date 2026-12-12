package br.com.mosaicotv;

enum MosaicLayout {
    FULL("Tela cheia", 0, 0, 12, 12),
    TWO_SIDE("Lado a lado", 0, 0, 6, 12, 6, 0, 12, 12),
    TWO_STACK("Empilhados", 0, 0, 12, 6, 0, 6, 12, 12),
    TWO_LARGE("Um maior", 0, 0, 8, 12, 8, 0, 12, 12),
    THREE_BOTTOM("Destaque embaixo", 0, 0, 6, 6, 6, 0, 12, 6, 0, 6, 12, 12),
    THREE_TOP("Destaque em cima", 0, 0, 12, 6, 0, 6, 6, 12, 6, 6, 12, 12),
    THREE_LEFT("Maior à esquerda", 0, 0, 8, 12, 8, 0, 12, 6, 8, 6, 12, 12),
    THREE_RIGHT("Maior à direita", 4, 0, 12, 12, 0, 0, 4, 6, 0, 6, 4, 12),
    FOUR("Grade 2 × 2", 0, 0, 6, 6, 6, 0, 12, 6, 0, 6, 6, 12, 6, 6, 12, 12);

    static final int UNITS = 12;
    final String title;
    final int count;
    private final int[] coordinates;

    MosaicLayout(String title, int... coordinates) {
        this.title = title;
        this.coordinates = coordinates;
        count = coordinates.length / 4;
    }

    int edge(int tile, int side) {
        return coordinates[tile * 4 + side];
    }

    int positionFor(int tile, int focusedTile) {
        if (focusedTile < 0 || focusedTile >= count) return tile;
        int largest = 0;
        int largestArea = -1;
        boolean unique = false;
        for (int slot = 0; slot < count; slot++) {
            int area = (edge(slot, 2) - edge(slot, 0)) * (edge(slot, 3) - edge(slot, 1));
            if (area > largestArea) {
                largest = slot;
                largestArea = area;
                unique = true;
            } else if (area == largestArea) {
                unique = false;
            }
        }
        if (!unique) return tile;
        if (tile == focusedTile) return largest;
        return tile == largest ? focusedTile : tile;
    }

    int neighbor(int tile, boolean vertical, boolean forward) {
        int axis = vertical ? 1 : 0;
        int across = 1 - axis;
        int best = -1;
        int bestDistance = Integer.MAX_VALUE;
        for (int candidate = 0; candidate < count; candidate++) {
            if (candidate == tile) continue;
            int gap = forward ? edge(candidate, axis) - edge(tile, axis + 2)
                    : edge(tile, axis) - edge(candidate, axis + 2);
            if (gap < 0) continue;
            int overlap = Math.min(edge(tile, across + 2), edge(candidate, across + 2))
                    - Math.max(edge(tile, across), edge(candidate, across));
            if (overlap <= 0) continue;
            int centerOffset = Math.abs(edge(tile, across) + edge(tile, across + 2)
                    - edge(candidate, across) - edge(candidate, across + 2));
            int distance = gap * (UNITS * 2 + 1) + centerOffset;
            if (distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        if (best >= 0 || count != 3 || positionFor(tile, tile) != tile
                || edge(tile, axis + 2) - edge(tile, axis) != UNITS) return best;
        // The large pane spans the full axis shared by the two smaller panes.
        // Allow along-axis arrows to choose either smaller pane directly.
        int center = edge(tile, axis) + edge(tile, axis + 2);
        for (int candidate = 0; candidate < count; candidate++) {
            int offset = edge(candidate, axis) + edge(candidate, axis + 2) - center;
            if (forward ? offset > 0 : offset < 0) return candidate;
        }
        return -1;
    }

    static MosaicLayout saved(String name, int count) {
        for (MosaicLayout layout : values()) {
            if (layout.count == count && layout.name().equals(name)) return layout;
        }
        switch (count) {
            case 2: return TWO_SIDE;
            case 3: return THREE_BOTTOM;
            case 4: return FOUR;
            default: return FULL;
        }
    }
}
