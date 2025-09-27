package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * {@code WorkerDroid} — інженер-підтримка:
 * <ul>
 *   <li><b>Repair</b> — лікує союзника на фіксовану величину у межах радіуса;</li>
 *   <li><b>Build Barricade</b> — ставить перешкоду на суміжній клітинці з кулдауном;</li>
 *   <li><b>Demolish</b> — руйнує перешкоду на суміжній клітинці.</li>
 * </ul>
 *
 * <h3>AP-модель</h3>
 * Усі методи активних дій повертають кількість AP, які треба списати з пулу
 * (0 — дія не відбулася). Облік AP виконує контролер бою.
 *
 * <h3>Взаємодія з картою</h3>
 * Для будівництва/демонтажу використовуються методи карти:
 * {@link BattleField#isObstacle(int, int)}, {@link BattleField#isOccupied(int, int)},
 * {@link BattleField#setObstacle(int, int, boolean)}.
 *
 * <h3>Життєвий цикл кулдауну</h3>
 * Метод {@link #onEndOfTurn()} має викликатися <b>на початку власного ходу</b> Worker'а
 * (така ж конвенція, як і для Runner/Marksman в цьому проєкті) — саме там зменшується КД будівництва.
 */
public class WorkerDroid extends Droid {

    /** Вартість Repair у AP. */
    public static final int REPAIR_AP_COST = 1;
    /** Скільки HP відновлює Repair. */
    public static final int REPAIR_AMOUNT  = 20;
    /** Радіус Repair (Chebyshev). */
    public static final int REPAIR_RANGE   = 2;

    /** Вартість Build у AP. */
    public static final int BUILD_AP_COST  = 1;
    /** Кулдаун Build у ходах (відраховується на початку власного ходу). */
    public static final int BUILD_COOLDOWN_TURNS = 1;

    /** Вартість Demolish у AP. */
    public static final int DEMOLISH_AP_COST = 1;

    /** Поточний кулдаун можливості будувати барикаду. */
    private int buildCooldown = 0;

    /**
     * Створює Worker з фіксованими статами:
     * name: {@code "Worker"}, cost: 25, maxHp: 100, dmg: 10, ms: 2, range: 1, attackApCost: 1.
     */
    public WorkerDroid() {
        super("Worker", 25, 100, 10, 2, 1, 1);
    }

    /**
     * @return кількість ходів до готовності дії Build (0 — можна будувати)
     */
    public int getBuildCooldown() { return buildCooldown; }

    /**
     * Зменшує кулдаун Build на 1.
     * <p><b>Конвенція:</b> викликається <b>на початку власного ходу</b> Worker'а,
     * щоб ефект будівництва «переживав» ворожий хід і ставав доступним
     * безпосередньо перед власними діями.</p>
     */
    public void onEndOfTurn() {
        if (buildCooldown > 0) buildCooldown--;
    }

    /**
     * Лікує союзника в радіусі {@value #REPAIR_RANGE} на {@value #REPAIR_AMOUNT} HP.
     *
     * <p>Перевірки: живість цілі, достатність AP, null-карта, радіус Chebyshev. Перегрів (overheal)
     * не допускається базовим {@link #heal(int)} — HP не перевищує {@link #getMaxHp()}.
     * Параметр {@code allowOverheal} зарезервований (нині не використовується).</p>
     *
     * @param ally цільовий союзний дроїд
     * @param bf карта бою (використовується для узгодженості інтерфейсу; тут не обов'язкова)
     * @param availableAp доступні AP виконавця
     * @param allowOverheal зарезервовано; наразі ігнорується (overheal не здійснюється)
     * @return {@value #REPAIR_AP_COST} якщо лікування змінило HP, або 0 якщо дія не відбулась
     */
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

    /**
     * Будує барикаду на суміжній (Chebyshev-відстань 1) вільній, не зайнятій і не перешкодженій клітинці.
     * Встановлює кулдаун {@value #BUILD_COOLDOWN_TURNS} при успіху.
     *
     * <p>Перевірки: живість, AP, КД, межі карти, суміжність, відсутність перешкоди та юніта на клітинці.
     * Використовує {@link BattleField#setObstacle(int, int, boolean)} для створення перешкоди.</p>
     *
     * @param bf карта бою
     * @param x координата X цільової клітинки
     * @param y координата Y цільової клітинки
     * @param availableAp доступні AP виконавця
     * @return {@value #BUILD_AP_COST} при успішному будівництві, інакше 0
     */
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

    /**
     * Руйнує перешкоду на суміжній (Chebyshev-відстань 1) клітинці.
     *
     * <p>Перевірки: живість, AP, межі карти, суміжність, наявність перешкоди.
     * Використовує {@link BattleField#setObstacle(int, int, boolean)} для зняття перешкоди.</p>
     *
     * @param bf карта бою
     * @param x координата X цільової клітинки
     * @param y координата Y цільової клітинки
     * @param availableAp доступні AP виконавця
     * @return {@value #DEMOLISH_AP_COST} при успіху, інакше 0
     */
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
