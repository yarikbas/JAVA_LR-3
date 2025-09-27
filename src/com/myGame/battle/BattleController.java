package com.myGame.battle;

import com.myGame.droids.map.BattleField;
import com.myGame.droids.sim.*;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * BattleController — перероблена версія з:
 * 1) ДИНАМІЧНИМ МЕНЮ ДІЙ (без зламаної нумерації). Кожна опція знає свій обробник і вартість AP.
 * 2) КОНСОЛЬНИМ PATHFINDING (BFS, 8 напрямів): вибір цільової клітинки з підсвіткою досяжних клітинок
 *    і побудовою маршруту за k кроків (1 AP → до ms кроків).
 * 3) КРАЩИМ ВИВОДОМ: більш чіткі панелі статусу, позначки LoS/Range у виборі цілей.
 * 4) АКУРАТНИМИ ХУКАМИ після шкоди/смерті та очищенням окупації.
 *
 * Вставляється як drop-in заміна попереднього контролера.
 */
public class BattleController {

    /* ===================== БАЗА ===================== */
    private final StatusManager status = new StatusManager();
    public enum Team { A, B }

    private final BattleField map;
    private final List<Droid> units = new ArrayList<>();
    private final Map<Droid, Team> teamOf = new HashMap<>();

    private int roundNumber = 1;
    private Team activeTeam = Team.A;


    public BattleController(BattleField map) { this.map = map; }

    /* ===================== ДРАФТ ===================== */

    public static final LinkedHashMap<String, Supplier<Droid>> CATALOG = new LinkedHashMap<>();
    static {
        CATALOG.put("Marksman (35)", MarksmanDroid::new);
        CATALOG.put("Bulwark (30)",  BulwarkDroid::new);
        CATALOG.put("Runner (30)",   RunnerDroid::new);
        CATALOG.put("Kamikaze (20)", KamikazeDroid::new);
        CATALOG.put("Shocker (30)",  ShockerDroid::new);
        CATALOG.put("Stabber (15)",  StabberDroid::new);
        CATALOG.put("Worker (25)",   WorkerDroid::new);
    }
    public static final int MAX_UNITS_PER_TEAM = 4;
    public static final int MAX_VALUE_PER_TEAM = 100;

    public static class DraftResult {
        public final List<Droid> picked = new ArrayList<>();
        public int totalCost = 0;
    }

    public DraftResult runDraft(Scanner in, Team team) {
        DraftResult res = new DraftResult();
        while (res.picked.size() < MAX_UNITS_PER_TEAM) {
            System.out.println("\nКоманда " + team + ": обери юніта (" +
                    res.picked.size() + "/" + MAX_UNITS_PER_TEAM + ", поточна цінність " + res.totalCost + "/" + MAX_VALUE_PER_TEAM + ")");
            int idx = 1;
            for (String key : CATALOG.keySet()) System.out.println("  " + idx++ + ") " + key);
            System.out.println("  0) Завершити вибір");
            System.out.print("Твій вибір: ");
            int choice = parseIntSafe(in.nextLine(), -1);
            if (choice == 0) break;
            if (choice < 1 || choice > CATALOG.size()) continue;
            var keys = new ArrayList<>(CATALOG.keySet());
            var vals = new ArrayList<>(CATALOG.values());
            Droid d = vals.get(choice - 1).get();
            int cost = d.getCost();
            if (res.totalCost + cost > MAX_VALUE_PER_TEAM) {
                System.out.println("Перевищення ліміту цінності! (" + (res.totalCost + cost) + " > " + MAX_VALUE_PER_TEAM + ")");
                continue;
            }
            res.picked.add(d); res.totalCost += cost;
            System.out.println("Додано: " + keys.get(choice - 1));
        }
        System.out.println("Команда " + team + " зібрана: " + res.picked.size() + " юнітів, цінність " + res.totalCost + "/" + MAX_VALUE_PER_TEAM);
        return res;
    }

    /* ===================== РОЗСТАНОВКА ===================== */

