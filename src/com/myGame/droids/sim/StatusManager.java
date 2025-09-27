package com.myGame.droids.sim;

import java.util.*;

/**
 * Менеджер бойових статусів, який зберігає та оновлює ефекти
 * {@code Stun} і {@code Slow} для кожного дроїда.
 * <p>
 * Клас не залежить від UI та контролера бою. Контролер:
 * <ul>
 *   <li>викликає {@link #applySlow(Droid, int, int)} / {@link #applyStun(Droid, int)}
 *       для накладання ефектів (зазвичай зі здібностей Shocker),</li>
 *   <li>перевіряє стани через {@link #isStunned(Droid)} та
 *       розраховує ефективну швидкість руху через {@link #effectiveMs(Droid)},</li>
 *   <li>зменшує тривалість ефектів наприкінці <b>ходу команди-цілі</b> викликом
 *       {@link #tickEndOfTeamTurn(Collection)}.</li>
 * </ul>
 *
 * <h3>Модель часу</h3>
 * Один «хід» у тривалості статусу означає повний власний хід юніта-цілі:
 * тобто статус «відлічується» викликом {@link #tickEndOfTeamTurn(Collection)} для юнітів
 * тієї команди, чий хід щойно завершився.
 */
public class StatusManager implements ShockerDroid.StatusApplier {

    /**
     * Внутрішній стан ефектів для конкретного дроїда.
     * <ul>
     *   <li>{@code slowPct} — відсоток сповільнення (0..100).</li>
     *   <li>{@code slowTurns} — кількість ходів, які ще діятиме Slow.</li>
     *   <li>{@code stunTurns} — кількість ходів, які ще діятиме Stun.</li>
     * </ul>
     */
    static final class State {
        int slowPct;     // % уповільнення
        int slowTurns;   // ходи цілі
        int stunTurns;   // ходи цілі
    }

    /** Мапа «дроїд → його активні ефекти». */
    private final Map<Droid, State> map = new HashMap<>();

    /**
     * Повертає існуючий стан для дроїда або створює новий, якщо такого ще немає.
     *
     * @param d дроїд
     * @return мутабельний об'єкт стану для цього дроїда
     */
    private State getOrCreate(Droid d) { return map.computeIfAbsent(d, k -> new State()); }

    /**
     * Накладає ефект {@code Slow} на ціль: встановлює відсоток сповільнення та тривалість.
     * <p>
     * Якщо на цілі вже є {@code Slow}, береться максимум із поточних та нових значень
     * (за відсотком та за кількістю ходів).
     *
     * @param target  цільовий дроїд
     * @param percent відсоток сповільнення (0..100); значення ≤ 0 ігноруються
     * @param turns   тривалість у повних ходах цілі; значення ≤ 0 ігноруються
     */
    @Override
    public void applySlow(Droid target, int percent, int turns) {
        if (target == null || percent <= 0 || turns <= 0) return;
        State s = getOrCreate(target);
        s.slowPct   = Math.max(s.slowPct, percent);
        s.slowTurns = Math.max(s.slowTurns, turns);
    }

    /**
     * Накладає ефект {@code Stun} на ціль.
     * <p>
     * Якщо на цілі вже є {@code Stun}, береться максимум із поточних та нових значень тривалості.
     *
     * @param target цільовий дроїд
     * @param turns  тривалість у повних ходах цілі; значення ≤ 0 ігноруються
     */
    @Override
    public void applyStun(Droid target, int turns) {
        if (target == null || turns <= 0) return;
        State s = getOrCreate(target);
        s.stunTurns = Math.max(s.stunTurns, turns);
    }

    /**
     * Перевіряє, чи знаходиться дроїд під ефектом {@code Stun}.
     *
     * @param d дроїд
     * @return {@code true}, якщо на дроїді активний Stun; інакше {@code false}
     */
    public boolean isStunned(Droid d) {
        State s = map.get(d);
        return s != null && s.stunTurns > 0;
    }

    /**
     * Розраховує ефективну швидкість переміщення дроїда з урахуванням статусів.
     * <ul>
     *   <li>Якщо активний {@code Stun} — повертає 0.</li>
     *   <li>Якщо активний {@code Slow} — множить базову швидкість на (100 - slowPct)% та обрізає донизу.</li>
     *   <li>Гарантує не від'ємний результат.</li>
     * </ul>
     *
     * @param d дроїд
     * @return ефективне значення {@code ms} (к-сть кроків за 1 AP у вашій моделі)
     */
    public int effectiveMs(Droid d) {
        if (isStunned(d)) return 0;
        int ms = d.getMs();
        State s = map.get(d);
        if (s != null && s.slowTurns > 0 && s.slowPct > 0) {
            ms = (int)Math.floor(ms * (100 - s.slowPct) / 100.0);
        }
        return Math.max(0, ms);
    }

    /**
     * Зменшує тривалість активних статусів наприкінці <b>ходу команди-цілі</b>.
     * <p>
     * Викликайте цей метод після завершення ходу тієї команди, на чиїх юнітах
     * мають «відрахуватися» ходи ефектів. Коли обидві тривалості (stun/slow) падають до нуля,
     * стан дроїда видаляється з мапи.
     *
     * @param teamUnits колекція юнітів команди, чий хід щойно завершився
     */
    public void tickEndOfTeamTurn(Collection<Droid> teamUnits) {
        for (Droid d : teamUnits) {
            State s = map.get(d);
            if (s == null) continue;
            if (s.stunTurns > 0) s.stunTurns--;
            if (s.slowTurns > 0) s.slowTurns--;
            if (s.stunTurns <= 0 && s.slowTurns <= 0) map.remove(d);
        }
    }

    /**
     * Повертає короткий текстовий «бейдж» активних статусів для відображення в UI.
     * <ul>
     *   <li>{@code STN×N} — оглушення на N ходів,</li>
     *   <li>{@code SLW{pct}%×N} — сповільнення на N ходів із зазначеним відсотком.</li>
     * </ul>
     * Якщо статусів немає — повертає порожній рядок.
     *
     * @param d дроїд
     * @return рядок із коротким описом активних ефектів або порожній рядок
     */
    public String badges(Droid d) {
        State s = map.get(d);
        if (s == null) return "";
        List<String> parts = new ArrayList<>();
        if (s.stunTurns > 0) parts.add("STN×" + s.stunTurns);
        if (s.slowTurns > 0 && s.slowPct > 0) parts.add("SLW" + s.slowPct + "%×" + s.slowTurns);
        return parts.isEmpty() ? "" : " {" + String.join(", ", parts) + "}";
    }
}