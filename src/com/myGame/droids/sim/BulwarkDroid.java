package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Клас {@code BulwarkDroid} — танк із «щитною стійкою».
 *
 * <h2>Механіка щита</h2>
 * <ul>
 *   <li>Активується за {@value #SHIELDED_STANCE_AP_COST} AP викликом
 *       {@link #startShieldedStance(int)} у свій хід.</li>
 *   <li>Після активації щит <b>залишається увімкненим до початку НАСТУПНОГО власного ходу</b>
 *       (тобто покриває весь ворожий хід).</li>
 *   <li>На початку власного ходу контролер бою повинен викликати
 *       {@link #onStartOfTurn()} — щит вимикається і встановлюється кулдаун.</li>
 *   <li>Під щитом:
 *     <ul>
 *       <li>вхідний урон зменшується на {@value #SHIELDED_DR_PCT}% ({@link #receiveDamage(int)}),</li>
 *       <li>рух заборонений ({@link #step(BattleField, int, int)} повертає {@code false}),</li>
 *       <li>вихідний урон базової атаки зменшується на
 *           {@value #SHIELDED_OUTGOING_PENALTY_PCT}% ({@link #attack(Droid, BattleField, int)}).</li>
 *     </ul>
 *   </li>
 *   <li>Після вимкнення щита стартує кулдаун у {@value #SHIELDED_COOLDOWN_TURNS} хід(и).</li>
 * </ul>
 *
 * <p><b>Інтеграція з контролером:</b>
 * Викликайте {@link #onStartOfTurn()} на початку ходу команди, де ходитиме цей Bulwark.
 * Це гарантує, що щит діє протягом повного ворожого ходу і вимикається перед власними діями.</p>
 */
public class BulwarkDroid extends Droid {

    /** Вартість активації щита в AP. */
    public static final int SHIELDED_STANCE_AP_COST = 1;
    /** Зменшення вхідної шкоди під щитом у відсотках. */
    public static final int SHIELDED_DR_PCT = 50;
    /** Зменшення вихідної шкоди (базова атака) під щитом у відсотках. */
    public static final int SHIELDED_OUTGOING_PENALTY_PCT = 25;
    /** Тривалість кулдауну щита після вимкнення (у повних ходах). */
    public static final int SHIELDED_COOLDOWN_TURNS = 1;

    /** Прапорець активності щита. */
    private boolean shieldActive = false;
    /** Поточний залишок кулдауну щита (у ходах). */
    private int shieldCooldown = 0;

    /**
     * Створює танка Bulwark із фіксованими статами.
     * <ul>
     *   <li>name: {@code "Bulwark"}</li>
     *   <li>cost: {@code 30}</li>
     *   <li>maxHp: {@code 200}</li>
     *   <li>dmg: {@code 20}</li>
     *   <li>ms: {@code 1}</li>
     *   <li>range: {@code 2}</li>
     *   <li>attackApCost: {@code 1}</li>
     * </ul>
     */
    public BulwarkDroid() {
        super("Bulwark", 30, 200, 20, 1, 2, 1);
    }

    /**
     * @return {@code true}, якщо щитна стійка активна просто зараз
     */
    public boolean isShieldActive() { return shieldActive; }

    /**
     * @return скільки ходів залишилось до можливості знову увімкнути щит
     */
    public int getShieldCooldown() { return shieldCooldown; }

    /**
     * Спроба увімкнути щитну стійку.
     *
     * <p>Успіх можливий, якщо юніт живий, щит неактивний, кулдаун нульовий
     * і доступно не менше {@value #SHIELDED_STANCE_AP_COST} AP.</p>
     *
     * @param availableAp доступні AP цього юніта на поточний момент
     * @return витрачені AP ({@value #SHIELDED_STANCE_AP_COST}) або {@code 0}, якщо активація не відбулась
     */
    public int startShieldedStance(int availableAp) {
        if (!isAlive()) return 0;
        if (shieldActive) return 0;
        if (shieldCooldown > 0) return 0;
        if (availableAp < SHIELDED_STANCE_AP_COST) return 0;
        shieldActive = true;
        return SHIELDED_STANCE_AP_COST;
    }

    /**
     * <b>Важливо:</b> викликається контролером бою <u>на початку ВЛАСНОГО ходу</u> цього Bulwark.
     * <ul>
     *   <li>Якщо щит був активний (з попереднього ходу) — він вимикається і запускається кулдаун.</li>
     *   <li>Якщо щита не було — кулдаун (якщо &gt;0) зменшується.</li>
     * </ul>
     */
    public void onStartOfTurn() {
        if (shieldActive) {
            shieldActive = false;
            shieldCooldown = SHIELDED_COOLDOWN_TURNS;
        } else if (shieldCooldown > 0) {
            shieldCooldown--;
        }
    }

    /**
     * Сумісність зі старою логікою (нічого не робить).
     * <p>Вся актуальна логіка — у {@link #onStartOfTurn()}.</p>
     */
    public void onEndOfTurn() { /* no-op (нова логіка в onStartOfTurn) */ }

    /**
     * Під щитом рух заборонено — метод повертає {@code false}.
     * Інакше виконує стандартний покроковий рух через {@link Droid#step(BattleField, int, int)}.
     *
     * @param bf карта
     * @param dx зсув по X
     * @param dy зсув по Y
     * @return {@code true}, якщо крок виконано (і щит не активний)
     */
    @Override
    public boolean step(BattleField bf, int dx, int dy) {
        if (shieldActive) return false; // root під щитом
        return super.step(bf, dx, dy);
    }

    /**
     * Базова атака з урахуванням штрафу під щитом.
     *
     * <p>Якщо щит активний — вихідна шкода зменшується на
     * {@value #SHIELDED_OUTGOING_PENALTY_PCT}% перед застосуванням.</p>
     *
     * @param target      ціль
     * @param bf          карта (для перевірки LoS)
     * @param availableAp доступні AP
     * @return витрачені AP (або 0, якщо умови не виконані)
     */
    @Override
    public int attack(Droid target, BattleField bf, int availableAp) {
        if (!isAlive() || target == null || !target.isAlive()) return 0;
        if (availableAp < getAttackApCost()) return 0;
        if (!isInRange(target)) return 0;
        if (bf != null && !canSeeTarget(bf, target)) return 0;

        int dealt = getDmg();
        if (shieldActive && SHIELDED_OUTGOING_PENALTY_PCT > 0) {
            dealt = Math.max(0, dealt - dealt * SHIELDED_OUTGOING_PENALTY_PCT / 100);
        }
        target.receiveDamage(dealt);
        onAttackDealt(target, dealt);
        return getAttackApCost();
    }

    /**
     * Отримання шкоди з урахуванням DR під щитом.
     * <ul>
     *   <li>Під щитом зменшує вхідну шкоду на {@value #SHIELDED_DR_PCT}%.</li>
     *   <li>Мінімальний «chip» урон — 1 (якщо початковий урон &gt; 0).</li>
     * </ul>
     *
     * @param amount вхідна шкода (&gt; 0)
     */
    @Override
    public void receiveDamage(int amount) {
        if (!isAlive() || amount <= 0) return;
        int taken = amount;
        if (shieldActive && SHIELDED_DR_PCT > 0) {
            taken = amount - amount * SHIELDED_DR_PCT / 100;
            if (taken <= 0 && amount > 0) taken = 1; // chip damage
        }
        super.receiveDamage(taken);
    }

    /**
     * Розширене текстове представлення з індикаторами щита та кулдауну.
     *
     * @return рядок із основними статами і станом щита
     */
    @Override
    public String toString() {
        return super.toString() + " shield=" + (shieldActive ? "ON" : "OFF") + " cd=" + shieldCooldown;
    }
}