    public void addTeam(Team team, List<Droid> roster) {
        for (Droid d : roster) {
            units.add(d);
            teamOf.put(d, team);
        }
    }

    public void autoDeploy() {
        int leftX = 0, rightX = map.getWidth() - 1;
        int aRow = 0, bRow = 0;
        for (Droid d : units) {
            Team t = teamOf.get(d);
            if (t == Team.A) {
                boolean placed = false;
                for (int iy = 0; iy < map.getHeight() && !placed; iy++) {
                    int y = (aRow + iy) % map.getHeight();
                    if (map.canPlaceUnit(leftX,y) && d.placeOn(map,leftX,y)) { map.occupy(leftX,y); aRow=(y+1)%map.getHeight(); placed=true; }
                }
                if (!placed) {
                    for (int x2 = 1; x2 < map.getWidth()/2 && !placed; x2++)
                        for (int y = 0; y < map.getHeight() && !placed; y++)
                            if (map.canPlaceUnit(x2,y) && d.placeOn(map,x2,y)) { map.occupy(x2,y); placed=true; }
                }
            } else {
                boolean placed = false;
                for (int iy = 0; iy < map.getHeight() && !placed; iy++) {
                    int y = (bRow + iy) % map.getHeight();
                    if (map.canPlaceUnit(rightX,y) && d.placeOn(map,rightX,y)) { map.occupy(rightX,y); bRow=(y+1)%map.getHeight(); placed=true; }
                }
                if (!placed) {
                    for (int x2 = map.getWidth()-2; x2 >= map.getWidth()/2 && !placed; x2--)
                        for (int y = 0; y < map.getHeight() && !placed; y++)
                            if (map.canPlaceUnit(x2,y) && d.placeOn(map,x2,y)) { map.occupy(x2,y); placed=true; }
                }
            }
        }
    }

    /* ===================== ІГРОВИЙ ЦИКЛ ===================== */

    public boolean isBattleOver() {
        boolean anyA = units.stream().anyMatch(d -> d.isAlive() && teamOf.get(d)==Team.A);
        boolean anyB = units.stream().anyMatch(d -> d.isAlive() && teamOf.get(d)==Team.B);
        return !(anyA && anyB);
    }
    public Team winner() {
        boolean anyA = units.stream().anyMatch(d -> d.isAlive() && teamOf.get(d)==Team.A);
        boolean anyB = units.stream().anyMatch(d -> d.isAlive() && teamOf.get(d)==Team.B);
        if (anyA && !anyB) return Team.A;
        if (!anyA && anyB) return Team.B;
        return null;
    }
    private int apForThisTurn() { return 2 + (roundNumber - 1); }

    public Team runMatch(Scanner in) {
        while (!isBattleOver()) {
            activeTeam = Team.A;
            if (playTurn(in, Team.A)) break;
            if (isBattleOver()) break;
            activeTeam = Team.B;
            if (playTurn(in, Team.B)) break;
            roundNumber++;
        }
        refresh();
        System.out.println("\n===== Гру завершено! Переможець: " + (winner()==null?"НІЧИЯ":winner()) + " =====");
        return winner();
    }

    public boolean playTurn(Scanner in, Team team) {
        List<Droid> roster = livingOf(team);
        if (roster.isEmpty()) return true;

        // старт ходу — тики станів, що мають тривати через ворожий хід
        for (Droid d : roster) {
            if (d instanceof BulwarkDroid b) b.onEndOfTurn();
            if (d instanceof RunnerDroid r)  r.onEndOfTurn();
            if (d instanceof ShockerDroid s) s.onEndOfTurn();
            if (d instanceof WorkerDroid  w) w.onEndOfTurn();
            if (d instanceof MarksmanDroid m) m.onEndOfTurn();
        }

        int teamAp = apForThisTurn();
        refresh();
        System.out.println("Раунд " + roundNumber + " | Команда " + team + " має AP: " + teamAp);

        while (teamAp > 0 && !isBattleOver()) {
            Droid actor = pickUnit(in, roster);
            if (actor == null) break;

            int spent = actionMenu(in, actor, team, teamAp);
            if (spent < 0) continue; // повернення до вибору юніта

            teamAp -= spent;
            System.out.println("Витрачено AP: " + spent + ". Залишилось: " + teamAp);

            if (isBattleOver()) break;
        }

        cleanupDead();
        refresh();
        return isBattleOver();
    }

