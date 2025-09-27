package com.myGame.droids.map;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * {@code BattleField} — прямокутне поле бою з підтримкою:
 * <ul>
 *   <li>перешкод (стіни, барикади),</li>
 *   <li>зайнятості клітинок юнітами (occupancy),</li>
 *   <li>пересування «клітинка-в-клітинку» з перевірками,</li>
 *   <li>лінії огляду (Line of Sight) з різними режимами,</li>
 *   <li>генерації випадкових перешкод.</li>
 * </ul>
 *
 * <p>Карта зберігає власну сітку клітинок (EMPTY/OBSTACLE) та масив зайнятості.
 * Позначення зайнятості (occupy/release/moveOccupant) робить контролер бою, а не самі юніти.</p>
 *
 * <p><b>Важливо:</b> методи зміни перешкод {@link #setObstacle(int, int, boolean)},
 * {@link #addObstacle(int, int)} та {@link #removeObstacle(int, int)} можуть
 * використовуватися здібностями на кшталт Worker'а (будівництво/демонтаж).</p>
 */
public class BattleField {

    /** Тип клітинки карти. */
    private enum CellType { EMPTY, OBSTACLE }

    /** Ширина карти у клітинках. */
    private final int width;
    /** Висота карти у клітинках. */
    private final int height;
    /** Площина карти, зберігається як 1D-масив довжиною {@code width*height}. */
    private final CellType[] cells;

    /**
     * Масив зайнятості клітинок юнітами.
     * <p>{@code true} означає, що в клітинці стоїть юніт і вона недоступна для іншого юніта/будівництва.</p>
     * <p>Підтримується контролером бою: {@code occupy/release/moveOccupant}.</p>
     */
    private final boolean[] occupied;

    /**
     * Створює поле заданого розміру без перешкод.
     *
     * @param width  ширина карти (&gt; 0)
     * @param height висота карти (&gt; 0)
     * @throws IllegalArgumentException якщо {@code width <= 0} або {@code height <= 0}
     */
    public BattleField(int width, int height) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Bad size");
        this.width = width;
        this.height = height;
        this.cells = new CellType[width * height];
        this.occupied = new boolean[width * height];
        Arrays.fill(this.cells, CellType.EMPTY);
    }

    /**
     * @return ширина карти у клітинках
     */
    public int getWidth()  { return width; }

    /**
     * @return висота карти у клітинках
     */
    public int getHeight() { return height; }

    /**
     * Перевіряє, що координати у межах карти.
     *
     * @param x координата X
     * @param y координата Y
     * @return {@code true}, якщо (x,y) у межах [0..width)×[0..height)
     */
    public boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    /* -------------------- Перешкоди -------------------- */

    /**
     * Чи порожня клітинка (без перешкоди).
     *
     * @param x X
     * @param y Y
     * @return {@code true}, якщо клітинка позначена як {@code EMPTY}
     * @throws IndexOutOfBoundsException якщо поза межами карти
     */
    public boolean isEmpty(int x, int y) {
        checkBounds(x, y);
        return cells[idx(x, y)] == CellType.EMPTY;
    }

    /**
     * Чи є в клітинці перешкода.
     *
     * @param x X
     * @param y Y
     * @return {@code true}, якщо клітинка позначена як {@code OBSTACLE}
     * @throws IndexOutOfBoundsException якщо поза межами карти
     */
    public boolean isObstacle(int x, int y) {
        checkBounds(x, y);
        return cells[idx(x, y)] == CellType.OBSTACLE;
    }

    /**
     * Чи заблокована клітинка для пересування (перешкода <em>або</em> зайнята юнітом).
     *
     * @param x X
     * @param y Y
     * @return {@code true}, якщо в клітинці перешкода або там стоїть юніт
     * @throws IndexOutOfBoundsException якщо поза межами карти
     */
    public boolean isBlocked(int x, int y) {
        checkBounds(x, y);
        int i = idx(x, y);
        return cells[i] == CellType.OBSTACLE || occupied[i];
    }

    /**
     * Старий void-метод встановлення перешкоди (залишений для сумісності).
     * <p>Рекомендується використовувати {@link #setObstacle(int, int, boolean)}.</p>
     *
     * @param x X
     * @param y Y
     * @throws IndexOutOfBoundsException якщо поза межами карти
     */
    public void setObstacle(int x, int y) {
        checkBounds(x, y);
        cells[idx(x, y)] = CellType.OBSTACLE;
    }

    /**
     * Старий void-метод прибирання перешкоди (залишений для сумісності).
     * <p>Рекомендується використовувати {@link #setObstacle(int, int, boolean)}.</p>
     *
     * @param x X
     * @param y Y
     * @throws IndexOutOfBoundsException якщо поза межами карти
     */
    public void setEmpty(int x, int y) {
        checkBounds(x, y);
        cells[idx(x, y)] = CellType.EMPTY;
    }

    /**
     * ГОЛОВНИЙ метод для побудови/знесення перешкоди (зокрема Worker'ом).
     *
     * <p>Повертає {@code false} у випадках:
     * <ul>
     *   <li>координати поза межами,</li>
     *   <li>спроба побудувати перешкоду поверх юніта ({@code occupied}).</li>
     * </ul>
     * Інакше застосовує зміну та повертає {@code true}.</p>
     *
     * @param x         X
     * @param y         Y
     * @param obstacle  {@code true} — поставити перешкоду; {@code false} — прибрати
     * @return успіх операції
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

    /**
     * Зручний аліас: поставити перешкоду.
     *
     * @param x X
     * @param y Y
     * @return успіх
     */
    public boolean addObstacle(int x, int y)    { return setObstacle(x, y, true); }

    /**
     * Зручний аліас: прибрати перешкоду.
     *
     * @param x X
     * @param y Y
     * @return успіх
     */
    public boolean removeObstacle(int x, int y) { return setObstacle(x, y, false); }

    /**
     * Розкидає випадкові перешкоди (без гарантії точного числа),
     * використовуючи простий «ґард», щоб уникнути нескінченного циклу.
     *
     * @param count кількість спроб додати перешкоду
     * @param seed  фіксований seed для відтворюваності
     */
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

    /**
     * Те саме, що {@link #scatterObstacles(int, long)}, але з випадковим seed.
     *
     * @param count кількість спроб додати перешкоду
     */
    public void scatterObstacles(int count) { scatterObstacles(count, System.nanoTime()); }

    /**
     * Розставляє перешкоди точно у {@code count} унікальних клітинках (O(W·H)),
     * виконуючи часткове перемішування індексів.
     *
     * @param count точна кількість клітинок з перешкодами
     * @param seed  фіксований seed для відтворюваності
     * @throws IllegalArgumentException якщо {@code count} поза [0..width*height]
     */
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

    /**
     * Повертає список координат усіх перешкод на карті.
     *
     * @return список пар {@code [x,y]}
     */
    public List<int[]> listObstacles() {
        List<int[]> out = new ArrayList<>();
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                if (isObstacle(x, y)) out.add(new int[]{x, y});
        return out;
    }

    /* -------------------- Зайнятість юнітами -------------------- */

    /**
     * Чи зайнята клітинка юнітом.
     *
     * @param x X
     * @param y Y
     * @return {@code true}, якщо там стоїть юніт
     * @throws IndexOutOfBoundsException якщо поза межами карти
     */
    public boolean isOccupied(int x, int y) {
        checkBounds(x, y);
        return occupied[idx(x, y)];
    }

    /**
     * Чи можна розмістити юніта у клітинці (в межах, без перешкоди, не зайнято).
     *
     * @param x X
     * @param y Y
     * @return {@code true}, якщо клітинка придатна для появи юніта
     */
    public boolean canPlaceUnit(int x, int y) {
        return inBounds(x, y) && !isObstacle(x, y) && !isOccupied(x, y);
    }

    /**
     * Позначає клітинку як зайняту (успішно лише якщо {@link #canPlaceUnit(int, int)}).
     *
     * @param x X
     * @param y Y
     * @return {@code true} на успіх
     */
    public boolean occupy(int x, int y) {
        if (!canPlaceUnit(x, y)) return false;
        occupied[idx(x, y)] = true;
        return true;
    }

    /**
     * Знімає позначку зайнятості з клітинки (ігнорує вихід за межі).
     *
     * @param x X
     * @param y Y
     */
    public void release(int x, int y) {
        if (!inBounds(x, y)) return;
        occupied[idx(x, y)] = false;
    }

    /**
     * Переміщує юніта з {@code (x1,y1)} у {@code (x2,y2)}.
     * <ul>
     *   <li>Перевіряє межі, що старт зайнятий, фініш вільний і не перешкода,</li>
     *   <li>дозволяє лише крок на сусідню клітинку,</li>
     *   <li>захист від «corner cutting» при діагоналі (має бути вільна хоча б одна з ортогоналей).</li>
     * </ul>
     *
     * @param x1 старт X
     * @param y1 старт Y
     * @param x2 фініш X
     * @param y2 фініш Y
     * @return {@code true}, якщо перенесено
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

    /**
     * Перевірка базової лінії огляду (алгоритм Брезенхема).
     * <p>За замовчуванням:
     * <ul>
     *   <li>початкова/кінцева клітинки <em>не</em> блокують,</li>
     *   <li>зайняті клітинки юнітами <em>не</em> блокують,</li>
     *   <li>режим supercover вимкнено.</li>
     * </ul>
     * Якщо потрібні інші налаштування — використовуйте
     * {@link #hasLineOfSight(int, int, int, int, boolean, boolean, boolean, boolean)}.</p>
     *
     * @param x1 старт X
     * @param y1 старт Y
     * @param x2 фініш X
     * @param y2 фініш Y
     * @return {@code true}, якщо LoS не перетинає перешкоди
     */
    public boolean hasLineOfSight(int x1, int y1, int x2, int y2) {
        return hasLineOfSight(x1, y1, x2, y2,
                /*blockStart*/false, /*blockEnd*/false,
                /*respectOccupancy*/false, /*supercover*/false);
    }

    /**
     * Гнучка перевірка лінії огляду з додатковими опціями.
     *
     * @param x1                старт X
     * @param y1                старт Y
     * @param x2                фініш X
     * @param y2                фініш Y
     * @param blockStart        чи вважається стартова клітинка блокуючою (якщо там перешкода/юніт)
     * @param blockEnd          чи блокує кінцева клітинка
     * @param respectOccupancy  чи рахувати зайняті клітинки як блок (юніти «закривають» огляд)
     * @param supercover        «суперпокриття»: блокує діагональний дотик по куту
     * @return {@code true}, якщо немає перетину з блокуючими клітинками за заданих правил
     * @throws IndexOutOfBoundsException якщо координати поза межами
     */
    public boolean hasLineOfSight(int x1, int y1, int x2, int y2,
                                  boolean blockStart,
                                  boolean blockEnd,
                                  boolean respectOccupancy,
                                  boolean supercover) {
        checkBounds(x1, y1); checkBounds(x2, y2);

        // локальна перевірка блоку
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
            // пропускаємо старт і фініш, якщо вони не блокують за параметрами
            if (!((x == x1 && y == y1) || (x == x2 && y == y2))) {
                if (isBlock.test(idx(x, y))) return false;
            }

            int e2 = 2 * err;
            int px = x, py = y; // попередня клітинка для supercover

            if (e2 > -dy) { err -= dy; x += sx; }
            if (e2 <  dx) { err += dx; y += sy; }

            if (supercover) {
                // Якщо рух одночасно по x і y — перевіряємо «кутових» сусідів.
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

    /**
     * Повертає рядкове представлення карти:
     * {@code '.'} — порожньо, {@code 'X'} — перешкода; опційно {@code 'O'} — зайнято юнітом.
     *
     * @param showOccupied якщо {@code true}, відображає зайняті клітинки символом {@code 'O'}
     * @return багаторядковий рядок карти
     */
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

    /**
     * Те саме, що {@link #pretty(boolean)} з {@code showOccupied=false}.
     *
     * @return рядкове представлення карти без позначень зайнятості
     */
    public String pretty() { return pretty(false); }

    @Override public String toString() { return pretty(); }

    /* -------------------- Допоміжне -------------------- */

    /**
     * Перетворює координати (x,y) у індекс 1D-масиву {@link #cells}/{@link #occupied}.
     */
    private int idx(int x, int y) { return y * width + x; }

    /**
     * Кидає {@link IndexOutOfBoundsException}, якщо координати поза межами карти.
     *
     * @param x X
     * @param y Y
     * @throws IndexOutOfBoundsException якщо координати некоректні
     */
    private void checkBounds(int x, int y) {
        if (!inBounds(x, y)) throw new IndexOutOfBoundsException("(" + x + "," + y + ")");
    }
}