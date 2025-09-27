package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Клас {@code RunnerDroid} — мобільний скаут/розвідник із коротким захисним бафом.
 *
 * <h2>Механіка Evade</h2>
 * <ul>
 *   <li><b>Активна дія:</b> {@link #startEvade(int)} — коштує {@value #EVADE_AP_COST} AP
 *       і вмикає «Evade», що зменшує вхідну шкоду на
 *       {@value #EVADE_DR_PCT}% до <b>початку НАСТУПНОГО власного ходу</b>
 *       (тобто ефект переживає повний ворожий хід).</li>
 *   <li>На початку власного ходу контролер викликає {@link #onEndOfTurn()},
 *       щоб скинути баф (запобігає перенесенню через ходи).</li>
 *   <li>Баф не стакається; повторна активація під час дії неможлива.</li>
 * </ul>
 *
 * <p><b>Інтеграція з контролером:</b>
 * Викликайте {@link #onEndOfTurn()} на ПОЧАТКУ ходу Runner, аналогічно до інших ефектів, які
 * мають діяти протягом ворожого ходу і згасати перед власними діями.</p>
 */
public class RunnerDroid extends Droid {

    /** Вартість активації «Evade» у AP. */
    public static final int EVADE_AP_COST = 1;
    /** Зменшення вхідної шкоди під «Evade», у відсотках. */
    public static final int EVADE_DR_PCT = 30;

    /** Прапорець активного «Evade». */
    private boolean evadeActive = false;

    /**
     * Створює Runner з фіксованими статами.
     * <ul>
     *   <li>name: {@code "Runner"}</li>
     *   <li>cost: {@code 30}</li>
     *   <li>maxHp: {@code 70}</li>
     *   <li>dmg: {@code 15}</li>
     *   <li>ms: {@code 3}</li>
     *   <li>range: {@code 1}</li>
     *   <li>attackApCost: {@code 1}</li>
     * </ul>
     */
    public RunnerDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Runner", 30, 70, 15, 3, 1, 1);
    }

    /**
     * @return {@code true}, якщо «Evade» активний просто зараз
     */
    public boolean isEvadeActive() { return evadeActive; }

    /**
     * Активувати «Evade» до початку наступного власного ходу.
     *
     * <p>Повертає {@value #EVADE_AP_COST} при успішній активації, або 0 якщо:
     * юніт мертвий, AP недостатньо, або «Evade» уже активний.</p>
     *
     * @param availableAp доступні AP
     * @return витрачені AP або 0, якщо активація не відбулася
     */
    public int startEvade(int availableAp) {
        if (!isAlive()) return 0;
        if (availableAp < EVADE_AP_COST) return 0;
        if (evadeActive) return 0;
        evadeActive = true;
        return EVADE_AP_COST;
    }

    /**
     * Скидання «Evade» на початку власного ходу.
     *
     * <p><b>Примітка:</b> метод називається {@code onEndOfTurn} для сумісності з іншими класами,
     * але за домовленістю викликається контролером <b>на початку</b> ходу цього Runner,
     * щоб ефект тривав увесь ворожий хід і згасав перед власними діями.</p>
     */
    public void onEndOfTurn() {
        // Викликається BattleController на початку нашого ходу
        if (evadeActive) evadeActive = false;
    }

    /**
     * Отримання шкоди з урахуванням «Evade».
     * <ul>
     *   <li>Під «Evade» шкода зменшується на {@value #EVADE_DR_PCT}%.</li>
     *   <li>Мінімальний «chip» урон — 1, якщо вхідне значення > 0.</li>
     * </ul>
     *
     * @param amount вхідна шкода (&gt; 0)
     */
    @Override
    public void receiveDamage(int amount) {
        if (!isAlive() || amount <= 0) return;
        int taken = amount;
        if (evadeActive && EVADE_DR_PCT > 0) {
            taken = amount - amount * EVADE_DR_PCT / 100;
            if (taken <= 0 && amount > 0) taken = 1;
        }
        super.receiveDamage(taken);
    }

    /**
     * Рядкове представлення з індикатором «Evade».
     *
     * @return стан дроїда у вигляді тексту
     */
    @Override
    public String toString() {
        return super.toString() + " evade=" + (evadeActive ? "ON" : "OFF");
    }
}