    private List<Droid> livingOf(Team team) {
        List<Droid> out = new ArrayList<>();
        for (Droid d : units) if (d.isAlive() && teamOf.get(d)==team) out.add(d);
        return out;
    }

    /* ===================== ДІЇ ЮНІТА ===================== */

    private static class ActionOption {
        final String label;
        final boolean enabled;
        final Supplier<Integer> handler; // повертає витрачені AP
        ActionOption(String label, boolean enabled, Supplier<Integer> handler) {
            this.label = label; this.enabled = enabled; this.handler = handler;
        }
    }

    private int actionMenu(Scanner in, Droid d, Team team, int availableAp) {
        while (true) {
            refresh();
            System.out.println("\nЮніт: " + shortUnit(d) + " | Доступно AP: " + availableAp);
            System.out.println("Дії:");

            List<ActionOption> options = new ArrayList<>();

            // 1) Рух
            options.add(new ActionOption("РУХ (1 AP → до " + d.getMs() + " кроків)", availableAp >= 1 && d.getMs() > 0,
                    () -> { int moved = moveMenu(in, d, d.getMs()); return moved > 0 ? 1 : 0; }));

            // 2) Базова атака
            options.add(new ActionOption("БАЗОВА АТАКА (AP: " + d.getAttackApCost() + ")",
                    d.getAttackApCost() <= availableAp,
                    () -> {
                        Droid target = pickTarget(in, opposite(team), d);
                        if (target == null) return 0;
                        if (!d.isInRange(target)) {
                            System.out.println("Ціль поза радіусом атаки. Натисніть Enter..."); in.nextLine(); return 0;
                        }
                        if (!d.canSeeTarget(map, target)) {
                            System.out.println("Немає лінії огляду (LoS). Натисніть Enter..."); in.nextLine(); return 0;
                        }
                        int spent = d.attack(target, map, availableAp);
                        applyAfterDamageHooks(d, target);
                        refresh();
                        return spent;
                    }));

            // Унікальні здібності (порядок і нумерація тепер автоматичні)
            if (d instanceof MarksmanDroid m) {
                options.add(new ActionOption("Aim (+50% до пострілу) (AP: 1)", availableAp >= 1,
                        () -> { int s = m.startAim(1); refresh(); return s; }));
            }
            if (d instanceof BulwarkDroid b) {
                options.add(new ActionOption("Shielded Stance (AP: 1)", availableAp >= 1,
                        () -> { int s = b.startShieldedStance(1); refresh(); return s; }));
            }
            if (d instanceof RunnerDroid r) {
                options.add(new ActionOption("Evade (30% ухил) (AP: 1)", availableAp >= 1,
                        () -> { int s = r.startEvade(1); refresh(); return s; }));
            }
            if (d instanceof ShockerDroid sdr) {
                options.add(new ActionOption("Shock (15 dmg + Slow) (AP: 1)", availableAp >= 1,
                        () -> { Droid t = pickTarget(in, opposite(team), d); int s = (t==null)?0:sdr.shock(t, map, 1, null, true); applyAfterDamageHooks(d, t); refresh(); return s; }));
                options.add(new ActionOption("StunBlast (30 dmg + Stun) (AP: 2; CD="+ sdr.getStunCooldown() + ")", availableAp >= 2,
                        () -> { Droid t = pickTarget(in, opposite(team), d); int s = (t==null)?0:sdr.stunBlast(t, map, 2, null, true); applyAfterDamageHooks(d, t); refresh(); return s; }));
            }
            if (d instanceof StabberDroid st) {
                options.add(new ActionOption("Execute (<20% HP → kill, інакше 100 dmg) (AP: 2)", availableAp >= 2,
                        () -> { Droid t = pickTarget(in, opposite(team), d); int s = (t==null)?0:st.execute(t, map, 2, true); applyAfterDamageHooks(d, t); refresh(); return s; }));
            }
            if (d instanceof KamikazeDroid k) {
                options.add(new ActionOption("Self-Destruct (80 у радіусі 1) (AP: 2)", availableAp >= 2,
                        () -> { Predicate<Droid> enemyOnly = x -> teamOf.get(x) != team; int s = k.selfDestruct(units, map, true, enemyOnly, 2); cleanupDead(); refresh(); return s; }));
            }
            if (d instanceof WorkerDroid w) {
                options.add(new ActionOption("Repair союзника (+20 HP, радіус 2) (AP: 1)", availableAp >= 1,
                        () -> { Droid ally = pickTarget(in, team, d); int s = (ally==null)?0:w.repair(ally, map, 1, false); refresh(); return s; }));
                options.add(new ActionOption("Build Barricade (сусідня клітинка) (AP: 1; CD="+ w.getBuildCooldown() + ")", availableAp >= 1,
                        () -> { int[] xy = askCoord(in, "Куди поставити барикаду (x y): "); int s = (xy==null)?0:w.buildBarricade(map, xy[0], xy[1], 1); refresh(); return s; }));
                options.add(new ActionOption("Demolish перешкоду (сусідня клітинка) (AP: 1)", availableAp >= 1,
                        () -> { int[] xy = askCoord(in, "Яку перешкоду знести (x y): "); int s = (xy==null)?0:w.demolish(map, xy[0], xy[1], 1); refresh(); return s; }));
            }

            options.add(new ActionOption("Назад", true, () -> -1));

            // друк меню з реальними індексами
            for (int i = 0; i < options.size(); i++) {
                ActionOption ao = options.get(i);
                System.out.println("  " + (i+1) + ") " + (ao.enabled? ao.label : ao.label + " (❌)") );
            }
            System.out.print("Вибір дії: ");
            int choice = parseIntSafe(in.nextLine(), -1);
            if (choice < 1 || choice > options.size()) { System.out.println("Нема такої дії."); continue; }
            ActionOption chosen = options.get(choice-1);
            if (!chosen.enabled) { System.out.println("Недостатньо AP / неможливо зараз."); continue; }
            int spent = chosen.handler.get();
            if (spent == -1) return -1; // назад до вибору юніта
            return Math.max(0, spent);
        }
    }

