package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Базовий клас юніта "Droid".
 * Містить ідентифікатор, стати, позицію на карті, перевірку дальності/LoS, базові дії бою та руху.
 *
 * Дизайн:
 * - AP (очки дій) не зберігаються в самому дроїді — їх облік робить контролер бою.
 *   Метод attack(...) повертає, скільки AP було б витрачено (0 якщо атака не відбулася).
 * - Перевірка лінії огляду делегована карті (BattleField.hasLineOfSight).
 * - Пересування — крок за кроком до цілі з перевіркою перешкод. Для pathfinding варто мати окремий сервіс.
 */
public abstract class Droid {

    /** Вимірювання дальності для "range". */
    public enum DistanceMetric {
        /** Манхеттенська відстань: |dx| + |dy| (рух хрестом, 4 напрями). */
        MANHATTAN,
        /** Чебишевська відстань: max(|dx|, |dy|) (8 напрямів). */
        CHEBYSHEV,
        /** Евклідова (класична), порівнюється з цілим range. */
        EUCLIDEAN
    }

    // ---------- Ідентифікація ----------
    private static final AtomicInteger COUNTER = new AtomicInteger(1);
    protected final String id = "D" + COUNTER.getAndIncrement();
    protected final String name;

    // ---------- Стати ----------
    protected final int cost;
    protected final int maxHp;
    protected int hp;
    protected final int dmg;
    protected final int ms;        // movement speed: максимум клітинок за хід простим кроком
    protected final int range;     // радіус атаки (за metric)
    protected final int attackApCost;

    // Налаштування метрики дальності (за замовчуванням CHEBYSHEV — зручно для 8-напрямного ґріда)
    protected DistanceMetric distanceMetric = DistanceMetric.CHEBYSHEV;

    // ---------- Положення/стан ----------
    protected int x, y;
    protected boolean alive = true;

    // ---------- Конструкція ----------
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
    public String getId() { return id; }
    public String getName() { return name; }
    public int getCost() { return cost; }
    public int getMaxHp() { return maxHp; }
    public int getHp() { return hp; }
    public int getDmg() { return dmg; }
    public int getMs() { return ms; }
    public int getRange() { return range; }
    public int getAttackApCost() { return attackApCost; }
    public int getX() { return x; }
    public int getY() { return y; }
    public boolean isAlive() { return alive; }
    public DistanceMetric getDistanceMetric() { return distanceMetric; }

    public void setDistanceMetric(DistanceMetric metric) {
        this.distanceMetric = Objects.requireNonNull(metric, "metric");
    }

    // ---------- Розміщення ----------
    /** Розміщення без перевірок карти (відповідальність викликача). */
    public void placeAt(int x, int y) { this.x = x; this.y = y; }

    /**
     * Розмістити на карті з перевіркою меж і відсутності перешкоди.
     * (BattleField не знає про зайнятість іншими дроїдами — це має перевіряти контролер бою).
     */
    public boolean placeOn(BattleField bf, int x, int y) {
        if (bf == null) return false;
        if (!bf.inBounds(x, y) || bf.isObstacle(x, y)) return false;
        this.x = x; this.y = y;
        return true;
    }

    // ---------- Бойові події ----------
    public void receiveDamage(int amount) {
        if (!alive || amount <= 0) return;
        hp = Math.max(0, hp - amount);
        if (hp == 0) {
            alive = false;
            onDeath();
        } else {
            onDamaged(amount);
        }
    }

    /** Лікування без перевищення maxHp; мертвого лікувати не можна. */
    public void heal(int amount) {
        if (!alive || amount <= 0) return;
        hp = Math.min(maxHp, hp + amount);
    }

    /** Викликається при смерті — нащадки можуть перевизначити (дроп, ефекти тощо). */
    protected void onDeath() {}

    /** Викликається при отриманні пошкодження — нащадки можуть перевизначити (анім, логи). */
    protected void onDamaged(int amount) {}

    // ---------- Дальність і огляд ----------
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

    /** Перевірка LoS через карту. Ціль дозволена навіть якщо стоїть у перешкоді (поведінка BattleField). */
    public boolean canSeeTarget(BattleField bf, Droid target) {
        if (bf == null || target == null) return false;
        return bf.hasLineOfSight(this.x, this.y, target.x, target.y);
    }

    /**
     * Атака з перевіркою alive/інпутів/дальності/LoS.
     * @param target ціль
     * @param bf карта для перевірки лінії огляду
     * @param availableAp доступні AP (зовнішній лічильник)
     * @return фактично витрачені AP (0, якщо атака не відбулася)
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

    /** Викликається після успішної атаки; нащадки можуть реалізувати ефекти (lifesteal, bleed, тощо). */
    protected void onAttackDealt(Droid target, int dealtDamage) {}

    // ---------- Рух ----------
    /**
     * Спроба переміститися на одну клітинку (dx,dy) якщо не за межею і не в перешкоду.
     * @return true якщо крок виконано
     */
    public boolean step(BattleField bf, int dx, int dy) {
        if (!alive || bf == null) return false;
        int nx = x + dx, ny = y + dy;
        if (!bf.inBounds(nx, ny) || bf.isObstacle(nx, ny)) return false;
        x = nx; y = ny;
        return true;
    }

    /**
     * Примітивне зближення до (tx,ty) на ≤ ms кроків за хід (жадібне; без pathfinding).
     * Зупиняється при перешкоді/межі. Повертає скільки кроків зроблено.
     */
    public int moveTowards(BattleField bf, int tx, int ty) {
        if (!alive || bf == null || ms <= 0) return 0;
        int moved = 0;
        for (int i = 0; i < ms; i++) {
            int dx = Integer.compare(tx, x);
            int dy = Integer.compare(ty, y);

            // Вибір порядку кроків: спробуємо діагонально (dx,dy), потім по одній осі.
            if ((dx != 0 || dy != 0) && step(bf, dx, dy)) { moved++; continue; }
            if (dx != 0 && step(bf, dx, 0)) { moved++; continue; }
            if (dy != 0 && step(bf, 0, dy)) { moved++; continue; }

            // Упёрлись — далі не йдемо (без pathfinding).
            break;
        }
        return moved;
    }

    // ---------- Допоміжне ----------
    @Override
    public String toString() {
        return name + " [" + id + "] "
                + (alive ? "ALIVE" : "DEAD")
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
    public int hashCode() {
        return id.hashCode();
    }
}
