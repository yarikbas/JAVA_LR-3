package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Worker — саппорт/інженер.
 * Уміє:
 *  - repair(): лікувати союзника в радіусі (2) — 20 HP за 1 AP (LoS за бажанням).
 *  - buildBarricade(): поставити перешкоду на сусідню клітинку — 1 AP (із КД).
 *  - demolish(): прибрати перешкоду на сусідній клітинці — 1 AP.
 *
 * Примітка: перевірку "союзник/ворог" має робити контролер бою (тут для простоти — будь-який target).
 */
public class WorkerDroid extends Droid {

    // Баланс/варіанти
    public static final int REPAIR_AP_COST = 1;
    public static final int REPAIR_RANGE   = 2;    // Chebyshev-дистанція
    public static final int REPAIR_AMOUNT  = 20;

    public static final int BUILD_AP_COST  = 1;
    public static final int DEMOLISH_AP_COST = 1;
    public static final int BUILD_COOLDOWN_TURNS = 1; // щоб не спамити барикадами

    private int buildCooldown = 0;

    public WorkerDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        // Базова атака слабка; головне — утиліті.
        super("Worker", 25, 100, 30, 2, 2, 1);
        setDistanceMetric(DistanceMetric.CHEBYSHEV);
    }

    // ---------- Життєвий цикл ----------
    public int getBuildCooldown() { return buildCooldown; }

    /** Викликати наприкінці ХОДУ юніта. */
    public void onEndOfTurn() {
        if (buildCooldown > 0) buildCooldown--;
    }

    // ---------- Дії інженера ----------

    /**
     * Ремонт союзника на відстані REPAIR_RANGE. Не витрачає LoS за замовчуванням (можеш вимк/увімкнути).
     * @return витрачені AP (0, якщо не спрацювало)
     */
    public int repair(Droid target, BattleField bf, int availableAp, boolean requireLoS) {
        if (!isAlive() || target == null || !target.isAlive()) return 0;
        if (availableAp < REPAIR_AP_COST) return 0;

        // Тимчасово перевіримо дальність вручну під цю дію (вона не пов’язана з бойовим range).
        int dx = Math.abs(target.getX() - getX());
        int dy = Math.abs(target.getY() - getY());
        if (Math.max(dx, dy) > REPAIR_RANGE) return 0;

        if (requireLoS && bf != null && !bf.hasLineOfSight(getX(), getY(), target.getX(), target.getY()))
            return 0;

        // Лікуємо (через публічний heal у базі)
        target.heal(REPAIR_AMOUNT);
        return REPAIR_AP_COST;
    }

    /**
     * Побудувати барикаду (перешкоду) на сусідній клітинці (Chebyshev 1).
     * @return витрачені AP
     */
    public int buildBarricade(BattleField bf, int tx, int ty, int availableAp) {
        if (!isAlive() || bf == null) return 0;
        if (availableAp < BUILD_AP_COST) return 0;
        if (buildCooldown > 0) return 0;

        int dx = Math.abs(tx - getX());
        int dy = Math.abs(ty - getY());
        if (Math.max(dx, dy) > 1) return 0;                 // лише сусідні клітинки
        if (!bf.inBounds(tx, ty) || bf.isObstacle(tx, ty)) return 0;

        bf.setObstacle(tx, ty);
        buildCooldown = BUILD_COOLDOWN_TURNS;
        return BUILD_AP_COST;
    }

    /**
     * Демонтувати перешкоду на сусідній клітинці (Chebyshev 1).
     * @return витрачені AP
     */
    public int demolish(BattleField bf, int tx, int ty, int availableAp) {
        if (!isAlive() || bf == null) return 0;
        if (availableAp < DEMOLISH_AP_COST) return 0;

        int dx = Math.abs(tx - getX());
        int dy = Math.abs(ty - getY());
        if (Math.max(dx, dy) > 1) return 0;
        if (!bf.inBounds(tx, ty) || !bf.isObstacle(tx, ty)) return 0;

        bf.setEmpty(tx, ty);
        return DEMOLISH_AP_COST;
    }

    @Override
    public String toString() {
        return super.toString() + " buildCD=" + buildCooldown;
    }
}