    /* ===================== РУХ З ВИБОРОМ КЛІТИНКИ (BFS) ===================== */

    private static final int[][] DIR8 = {
            {-1,-1},{0,-1},{1,-1},
            {-1, 0}        ,{1, 0},
            {-1, 1},{0, 1},{1, 1}
    };

    private static final class Pos {
        final int x, y;
        Pos(int x, int y){ this.x=x; this.y=y; }
        @Override public boolean equals(Object o){ if (this==o) return true; if(!(o instanceof Pos p)) return false; return x==p.x && y==p.y; }
        @Override public int hashCode(){ return Objects.hash(x,y); }
    }

    private int moveMenu(Scanner in, Droid d, int maxSteps) {
        // Заборона руху під щитом для Bulwark
        if (d instanceof BulwarkDroid b && b.isShieldActive()) {
            System.out.println("Під щитом рух заборонено.");
            pause(in);
            return 0;
        }
        // обчислити досяжні клітинки за ≤ maxSteps з урахуванням перешкод і юнітів
        BFSResult bfs = bfsReachable(d, maxSteps);
        if (bfs.dist.isEmpty()) {
            System.out.println("Нема жодної досяжної клітинки.");
            pause(in);
            return 0;
        }

        // показати карту з оверлеєм досяжних клітинок
        renderWithOverlay(bfs.dist.keySet());
        System.out.println("\nОберіть цільову клітинку для руху (введіть індекс або 'x y'; 0 — скасувати):");

        // згенерувати список для нумерації (стабільне сортування за відстанню, потім координатами)
        List<Pos> list = new ArrayList<>(bfs.dist.keySet());
        list.sort(Comparator.<Pos>comparingInt(p -> bfs.dist.get(p)).thenComparingInt(p -> p.y).thenComparingInt(p -> p.x));

        for (int i = 0; i < list.size(); i++) {
            Pos p = list.get(i);
            int dsteps = bfs.dist.get(p);
            System.out.printf("  %d) (%d,%d) — %d крок(и)\n", i+1, p.x, p.y, dsteps);
            if (i >= 60) { System.out.println("  ... скорочено вивід (усього " + list.size() + ")"); break; }
        }
        System.out.print("> ");
        String line = in.nextLine().trim();
        if (line.equals("0")) return 0;

        Pos target = null;
        if (line.matches("\\d+")) {
            int idx = Integer.parseInt(line);
            if (idx >= 1 && idx <= list.size()) target = list.get(idx-1);
        } else {
            String[] p = line.split("\\s+");
            if (p.length == 2) {
                try {
                    int tx = Integer.parseInt(p[0]);
                    int ty = Integer.parseInt(p[1]);
                    Pos maybe = new Pos(tx,ty);
                    if (bfs.dist.containsKey(maybe)) target = maybe;
                } catch (Exception ignored) {}
            }
        }

        if (target == null) {
            System.out.println("Некоректний вибір точки або вона недосяжна.");
            pause(in);
            return 0;
        }

        List<Pos> path = reconstructPath(bfs.parents, new Pos(d.getX(), d.getY()), target);
        if (path.isEmpty()) return 0;

        int spent = 0;
        for (int i = 1; i < path.size(); i++) { // з 1, бо 0 — поточна позиція
            Pos prev = path.get(i-1), next = path.get(i);
            int dx = next.x - prev.x, dy = next.y - prev.y;
            if (!map.moveOccupant(prev.x, prev.y, next.x, next.y)) {
                System.out.println("Крок заблоковано (динамічна перешкода). Рух припинено.");
                pause(in);
                break;
            }
            boolean ok = d.step(map, dx, dy);
            if (!ok) {
                map.moveOccupant(next.x, next.y, prev.x, prev.y); // відкотити
                System.out.println("Крок не вдався. Рух припинено.");
                pause(in);
                break;
            }
            spent++;
            refresh();
        }
        return spent;
    }

