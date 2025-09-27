package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

public class WorkerDroid extends Droid {

    public static final int REPAIR_AP_COST = 1;
    public static final int REPAIR_AMOUNT  = 20;
    public static final int REPAIR_RANGE   = 2;

    public static final int BUILD_AP_COST  = 1;
    public static final int BUILD_COOLDOWN_TURNS = 1;

    public static final int DEMOLISH_AP_COST = 1;

    private int buildCooldown = 0;

    public WorkerDroid() {
        super("Worker", 25, 100, 10, 2, 1, 1);
    }

    public int getBuildCooldown() { return buildCooldown; }

    /** Викликати на початку власного ходу (BattleController already does it). */
    public void onEndOfTurn() {
        if (buildCooldown > 0) buildCooldown--;
    }

    /** Repair союзника в радіусі 2. */
    public int repair(Droid ally, BattleField bf, int availableAp, boolean allowOverheal) {
        if (!isAlive() || ally == null || !ally.isAlive()) return 0;
        if (availableAp < REPAIR_AP_COST) return 0;
        if (bf == null) return 0;

        int dx = Math.abs(getX() - ally.getX());
        int dy = Math.abs(getY() - ally.getY());
        if (Math.max(dx, dy) > REPAIR_RANGE) return 0;

        int before = ally.getHp();
        ally.heal(REPAIR_AMOUNT);
        return (ally.getHp() > before) ? REPAIR_AP_COST : 0;
    }

    /** Build: тільки суміжна клітинка, яка вільна і не перешкода. */
    public int buildBarricade(BattleField bf, int x, int y, int availableAp) {
        if (!isAlive()) return 0;
        if (availableAp < BUILD_AP_COST) return 0;
        if (buildCooldown > 0) return 0;
        if (bf == null) return 0;

        if (!bf.inBounds(x, y)) return 0;
        int dx = Math.abs(x - getX()), dy = Math.abs(y - getY());
        if (Math.max(dx, dy) != 1) return 0;           // лише суміжна
        if (bf.isObstacle(x, y)) return 0;             // вже є стіна
        if (bf.isOccupied(x, y)) return 0;             // не будуємо поверх юніта

        boolean ok = bf.setObstacle(x, y, true);
        if (!ok) return 0;

        buildCooldown = BUILD_COOLDOWN_TURNS;
        return BUILD_AP_COST;
    }

    /** Demolish: тільки суміжна клітинка з перешкодою. */
    public int demolish(BattleField bf, int x, int y, int availableAp) {
        if (!isAlive()) return 0;
        if (availableAp < DEMOLISH_AP_COST) return 0;
        if (bf == null) return 0;

        if (!bf.inBounds(x, y)) return 0;
        int dx = Math.abs(x - getX()), dy = Math.abs(y - getY());
        if (Math.max(dx, dy) != 1) return 0;           // лише суміжна
        if (!bf.isObstacle(x, y)) return 0;            // нема чого зносити

        boolean ok = bf.setObstacle(x, y, false);
        if (!ok) return 0;

        return DEMOLISH_AP_COST;
    }
}
