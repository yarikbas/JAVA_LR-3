package com.myGame.droid.map;

import java.util.Arrays;
import java.util.Random;

/**
 * BattleField — сітка поля бою.
 * Тільки 2 типи клітин: EMPTY (.) і OBSTACLE (X).
 * За замовчуванням порожнє поле; можна рандомно розкидати N перепон.
 */
public class BattleField {

    // простий тип клітин (не public — в одному файлі лише один public-тип)
    enum CellType { EMPTY, OBSTACLE }

    private final int width;
    private final int height;
    private final CellType[] cells;

    public BattleField(int width, int height) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Bad size");
        this.width = width;
        this.height = height;
        this.cells = new CellType[width * height];
        Arrays.fill(this.cells, CellType.EMPTY);
    }

    public int getWidth()  { return width; }
    public int getHeight() { return height; }

    public boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    /** Повертає true, якщо клітинка порожня. */
    public boolean isEmpty(int x, int y) {
        checkBounds(x, y);
        return cells[idx(x, y)] == CellType.EMPTY;
    }

    /** Поставити перепону (X). */
    public void setObstacle(int x, int y) {
        checkBounds(x, y);
        cells[idx(x, y)] = CellType.OBSTACLE;
    }

    /** Зробити клітинку порожньою (.). */
    public void setEmpty(int x, int y) {
        checkBounds(x, y);
        cells[idx(x, y)] = CellType.EMPTY;
    }

    /** Рандомно розкинути N перепон, не перезаписуючи вже існуючі. */
    public void scatterObstacles(int count, long seed) {
        if (count <= 0) return;
        Random rnd = new Random(seed);
        int placed = 0, guard = width * height * 4; // запобіжник від нескінченного циклу
        while (placed < count && guard-- > 0) {
            int x = rnd.nextInt(width);
            int y = rnd.nextInt(height);
            if (isEmpty(x, y)) {
                setObstacle(x, y);
                placed++;
            }
        }
    }

    /** Гарний текстовий вивід: '.' — пусто, 'X' — перепона. */
    public String pretty() {
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                sb.append(cells[idx(x, y)] == CellType.OBSTACLE ? 'X' : '.').append(' ');
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private int idx(int x, int y) { return y * width + x; }
    private void checkBounds(int x, int y) {
        if (!inBounds(x, y)) throw new IndexOutOfBoundsException("(" + x + "," + y + ")");
    }
}