    private static final class BFSResult {
        final Map<Pos,Integer> dist = new HashMap<>();
        final Map<Pos,Pos> parents = new HashMap<>();
    }

    private BFSResult bfsReachable(Droid mover, int maxSteps) {
        BFSResult res = new BFSResult();
        Pos start = new Pos(mover.getX(), mover.getY());

        // зайняті клітинки юнітами (крім самого mover)
        Set<Pos> occupied = new HashSet<>();
        for (Droid u : units) if (u.isAlive() && u != mover) occupied.add(new Pos(u.getX(), u.getY()));

        ArrayDeque<Pos> q = new ArrayDeque<>();
        res.dist.put(start, 0); res.parents.put(start, null); q.add(start);
        while (!q.isEmpty()) {
            Pos cur = q.poll();
            int cd = res.dist.get(cur);
            if (cd == maxSteps) continue;
            for (int[] dir : DIR8) {
                int nx = cur.x + dir[0], ny = cur.y + dir[1];
                Pos np = new Pos(nx, ny);
                if (!map.inBounds(nx, ny)) continue;
                if (map.isObstacle(nx, ny)) continue;
                if (occupied.contains(np)) continue;
                if (res.dist.containsKey(np)) continue;
                res.dist.put(np, cd+1);
                res.parents.put(np, cur);
                q.add(np);
            }
        }
        // стартову позицію видалимо з доступних (бо стоїмо там же)
        res.dist.remove(start);
        return res;
    }

    private List<Pos> reconstructPath(Map<Pos,Pos> parents, Pos start, Pos goal) {
        ArrayList<Pos> path = new ArrayList<>();
        if (!parents.containsKey(goal)) return path;
        Pos cur = goal;
        while (cur != null) { path.add(cur); cur = parents.get(cur); }
        Collections.reverse(path);
        if (!path.isEmpty() && !path.get(0).equals(start)) path.add(0, start);
        return path;
    }

