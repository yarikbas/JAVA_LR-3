package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Bulwark — важкий танк із "щитова стійка":
 * - Активується за AP і триває до кінця ходу (керується контролером бою).
 * - Під щитом: зменшує вхідний урон, але не може рухатися і слабше б'є.
 * - Має кулдаун на повторне включення, щоб не тримати 100% uptime.
 */
public class BulwarkDroid extends Droid {

    // ---- Балансні константи (легко підкручувати) ----
    public static final int SHIELDED_STANCE_AP_COST = 1;  // AP для активації стійки
    public static final int SHIELDED_DR_PCT = 50;         // зменшення отриманого урону у відсотках
    public static final int SHIELDED_OUTGOING_PENALTY_PCT = 25; // зменшення свого урону під щитом
    public static final int SHIELDED_COOLDOWN_TURNS = 1;  // КД після завершення стійки (у повних ходах)

    // ---- Стан ----
    private boolean shieldActive = false;
    private int shieldCooldown = 0;

    public BulwarkDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Bulwark", 30, 200, 20, 1, 2, 1);
        // танк б’ється і рухається у 8 напрямах — Chebyshev (за замовчуванням і так у базі)
    }

    // ----------------- Публічний інтерфейс для контролера бою -----------------

    /** Чи активна щитова стійка прямо зараз. */
    public boolean isShieldActive() { return shieldActive; }

    /** Скільки AP потрібно для активації щитової стійки. */
    public int getShieldedStanceCost() { return SHIELDED_STANCE_AP_COST; }

    /** Скільки ходів ще триватиме КД на повторну активацію. */
    public int getShieldCooldown() { return shieldCooldown; }

    /**
     * Спроба увімкнути щитову стійку.
     * @param availableAp доступні AP цього юніта на поточний момент
     * @return фактично витрачені AP (0 якщо не вдалось ввімкнути)
     */
    public int startShieldedStance(int availableAp) {
        if (!isAlive()) return 0;
        if (shieldActive) return 0;                   // вже активна
        if (shieldCooldown > 0) return 0;             // ще кд
        if (availableAp < SHIELDED_STANCE_AP_COST) return 0;

        shieldActive = true;
        return SHIELDED_STANCE_AP_COST;
    }

    /**
     * Викликає контролер бою наприкінці ХОДУ цього юніта.
     * - Знімає щит, якщо був активний, і ставить КД.
     * - Тікає кулдаун, якщо був.
     */
    public void onEndOfTurn() {
        if (shieldActive) {
            shieldActive = false;
            shieldCooldown = SHIELDED_COOLDOWN_TURNS;
        } else if (shieldCooldown > 0) {
            shieldCooldown--;
        }
    }

    // ----------------- Перекриття поведінки під щитом -----------------

    /**
     * Під щитом рух заборонений: «укорінений» у позиції.
     */
    @Override
    public boolean step(BattleField bf, int dx, int dy) {
        if (shieldActive) return false;
        return super.step(bf, dx, dy);
    }

    /**
     * Під щитом атака можлива, але з меншим вихідним уронажем.
     * Усе інше (дальність, LoS, alive, AP) перевіряє базовий метод.
     */
    @Override
    public int attack(Droid target, BattleField bf, int availableAp) {
        if (!isAlive()) return 0;
        if (target == null || !target.isAlive()) return 0;

        // Якщо не вистачає AP на базову атаку — одразу вихід.
        if (availableAp < getAttackApCost()) return 0;

        // Тимчасово застосуємо штраф вихідного урону під щитом.
        // Акуратно: не міняємо поле dmg назавжди, лише розраховуємо ефективний удар.
        int dealt = getDmg();
        if (shieldActive && SHIELDED_OUTGOING_PENALTY_PCT > 0) {
            dealt = Math.max(0, dealt - dealt * SHIELDED_OUTGOING_PENALTY_PCT / 100);
        }

        // Щоб використати перерахований урон, зробимо локальну «атака з кастомним dmg»
        // через невелику прокладку: якщо всі перевірки бази пройдуть, завдамо урон вручну.
        // Для цього дублюємо базові перевірки (вони прості й стабільні).

        if (!isInRange(target)) return 0;
        if (bf != null && !canSeeTarget(bf, target)) return 0;

        // Застосовуємо шкоду і викликаємо хук, імітуючи успішну атаку.
        target.receiveDamage(dealt);
        onAttackDealt(target, dealt);
        return getAttackApCost();
    }

    /**
     * Отримання урону: під щитом зменшуємо вхідний урон на SHIELDED_DR_PCT%.
     * Мінімум 1, якщо amount > 0 (щоб було відчуття "chip damage").
     */
    @Override
    public void receiveDamage(int amount) {
        if (!isAlive() || amount <= 0) return;

        int taken = amount;
        if (shieldActive && SHIELDED_DR_PCT > 0) {
            taken = amount - amount * SHIELDED_DR_PCT / 100;
            if (taken <= 0 && amount > 0) taken = 1; // мінімальний чіп-урон
        }
        super.receiveDamage(taken);
    }

    @Override
    public String toString() {
        return super.toString()
                + " shield=" + (shieldActive ? "ON" : "OFF")
                + " cd=" + shieldCooldown;
    }
}
