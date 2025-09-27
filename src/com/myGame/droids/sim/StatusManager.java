package com.myGame.droids.sim;

import java.util.*;

public class StatusManager implements ShockerDroid.StatusApplier {

    static final class State {
        int slowPct;     // % уповільнення
        int slowTurns;   // ходи цілі
        int stunTurns;   // ходи цілі
    }

    private final Map<Droid, State> map = new HashMap<>();

    private State getOrCreate(Droid d) {
        return map.computeIfAbsent(d, k -> new State());
    }

    @Override
    public void applySlow(Droid target, int percent, int turns) {
        if (target == null || percent <= 0 || turns <= 0) return;
        State s = getOrCreate(target);
        // стекінг: беремо максимальний % і оновлюємо тривалість, якщо більша
        s.slowPct   = Math.max(s.slowPct, percent);
        s.slowTurns = Math.max(s.slowTurns, turns);
    }

    @Override
    public void applyStun(Droid target, int turns) {
        if (target == null || turns <= 0) return;
        State s = getOrCreate(target);
        s.stunTurns = Math.max(s.stunTurns, turns);
    }

    public boolean isStunned(Droid d) {
        State s = map.get(d);
        return s != null && s.stunTurns > 0;
    }

    public int effectiveMs(Droid d) {
        if (isStunned(d)) return 0; // стан оглушення повністю блокує дії
        int ms = d.getMs();
        State s = map.get(d);
        if (s != null && s.slowTurns > 0 && s.slowPct > 0) {
            ms = (int)Math.floor(ms * (100 - s.slowPct) / 100.0);
        }
        return Math.max(0, ms);
    }

    /** Тікати наприкінці ХОДУ тієї команди, чий це був хід. */
    public void tickEndOfTeamTurn(Collection<Droid> teamUnits) {
        for (Droid d : teamUnits) {
            State s = map.get(d);
            if (s == null) continue;
            if (s.stunTurns > 0) s.stunTurns--;
            if (s.slowTurns > 0) s.slowTurns--;
            if (s.stunTurns <= 0 && s.slowTurns <= 0) map.remove(d);
        }
    }

    /** Короткі бейджі станів для UI. */
    public String badges(Droid d) {
        State s = map.get(d);
        if (s == null) return "";
        List<String> parts = new ArrayList<>();
        if (s.stunTurns > 0) parts.add("STN×" + s.stunTurns);
        if (s.slowTurns > 0 && s.slowPct > 0) parts.add("SLW" + s.slowPct + "%×" + s.slowTurns);
        return parts.isEmpty() ? "" : " {" + String.join(", ", parts) + "}";
    }
}