    /* ===================== УТІЛІТИ ===================== */

    private void applyAfterDamageHooks(Droid attacker, Droid target) {
        if (target == null) return;
        if (!target.isAlive() && target instanceof KamikazeDroid k && !k.hasExploded()) {
            k.explode(units, map, true, d -> teamOf.get(d) != teamOf.get(k));
            cleanupDead();
        }
    }

    private void cleanupDead() {
        for (Droid d : units) if (!d.isAlive()) map.release(d.getX(), d.getY());
    }

    private Team opposite(Team t) { return t==Team.A?Team.B:Team.A; }

    private Droid pickUnit(Scanner in, List<Droid> roster) {
        if (roster.isEmpty()) { System.out.println("У команди немає живих юнітів."); return null; }
        System.out.println("\nОберіть юніта (0 — завершити хід):");
        for (int i = 0; i < roster.size(); i++) System.out.println("  " + (i+1) + ") " + shortUnit(roster.get(i)));
        System.out.print("Ваш вибір: ");
        int ch = parseIntSafe(in.nextLine(), -1);
        if (ch == 0) return null;
        if (ch < 1 || ch > roster.size()) return null;
        return roster.get(ch - 1);
    }

    private Droid pickTarget(Scanner in, Team targetTeam, Droid attacker) {
        List<Droid> targets = new ArrayList<>();
        for (Droid d : units) if (d.isAlive() && teamOf.get(d)==targetTeam) targets.add(d);
        if (targets.isEmpty()) return null;
        System.out.println("Обери ціль (" + targetTeam + "):");
        for (int i = 0; i < targets.size(); i++) {
            Droid t = targets.get(i);
            String inRange = (attacker!=null && attacker.isInRange(t)) ? "R✔" : "R✖";
            String los = (attacker!=null && attacker.canSeeTarget(map, t)) ? "LoS✔" : "LoS✖";
            System.out.println("  " + (i+1) + ") " + shortUnit(t) + "  ["+inRange+", "+los+"]");
        }
        System.out.print("Вибір: ");
        int ch = parseIntSafe(in.nextLine(), -1);
        if (ch < 1 || ch > targets.size()) return null;
        return targets.get(ch - 1);
    }

    private int[] askCoord(Scanner in, String prompt) {
        System.out.print(prompt);
        String[] p = in.nextLine().trim().split("\\s+");
        if (p.length != 2) return null;
        try { return new int[]{ Integer.parseInt(p[0]), Integer.parseInt(p[1]) }; }
        catch (Exception e) { return null; }
    }

