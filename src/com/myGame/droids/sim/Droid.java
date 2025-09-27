package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Базовий абстрактний клас ігрового юніта <b>Droid</b>.
 *
 * <h2>Дизайн та контракт</h2>
 * <ul>
 *   <li><b>AP (очки дій)</b> НЕ зберігаються в дроїді — їх облік веде контролер бою.
 *       Публічні методи бойових дій (напр. {@link #attack(Droid, BattleField, int)})
 *       повертають, <em>скільки AP було б витрачено</em> (0 — якщо дія не відбулась).</li>
 *   <li><b>Перевірка дальності та лінії огляду</b>:
 *       {@link #isInRange(Droid)} рахує геометричну відстань за заданою метрикою,
 *       {@link #canSeeTarget(BattleField, Droid)} делегує перевірку до карти.</li>
 *   <li><b>Рух</b> — покроковий: {@link #step(BattleField, int, int)} змінює позицію на 1 клітинку,
 *       складні маршрути (BFS/шлях) реалізує зовнішній контролер.</li>
 * </ul>
 *
 * <p>Класи-нащадки можуть перевизначати гачки:
 * {@link #onAttackDealt(Droid, int)}, {@link #onDamaged(int)}, {@link #onDeath()},
 * а також самі дії (наприклад, атака зі зміненим уроном тощо).</p>
 */
public abstract class Droid {

    /**
     * Метрика відстані для обчислення «радіусу» атаки ({@link #range}).
     * <ul>
     *   <li>{@link #MANHATTAN} — |dx| + |dy|</li>
     *   <li>{@link #CHEBYSHEV} — max(|dx|, |dy|) (зручно для 8-напрямного ґріда)</li>
     *   <li>{@link #EUCLIDEAN} — sqrt(dx²+dy²) порівнюється з цілим {@link #range}</li>
     * </ul>
     */
    public enum DistanceMetric { MANHATTAN, CHEBYSHEV, EUCLIDEAN }

    // ---------- Ідентифікація ----------
    /** Лічильник для генерації унікальних ідентифікаторів. */
    private static final AtomicInteger COUNTER = new AtomicInteger(1);
    /** Унікальний ідентифікатор дроїда (наприклад, "D7"). */
    protected final String id = "D" + COUNTER.getAndIncrement();
    /** Людинозрозуміле ім'я класу дроїда (наприклад, "Marksman"). */
    protected final String name;

    // ---------- Стати ----------
    /** Вартість для фази драфту/балансу. */
    protected final int cost;
    /** Максимальні очки здоров'я. */
    protected final int maxHp;
    /** Поточні очки здоров'я. */
    protected int hp;
    /** Базовий урон базової атаки. */
    protected final int dmg;
    /** Швидкість пересування: макс. клітинок, які може пройти за «один рух». */
    protected final int ms;
    /** Радіус атаки (за обраною {@link DistanceMetric}). */
    protected final int range;
    /** Вартість базової атаки в AP. */
    protected final int attackApCost;

    /** Обрана метрика для розрахунку дальності; за замовчуванням {@link DistanceMetric#CHEBYSHEV}. */
    protected DistanceMetric distanceMetric = DistanceMetric.CHEBYSHEV;

    // ---------- Положення/стан ----------
    /** Позиція X на карті. */
    protected int x;
    /** Позиція Y на карті. */
    protected int y;
    /** Прапорець життя (false — мертвий, не може діяти/рухатись/атакувати). */
    protected boolean alive = true;

    /**
     * Конструктор базового дроїда.
     *
     * @param name          назва (не null)
     * @param cost          вартість (>= 0)
     * @param maxHp         максимальне HP (> 0)
     * @param dmg           урон базової атаки (>= 0)
     * @param ms            швидкість пересування/макс. кроків за «один рух» (>= 0)
     * @param range         радіус атаки (>= 0), інтерпретується згідно {@link #distanceMetric}
     * @param attackApCost  вартість базової атаки в AP (>= 0)
     * @throws IllegalArgumentException якщо будь-який параметр має некоректне значення
     * @throws NullPointerException     якщо {@code name} дорівнює null
     */
    public Droid(String name, int cost, int maxHp, int dmg, int ms, int range, int attackApCost) {
        this.name = Objects.requireNonNull(name, "name");
        if (cost < 0 || maxHp <= 0 || dmg < 0 || ms < 0 || range < 0 || attackApCost < 0)
            throw new IllegalArgumentException("Bad stats");
        this.cost = cost;
        this.maxHp = maxHp;
        this.hp = maxHp;
        this.dmg = dmg;
        this.ms = ms;
        this.range = range;
        this.attackApCost = attackApCost;
    }

    // ---------- Геттери ----------

    /** @return унікальний ідентифікатор (наприклад, "D3") */
    public String getId() { return id; }

    /** @return назва класу дроїда (наприклад, "Runner") */
    public String getName() { return name; }

    /** @return вартість у драфті/балансі */
    public int getCost() { return cost; }

    /** @return максимально можливі HP */
    public int getMaxHp() { return maxHp; }

    /** @return поточні HP */
    public int getHp() { return hp; }

    /** @return базовий урон базової атаки */
    public int getDmg() { return dmg; }

    /** @return швидкість пересування (клітинок за «рух») */
    public int getMs() { return ms; }

    /** @return радіус атаки (за метрикою {@link #getDistanceMetric()}) */
    public int getRange() { return range; }

    /** @return вартість базової атаки в AP */
    public int getAttackApCost() { return attackApCost; }

    /** @return координата X на карті */
    public int getX() { return x; }

    /** @return координата Y на карті */
    public int getY() { return y; }

    /** @return {@code true}, якщо юніт живий */
    public boolean isAlive() { return alive; }

    /** @return поточна метрика відстані для поля {@link #range} */
    public DistanceMetric getDistanceMetric() { return distanceMetric; }

    /**
     * Встановити метрику відстані для розрахунку {@link #isInRange(Droid)}.
     *
     * @param metric нова метрика (не null)
     * @throws NullPointerException якщо {@code metric} == null
     */
    public void setDistanceMetric(DistanceMetric metric) { this.distanceMetric = Objects.requireNonNull(metric, "metric"); }

    // ---------- Розміщення ----------

    /**
     * Примусово виставити координати без перевірок.
     * Використовується під час ініціалізації або спеціальних ефектів.
     *
     * @param x X
     * @param y Y
     */
    public void placeAt(int x, int y) { this.x = x; this.y = y; }

    /**
     * Розмістити дроїда на карті з перевіркою меж і перешкод.
     * <p>Перевірку зайнятості іншими юнітами виконує контролер бою.</p>
     *
     * @param bf карта (не null)
     * @param x  X
     * @param y  Y
     * @return {@code true}, якщо успішно розміщено
     */
    public boolean placeOn(BattleField bf, int x, int y) {
        if (bf == null) return false;
        if (!bf.inBounds(x, y) || bf.isObstacle(x, y)) return false;
        this.x = x; this.y = y;
        return true;
    }

    // ---------- Бойові події ----------

    /**
     * Отримати пошкодження.
     * <ul>
     *   <li>ігнорує невалідні значення та удари по мертвому,</li>
     *   <li>зменшує HP, при досягненні 0 встановлює {@link #alive} = false і викликає {@link #onDeath()},</li>
     *   <li>інакше викликає {@link #onDamaged(int)}.</li>
     * </ul>
     *
     * @param amount кількість шкоди (&gt; 0)
     */
    public void receiveDamage(int amount) {
        if (!alive || amount <= 0) return;
        hp = Math.max(0, hp - amount);
        if (hp == 0) { alive = false; onDeath(); }
        else onDamaged(amount);
    }

    /**
     * Вилікувати юніта (не перевищує {@link #maxHp}).
     *
     * @param amount кількість лікування (&gt; 0)
     */
    public void heal(int amount) {
        if (!alive || amount <= 0) return;
        hp = Math.min(maxHp, hp + amount);
    }

    /** Гачок: викликається при смерті (для нащадків). */
    protected void onDeath() {}

    /**
     * Гачок: викликається при отриманні пошкодження (для нащадків).
     *
     * @param amount фактична отримана шкода
     */
    protected void onDamaged(int amount) {}

    // ---------- Дальність і огляд ----------

    /**
     * Перевіряє, чи знаходиться {@code target} у радіусі {@link #range}
     * відповідно до поточної метрики {@link #distanceMetric}.
     *
     * @param target ціль
     * @return {@code true}, якщо ціль у межах дальності
     */
    public boolean isInRange(Droid target) {
        if (target == null) return false;
        int dx = Math.abs(this.x - target.x);
        int dy = Math.abs(this.y - target.y);
        return switch (distanceMetric) {
            case MANHATTAN -> dx + dy <= range;
            case CHEBYSHEV -> Math.max(dx, dy) <= range;
            case EUCLIDEAN -> (dx * dx + dy * dy) <= (long) range * range;
        };
    }

    /**
     * Перевіряє наявність лінії огляду до цілі, делегуючи до карти.
     *
     * @param bf     карта
     * @param target ціль
     * @return {@code true}, якщо немає перешкод між поточною позицією та ціллю
     */
    public boolean canSeeTarget(BattleField bf, Droid target) {
        if (bf == null || target == null) return false;
        return bf.hasLineOfSight(this.x, this.y, target.x, target.y);
    }

    /**
     * Спроба виконати базову атаку по {@code target}.
     * <p>Перевіряє: живість, достатність AP, дальність і LoS.
     * Успіх — наноситься {@link #dmg}, викликається {@link #onAttackDealt(Droid, int)},
     * і повертається {@link #attackApCost}; інакше — 0.</p>
     *
     * @param target       ціль (живий дроїд)
     * @param bf           карта (для LoS), може бути null — тоді LoS не перевіряється
     * @param availableAp  доступні очки дій у викликача
     * @return витрачені AP (0 — якщо атака не відбулася)
     */
    public int attack(Droid target, BattleField bf, int availableAp) {
        if (!alive || target == null || !target.alive) return 0;
        if (availableAp < attackApCost) return 0;
        if (!isInRange(target)) return 0;
        if (bf != null && !canSeeTarget(bf, target)) return 0;
        target.receiveDamage(dmg);
        onAttackDealt(target, dmg);
        return attackApCost;
    }

    /**
     * Гачок: викликається після успішної базової атаки (для нащадків).
     *
     * @param target       ціль
     * @param dealtDamage  фактична кількість нанесеної шкоди
     */
    protected void onAttackDealt(Droid target, int dealtDamage) {}

    // ---------- Рух ----------

    /**
     * Спроба зробити один крок на {@code (dx,dy)}.
     * <p>Перевіряє межі карти та перешкоди (але НЕ зайнятість — нею керує контролер).
     * У разі успіху змінює {@link #x}/{@link #y} і повертає {@code true}.</p>
     *
     * @param bf карта (не null)
     * @param dx зсув по X у діапазоні [-1..1]
     * @param dy зсув по Y у діапазоні [-1..1]
     * @return {@code true}, якщо крок виконано
     */
    public boolean step(BattleField bf, int dx, int dy) {
        if (!alive || bf == null) return false;
        int nx = x + dx, ny = y + dy;
        if (!bf.inBounds(nx, ny) || bf.isObstacle(nx, ny)) return false;
        x = nx; y = ny;
        return true;
    }

    /**
     * Примітивне «жадібне» зближення до точки {@code (tx,ty)} максимум на {@link #ms} кроків.
     * <p>Зупиняється при перешкоді або межі. Корисно для простих ботів/скриптів.</p>
     *
     * @param bf карта
     * @param tx ціль X
     * @param ty ціль Y
     * @return фактична кількість зроблених кроків
     */
    public int moveTowards(BattleField bf, int tx, int ty) {
        if (!alive || bf == null || ms <= 0) return 0;
        int moved = 0;
        for (int i = 0; i < ms; i++) {
            int dx = Integer.compare(tx, x);
            int dy = Integer.compare(ty, y);
            if ((dx != 0 || dy != 0) && step(bf, dx, dy)) { moved++; continue; }
            if (dx != 0 && step(bf, dx, 0)) { moved++; continue; }
            if (dy != 0 && step(bf, 0, dy)) { moved++; continue; }
            break;
        }
        return moved;
    }

    // ---------- Стандартні методи Object ----------

    @Override
    public String toString() {
        return name + " [" + id + "] " + (alive ? "ALIVE" : "DEAD")
                + " HP=" + hp + "/" + maxHp
                + " pos=(" + x + "," + y + ")"
                + " dmg=" + dmg
                + " ms=" + ms
                + " range=" + range
                + " atkAP=" + attackApCost
                + " metric=" + distanceMetric;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Droid d)) return false;
        return id.equals(d.id);
    }

    @Override
    public int hashCode() { return id.hashCode(); }
}
