package com.myGame.droids.map;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Прямокутне поле з перешкодами та обліком зайнятих клітинок (юнітами). */
public class BattleField {

    private enum CellType { EMPTY, OBSTACLE }

    private final int width;
    private final int height;
    private final CellType[] cells;

    /** Зайняті юнітами клітинки (true = хтось стоїть). Підтримується контролером бою. */
    private final boolean[] occupied;

    public BattleField(int width, int height) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Bad size");
        this.width = width;
        this.height = height;
        this.cells = new CellType[width * height];
        this.occupied = new boolean[width * height];
        Arrays.fill(this.cells, CellType.EMPTY);
    }

    public int getWidth()  { return width; }
    public int getHeight() { return height; }

    public boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    /* -------------------- Перешкоди -------------------- */

    public boolean isEmpty(int x, int y) {
        checkBounds(x, y);
        return cells[idx(x, y)] == CellType.EMPTY;
    }

    public boolean isObstacle(int x, int y) {
        checkBounds(x, y);
        return cells[idx(x, y)] == CellType.OBSTACLE;
    }

    /** Блокує як перешкода АБО зайнятість юнітом. Використовуй у русі дроїдів. */
    public boolean isBlocked(int x, int y) {
        checkBounds(x, y);
        int i = idx(x, y);
        return cells[i] == CellType.OBSTACLE || occupied[i];
    }

    /** Старий void-метод (залишив для сумісності). */
    public void setObstacle(int x, int y) {
        checkBounds(x, y);
        cells[idx(x, y)] = CellType.OBSTACLE;
    }

    /** Старий void-метод (залишив для сумісності). */
    public void setEmpty(int x, int y) {
        checkBounds(x, y);
        cells[idx(x, y)] = CellType.EMPTY;
    }

    /**
     * ГОЛОВНИЙ МЕТОД для Worker: поставити/зняти перешкоду.
     * Повертає true на успіх, false якщо:
     *  - поза межами,
     *  - намагаємось будувати поверх юніта.
     */
    public boolean setObstacle(int x, int y, boolean obstacle) {
        if (!inBounds(x, y)) return false;
        int i = idx(x, y);
        if (obstacle) {
            if (occupied[i]) return false; // не будуємо поверх юніта
            cells[i] = CellType.OBSTACLE;
        } else {
            cells[i] = CellType.EMPTY;
        }
        return true;
    }

    /** Зручні аліаси — іноді корисно викликати саме їх. */
    public boolean addObstacle(int x, int y)    { return setObstacle(x, y, true); }
    public boolean removeObstacle(int x, int y) { return setObstacle(x, y, false); }

    /** Розкид із “ґардом” (як було). Може поставити < count, якщо все щільне. */
    public void scatterObstacles(int count, long seed) {
        if (count <= 0) return;
        Random rnd = new Random(seed);
        int placed = 0, guard = width * height * 4;
        while (placed < count && guard-- > 0) {
            int x = rnd.nextInt(width);
            int y = rnd.nextInt(height);
            if (isEmpty(x, y)) { setObstacle(x, y); placed++; }
        }
    }
    public void scatterObstacles(int count) { scatterObstacles(count, System.nanoTime()); }

    /** Розкид точно в count унікальних клітинок (O(W·H)), без “ґарда”. */
    public void scatterObstaclesExact(int count, long seed) {
        int n = width * height;
        if (count < 0 || count > n) throw new IllegalArgumentException("count out of range");
        int[] ids = new int[n];
        for (int i = 0; i < n; i++) ids[i] = i;
        Random r = new Random(seed);
        for (int i = 0; i < count; i++) {
            int j = i + r.nextInt(n - i);
            int tmp = ids[i]; ids[i] = ids[j]; ids[j] = tmp;
            cells[ids[i]] = CellType.OBSTACLE;
        }
    }

    public List<int[]> listObstacles() {
        List<int[]> out = new ArrayList<>();
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                if (isObstacle(x, y)) out.add(new int[]{x, y});
        return out;
    }

    /* -------------------- Зайнятість юнітами -------------------- */

    public boolean isOccupied(int x, int y) {
        checkBounds(x, y);
        return occupied[idx(x, y)];
    }

    /** Клітинка придатна для розміщення юніта: в межах, без перешкоди і не зайнята. */
    public boolean canPlaceUnit(int x, int y) {
        return inBounds(x, y) && !isObstacle(x, y) && !isOccupied(x, y);
    }

    /** Позначити клітинку як зайняту (успіх, якщо можна розмістити). */
    public boolean occupy(int x, int y) {
        if (!canPlaceUnit(x, y)) return false;
        occupied[idx(x, y)] = true;
        return true;
    }

    /** Зняти зайнятість. */
    public void release(int x, int y) {
        if (!inBounds(x, y)) return;
        occupied[idx(x, y)] = false;
    }

    /**
     * Перенести юніта з (x1,y1) у (x2,y2). Перевіряє, що старт зайнятий, фініш вільний.
     * Додає захист від "corner cutting" при діагональному кроці.
     */
    public boolean moveOccupant(int x1, int y1, int x2, int y2) {
        if (!inBounds(x1, y1) || !inBounds(x2, y2)) return false;
        int i1 = idx(x1, y1), i2 = idx(x2, y2);
        if (!occupied[i1]) return false;
        if (cells[i2] == CellType.OBSTACLE || occupied[i2]) return false;

        int dx = x2 - x1, dy = y2 - y1;
        if (Math.abs(dx) > 1 || Math.abs(dy) > 1) return false; // крок лише на сусідню клітинку

        // no corner cutting: при діагоналі хоч одна з ортогоналей має бути без перешкоди
        if (dx != 0 && dy != 0) {
            int ox1x = x1 + dx, ox1y = y1;
            int ox2x = x1,      ox2y = y1 + dy;
            if (inBounds(ox1x, ox1y) && inBounds(ox2x, ox2y)) {
                int io1 = idx(ox1x, ox1y);
                int io2 = idx(ox2x, ox2y);
                boolean pass = (cells[io1] != CellType.OBSTACLE) || (cells[io2] != CellType.OBSTACLE);
                if (!pass) return false;
            }
        }

        occupied[i1] = false;
        occupied[i2] = true;
        return true;
    }

    /* -------------------- Лінія огляду -------------------- */

    /** Базовий Брезенхем: як було — цільова клітинка допускається, зайнятість не блокує. */
    public boolean hasLineOfSight(int x1, int y1, int x2, int y2) {
        return hasLineOfSight(x1, y1, x2, y2,
                /*blockStart*/false, /*blockEnd*/false,
                /*respectOccupancy*/false, /*supercover*/false);
    }

    /**
     * Гнучка перевірка LoS.
     * @param blockStart         чи блокує стартова клітинка (якщо там перешкода/зайнятість)
     * @param blockEnd           чи блокує кінцева клітинка
     * @param respectOccupancy   чи рахувати зайняті клітинки як блок (юніти закривають огляд)
     * @param supercover         режим "supercover": блокує діагональний дотик по куту
     */
    public boolean hasLineOfSight(int x1, int y1, int x2, int y2,
                                  boolean blockStart,
                                  boolean blockEnd,
                                  boolean respectOccupancy,
                                  boolean supercover) {
        checkBounds(x1, y1); checkBounds(x2, y2);

        java.util.function.IntPredicate isBlock = i -> {
            if (cells[i] == CellType.OBSTACLE) return true;
            if (respectOccupancy && occupied[i]) return true;
            return false;
        };

        int iStart = idx(x1, y1), iEnd = idx(x2, y2);
        if (blockStart && isBlock.test(iStart)) return false;
        if (blockEnd   && isBlock.test(iEnd))   return false;

        int dx = Math.abs(x2 - x1), dy = Math.abs(y2 - y1);
        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int err = dx - dy;
        int x = x1, y = y1;

        while (!(x == x2 && y == y2)) {
            if (!((x == x1 && y == y1) || (x == x2 && y == y2))) {
                if (isBlock.test(idx(x, y))) return false;
            }

            int e2 = 2 * err;
            int px = x, py = y; // попередня клітина для supercover

            if (e2 > -dy) { err -= dy; x += sx; }
            if (e2 <  dx) { err += dx; y += sy; }

            if (supercover) {
                if (px != x && py != y) {
                    int ix1 = idx(px, y);
                    int ix2 = idx(x,  py);
                    if (isBlock.test(ix1) || isBlock.test(ix2)) return false;
                }
            }
        }
        return true;
    }

    /* -------------------- Вивід -------------------- */

    /** Показ карти; якщо showOccupied=true, відмічає 'O' для зайнятих клітинок. */
    public String pretty(boolean showOccupied) {
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                char c;
                if (showOccupied && occupied[idx(x, y)]) c = 'O';
                else c = isObstacle(x, y) ? 'X' : '.';
                sb.append(c).append(' ');
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    public String pretty() { return pretty(false); }
    @Override public String toString() { return pretty(); }

    /* -------------------- Допоміжне -------------------- */

    private int idx(int x, int y) { return y * width + x; }

    private void checkBounds(int x, int y) {
        if (!inBounds(x, y)) throw new IndexOutOfBoundsException("(" + x + "," + y + ")");
    }
}