    private int parseIntSafe(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private void pause(Scanner in){
        System.out.print("(Enter)...");
        in.nextLine();
    }

    /* ===================== РЕНДЕР ===================== */

    private char classLetter(Droid d) {
        char c = '?';
        if (d instanceof MarksmanDroid) c = 'M';
        else if (d instanceof BulwarkDroid) c = 'B';
        else if (d instanceof RunnerDroid) c = 'R';
        else if (d instanceof KamikazeDroid) c = 'K';
        else if (d instanceof ShockerDroid) c = 'S';
        else if (d instanceof StabberDroid) c = 'T';
        else if (d instanceof WorkerDroid) c = 'W';
        if (teamOf.get(d) == Team.B) c = Character.toLowerCase(c);
        return c;
    }

    private String tokenFor(Droid d) {
        int num = (teamOf.get(d) == Team.A) ? 1 : 2;
        return "" + classLetter(d) + num;
    }

    private String shortUnit(Droid d) {
        if (d == null) return "(null)";
        return String.format("%s[%s] HP=%d/%d pos=(%d,%d)",
                tokenFor(d), d.getId(), d.getHp(), d.getMaxHp(), d.getX(), d.getY());
    }

    public void render() { renderInternal(null); }
    private void renderWithOverlay(Collection<Pos> overlay) { renderInternal(overlay); }

    private void renderInternal(Collection<Pos> overlay) {
        int width = map.getWidth();
        int height = map.getHeight();

        String[][] grid = new String[height][width];
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++) grid[y][x] = "·";

        for (int y = 0; y < map.getHeight(); y++)
            for (int x = 0; x < map.getWidth(); x++)
                if (map.isObstacle(x, y)) grid[y][x] = "█";

        for (Droid droid : units) {
            if (!droid.isAlive()) continue;
            int x = droid.getX(), y = droid.getY();
            if (x>=0 && x<map.getWidth() && y>=0 && y<map.getHeight()) grid[y][x] = getUnitSymbol(droid);
        }

        if (overlay != null) {
            for (Pos p : overlay) {
                if (p.x>=0 && p.x<map.getWidth() && p.y>=0 && p.y<map.getHeight()) {
                    if (grid[p.y][p.x].equals("·")) grid[p.y][p.x] = "○"; // доступна клітинка
                }
            }
        }

        clearConsole();
        System.out.println("\n" + "═".repeat(width * 3 + 10));
        System.out.println("         КАРТА БИТВИ");
        System.out.println("═".repeat(width * 3 + 10));

        System.out.print("    ");
        for (int x = 0; x < width; x++) System.out.printf("%2d ", x);
        System.out.println();

        System.out.print("   ┌"); for (int x = 0; x < width; x++) System.out.print("───"); System.out.println("┐");
        for (int y = 0; y < height; y++) {
            System.out.printf("%2d │", y);
            for (int x = 0; x < width; x++) System.out.printf(" %s ", grid[y][x]);
            System.out.println("│");
        }
        System.out.print("   └"); for (int x = 0; x < width; x++) System.out.print("───"); System.out.println("┘");

        System.out.println("\n" + "─".repeat(50));
        System.out.printf("Раунд: %d | Активна команда: %s | AP доступно: %d%n", roundNumber, activeTeam, apForThisTurn());

        long teamAAlive = units.stream().filter(d -> d.isAlive() && teamOf.get(d) == Team.A).count();
        long teamBAlive = units.stream().filter(d -> d.isAlive() && teamOf.get(d) == Team.B).count();
        System.out.printf("Статистика: Команда A: %d юнітів | Команда B: %d юнітів%n", teamAAlive, teamBAlive);

        System.out.println("\nЛегенда:");
        System.out.println("   M¹ - Марксман (A)  m² - Марксман (B)");
        System.out.println("   B¹ - Булварк (A)   b² - Булварк (B)");
        System.out.println("   R¹ - Раннер (A)    r² - Раннер (B)");
        System.out.println("   K¹ - Камікадзе (A) k² - Камікадзе (B)");
        System.out.println("   S¹ - Шокер (A)     s² - Шокер (B)");
        System.out.println("   T¹ - Стаббер (A)   t² - Стаббер (B)");
        System.out.println("   W¹ - Воркер (A)    w² - Воркер (B)");
        System.out.println("   ○ - Досяжна клітинка (рух)  █ - Перешкода  · - Вільно");
        System.out.println("─".repeat(50));
    }

    private String getUnitSymbol(Droid droid) {
        Team team = teamOf.get(droid);
        char symbol = classLetter(droid);
        String teamIndicator = (team == Team.A) ? "¹" : "²";
        return symbol + teamIndicator;
    }

    private void clearConsole() {
        try {
            if (System.getProperty("os.name").contains("Windows")) {
                new ProcessBuilder("cmd", "/c", "cls").inheritIO().start().waitFor();
            } else {
                System.out.print("\033[H\033[2J");
                System.out.flush();
            }
        } catch (final Exception e) {
            for (int i = 0; i < 50; i++) System.out.println();
        }
    }

    private void refresh() {
        clearConsole();
        render();
        System.out.println("Ходить команда: " + activeTeam + "   |   Раунд: " + roundNumber);
    }

    /* ===================== ГЕТЕРИ ===================== */

    public BattleField getMap() { return map; }
    public int getRoundNumber() { return roundNumber; }
}