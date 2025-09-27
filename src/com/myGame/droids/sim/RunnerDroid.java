package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Runner — мобільний дроїд із активом Evade:
 * - Evade (1 AP): до кінця ходу має шанс ухилитися від кожної вхідної атаки.
 * - КД на повторне вмикання, щоб не тримати постійний аптайм.
 * - Рух НЕ скидає Evade (це мобільний клас).
 */
public class RunnerDroid extends Droid {

    // Балансні константи
    public static final int EVADE_AP_COST = 1;
    public static final int EVADE_CHANCE_PCT = 30;        // шанс уникнути шкоди
    public static final int EVADE_COOLDOWN_TURNS = 1;     // КД після завершення бафа

    // Стан
    private boolean evadeActive = false;
    private int evadeCooldown = 0;

    public RunnerDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Runner", 30, 60, 40, 4, 1, 1);
        // логічно лишити Chebyshev для руху у 8 напрямах
    }

    // ---------- Публічний інтерфейс для контролера бою ----------
    /** Спроба ввімкнути Evade; повертає витрачені AP (0 якщо не вдалось). */
    public int startEvade(int availableAp) {
        if (!isAlive()) return 0;
        if (evadeActive) return 0;
        if (evadeCooldown > 0) return 0;
        if (availableAp < EVADE_AP_COST) return 0;
        evadeActive = true;
        return EVADE_AP_COST;
    }

    /** Викликати в кінці ХОДУ цього юніта. */
    public void onEndOfTurn() {
        if (evadeActive) {
            evadeActive = false;
            evadeCooldown = EVADE_COOLDOWN_TURNS;
        } else if (evadeCooldown > 0) {
            evadeCooldown--;
        }
    }

    public boolean isEvadeActive() { return evadeActive; }
    public int getEvadeCost() { return EVADE_AP_COST; }
    public int getEvadeCooldown() { return evadeCooldown; }

    // ---------- Поведінка під Evade ----------
    /**
     * Отримання шкоди: під Evade є шанс уникнути удару повністю.
     * Зверни увагу: це працює на КОЖЕН окремий удар (кожен кидок — незалежний).
     */
    @Override
    public void receiveDamage(int amount) {
        if (!isAlive() || amount <= 0) return;
        if (evadeActive) {
            int roll = ThreadLocalRandom.current().nextInt(100); // 0..99
            if (roll < EVADE_CHANCE_PCT) {
                // ухилились — шкода не проходить
                return;
            }
        }
        super.receiveDamage(amount);
    }

    // Рух НЕ скидає Evade (фішка класу — мобільність + ухил)
    @Override
    public boolean step(BattleField bf, int dx, int dy) {
        return super.step(bf, dx, dy);
    }

    @Override
    public String toString() {
        return super.toString()
                + " evade=" + (evadeActive ? "ON" : "OFF")
                + " cd=" + evadeCooldown
                + " chance=" + EVADE_CHANCE_PCT + "%";
    }
}
