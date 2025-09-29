package com.myGame.battle;

import com.myGame.droids.map.BattleField;
import com.myGame.droids.sim.*;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Контролер бою для консольної тактичної гри.
 *
 * <p><b>Ключові особливості:</b>
 * <ul>
 *   <li>1 AP → до {@code ms} кроків (враховано сповільнення; під щитом Bulwark рух заборонений)</li>
 *   <li>{@code Stun} блокує дії юніта у його власний хід</li>
 *   <li>Щит Bulwark діє увесь ворожий хід і скидається на початку свого ходу</li>
 *   <li>Динамічне меню дій з підказками радіусу/лінії огляду</li>
 *   <li>Пересування: BFS-доступність з відображенням оверлею та без «corner cutting»</li>
 *   <li>Worker: зручний вибір суміжної клітинки для Build/Demolish з оверлеєм кандидатів</li>
 * </ul>
 *
 * <p>Клас відповідає за:
 *   <em>драфт юнітів</em>, <em>розстановку</em>, <em>хід команд</em>, <em>облік AP</em>,
 *   <em>виклики здібностей</em>, <em>рух</em>, <em>рендер карти</em> та <em>керування ефектами статусів</em>
 *   через {@link StatusManager}.</p>
 */
public class BattleController {

    /** Спеціальний виняток для глобального виходу з гри по вводу "-1". */
    public static class GameExit extends RuntimeException {
        public GameExit() { super("Exit by user (-1)"); }
    }

    /** Команда гравців/ботів. */
    public enum Team { A, B }

    private final BattleField map;
    private final List<Droid> units = new ArrayList<>();
    private final Map<Droid, Team> teamOf = new HashMap<>();

    private int roundNumber = 1;
    private Team activeTeam = Team.A;

    /** Менеджер статусів (stun/slow тощо) для взаємодії зі здібностями Shocker тощо. */
    private final StatusManager status = new StatusManager();

    /**
     * Створює контролер бою для конкретної карти.
     *
     * @param map екземпляр поля бою, на якому відбуватиметься матч
     */
    public BattleController(BattleField map) { this.map = map; }

    /* ===================== ДРАФТ ===================== */

    /**
     * Каталог доступних юнітів (ключ — назва з ціною у меню, значення — фабрика створення).
     * <p>Використовується у {@link #runDraft(Scanner, Team)} для зручного вибору.</p>
     */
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

    /** Максимальна кількість юнітів на команду у драфті. */
    public static final int MAX_UNITS_PER_TEAM = 4;
    /** Максимальна сумарна «цінність» (вартість) юнітів на команду у драфті. */
    public static final int MAX_VALUE_PER_TEAM = 100;

    /**
     * Результат фази драфту для однієї команди.
     */
    public static class DraftResult {
        /** Обрані юніти у порядку вибору. */
        public final List<Droid> picked = new ArrayList<>();
        /** Сумарна вартість піків. */
        public int totalCost = 0;
    }

    /**
     * Запускає драфт для однієї команди у консольному режимі.
     *
     * @param in   сканер введення користувача
     * @param team команда, для якої виконується драфт
     * @return зібраний склад і сумарна вартість
     */
    public DraftResult runDraft(Scanner in, Team team) {
        DraftResult res = new DraftResult();
        while (res.picked.size() < MAX_UNITS_PER_TEAM) {
            System.out.println("\nКоманда " + team + ": обери юніта (" +
                    res.picked.size() + "/" + MAX_UNITS_PER_TEAM + ", поточна цінність " + res.totalCost + "/" + MAX_VALUE_PER_TEAM + ")");
            int idx = 1;
            for (String key : CATALOG.keySet()) System.out.println("  " + idx++ + ") " + key);
            System.out.println("  0) Завершити вибір");
            System.out.print("Твій вибір: ");
            int choice = parseIntSafe(readLineOrExit(in), -1);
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

    /**
     * Додає команді список юнітів (після драфту), але не розставляє їх на мапі.
     *
     * @param team   команда (A або B)
     * @param roster список юнітів, які слід додати у матч
     */
    public void addTeam(Team team, List<Droid> roster) {
        for (Droid d : roster) {
            units.add(d);
            teamOf.put(d, team);
        }
    }

    /**
     * Автоматична розстановка юнітів: команда A притиснута зліва, команда B — справа.
     * <p>Алгоритм заповнює крайні колонки і за потреби зміщується вглиб половини карти команди.</p>
     */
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

    /**
     * Перевіряє, чи закінчився бій (одна з команд повністю знищена).
     *
     * @return {@code true}, якщо залишилася лише одна активна команда або жодної
     */
    public boolean isBattleOver() {
        boolean anyA = units.stream().anyMatch(d -> d.isAlive() && teamOf.get(d)==Team.A);
        boolean anyB = units.stream().anyMatch(d -> d.isAlive() && teamOf.get(d)==Team.B);
        return !(anyA && anyB);
    }

    /**
     * Визначає переможця після завершення матчу.
     *
     * @return {@link Team#A}, {@link Team#B} або {@code null} у разі нічиєї/обох порожніх
     */
    public Team winner() {
        boolean anyA = units.stream().anyMatch(d -> d.isAlive() && teamOf.get(d)==Team.A);
        boolean anyB = units.stream().anyMatch(d -> d.isAlive() && teamOf.get(d)==Team.B);
        if (anyA && !anyB) return Team.A;
        if (!anyA && anyB) return Team.B;
        return null;
    }

    /**
     * Розрахунок командних AP на поточний раунд (із верхнім обмеженням).
     *
     * @return кількість AP на хід команди
     */
    private int apForThisTurn() {
        int ap = 2 + (roundNumber - 1);
        return Math.min(ap, 6); // запобіжний CAP
    }

    /**
     * Запускає повний матч: чергує ходи команд A/B до перемоги/нічиєї.
     *
     * @param in сканер користувацького введення
     * @return команда-переможець або {@code null} у випадку нічиєї
     */
    public Team runMatch(Scanner in) {
        try {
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
        } catch (GameExit ex) {
            refresh();
            System.out.println("\n===== Гру завершено користувачем (-1) =====");
            return winner(); // може бути null
        }
    }

    /**
     * Відпрацьовує один повний хід конкретної команди:
     * <ol>
     *   <li>оновлює статуси, які мають спрацювати на початку ходу,</li>
     *   <li>надає команді {@code AP} і дозволяє витрачати їх на дії юнітів,</li>
     *   <li>тикає таймери статусів в кінці ходу,</li>
     *   <li>прибирає мертвих юнітів з мапи.</li>
     * </ol>
     *
     * @param in    сканер користувацького введення
     * @param team  активна команда
     * @return {@code true}, якщо після ходу матч завершено
     */
    public boolean playTurn(Scanner in, Team team) {
        List<Droid> roster = livingOf(team);
        if (roster.isEmpty()) return true;

        // початок власного ходу — обробка ефектів, що повинні закінчитись ПЕРЕД діями юніта
        for (Droid d : roster) {
            if (d instanceof BulwarkDroid b) b.onStartOfTurn(); // щит вимикається тут (тривав під час ворожого ходу)
            if (d instanceof RunnerDroid r)  r.onEndOfTurn();
            if (d instanceof ShockerDroid s) s.onEndOfTurn();   // зменшуємо CD здібностей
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
            if (spent < 0) continue;

            teamAp -= spent;
            System.out.println("Витрачено AP: " + spent + ". Залишилось: " + teamAp);
            if (isBattleOver()) break;
        }

        // кінець ходу команди — тикаємо статуси ЖЕРТВ (щоб "1 хід" = власний повний хід)
        status.tickEndOfTeamTurn(roster);

        cleanupDead();
        refresh();
        return isBattleOver();
    }

    /**
     * Повертає список живих юнітів обраної команди.
     *
     * @param team команда для фільтрації
     * @return список живих юнітів цієї команди
     */
    private List<Droid> livingOf(Team team) {
        List<Droid> out = new ArrayList<>();
        for (Droid d : units) if (d.isAlive() && teamOf.get(d)==team) out.add(d);
        return out;
    }

    /* ===================== ДІЇ ЮНІТА ===================== */

    /** Внутрішня структура для опису пунктів меню дій. */
    private static class ActionOption {
        final String label; final boolean enabled; final Supplier<Integer> handler;
        ActionOption(String label, boolean enabled, Supplier<Integer> handler) { this.label = label; this.enabled = enabled; this.handler = handler; }
    }

    /**
     * Меню дій для конкретного юніта (рух, атака, здібності), включно з валідацією доступності.
     *
     * @param in           сканер введення
     * @param d            активний юніт
     * @param team         команда юніта
     * @param availableAp  залишок AP команди
     * @return витрачені AP ({@code -1} — «Назад», {@code 0} — дія не відбулася)
     */
    private int actionMenu(Scanner in, Droid d, Team team, int availableAp) {
        // Stun: блокуємо дії цього юніта у його хід
        if (status.isStunned(d)) {
            refresh();
            System.out.println("Юніт оглушений (Stun) і пропускає свої дії у цей хід.");
            System.out.print("(Enter)..."); in.nextLine();
            return 0;
        }

        while (true) {
            refresh();
            System.out.println("\nЮніт: " + shortUnit(d) + status.badges(d) + " | Доступно AP: " + availableAp);
            System.out.println("Дії:");

            List<ActionOption> options = new ArrayList<>();

            // Рух: 1 AP -> до effMs кроків (slow враховано; під щитом Bulwark не можна)
            int effMs = (d instanceof BulwarkDroid b && b.isShieldActive()) ? 0 : status.effectiveMs(d);
            options.add(new ActionOption("РУХ (1 AP → до " + effMs + " кроків)",
                    availableAp >= 1 && effMs > 0,
                    () -> {
                        if (d instanceof BulwarkDroid b && b.isShieldActive()) {
                            System.out.println("Під щитом рух заборонено."); pause(in); return 0;
                        }
                        int moved = moveMenu(in, d, effMs);
                        return moved > 0 ? 1 : 0;
                    }));

            // Базова атака
            options.add(new ActionOption("БАЗОВА АТАКА (AP: " + d.getAttackApCost() + ")",
                    d.getAttackApCost() <= availableAp,
                    () -> {
                        Droid target = pickTarget(in, opposite(team), d);
                        if (target == null) return 0;
                        if (!d.isInRange(target)) { System.out.println("Ціль поза радіусом."); pause(in); return 0; }
                        if (!d.canSeeTarget(map, target)) { System.out.println("Немає лінії огляду."); pause(in); return 0; }
                        int spent = d.attack(target, map, availableAp);
                        applyAfterDamageHooks(d, target);
                        refresh();
                        return spent;
                    }));

            // Спеціальні здібності
            if (d instanceof BulwarkDroid b) {
                boolean canShield = availableAp >= 1 && !b.isShieldActive() && b.getShieldCooldown() == 0;
                options.add(new ActionOption("Shielded Stance (AP: 1" + (b.getShieldCooldown()>0 ? "; CD="+b.getShieldCooldown() : "") + ")",
                        canShield,
                        () -> { int s = b.startShieldedStance(1); refresh(); return s; }));
            }
            if (d instanceof MarksmanDroid m) {
                options.add(new ActionOption(
                        "Aim (+50% до наступного пострілу) (AP: 1)",
                        availableAp >= 1,
                        () -> {
                            int s = m.startAim(1);
                            refresh();
                            return s;
                        }
                ));
            }
            if (d instanceof ShockerDroid sdr) {
                options.add(new ActionOption("Shock (15 dmg + Slow) (AP: 1)",
                        availableAp >= 1,
                        () -> { Droid t = pickTarget(in, opposite(team), d); int s = (t==null)?0:sdr.shock(t, map, 1, status, true); applyAfterDamageHooks(d, t); refresh(); return s; }));
                options.add(new ActionOption("StunBlast (30 dmg + Stun) (AP: 2; CD=" + sdr.getStunCooldown() + ")",
                        availableAp >= 2,
                        () -> { Droid t = pickTarget(in, opposite(team), d); int s = (t==null)?0:sdr.stunBlast(t, map, 2, status, true); applyAfterDamageHooks(d, t); refresh(); return s; }));
            }
            if (d instanceof StabberDroid st) {
                options.add(new ActionOption("Execute (<50% HP → kill, інакше 100 dmg) (AP: 2)",
                        availableAp >= 2,
                        () -> { Droid t = pickTarget(in, opposite(team), d); int s = (t==null)?0:st.execute(t, map, 2, true); applyAfterDamageHooks(d, t); refresh(); return s; }));
            }
            if (d instanceof KamikazeDroid k) {
                options.add(new ActionOption("Self-Destruct (80 у радіусі 1) (AP: 2)",
                        availableAp >= 2,
                        () -> { Predicate<Droid> enemyOnly = x -> teamOf.get(x) != team; int s = k.selfDestruct(units, map, true, enemyOnly, 2); cleanupDead(); refresh(); return s; }));
            }
            if (d instanceof WorkerDroid w) {
                options.add(new ActionOption("Repair союзника (+20 HP, радіус 2) (AP: 1)",
                        availableAp >= 1,
                        () -> { Droid ally = pickTarget(in, team, d); int s = (ally == null)?0:w.repair(ally, map, 1, false); refresh(); return s; }));

                // **НОВЕ**: зручний вибір суміжної клітинки для будівництва
                options.add(new ActionOption("Build Barricade (суміжна клітинка) (AP: 1; CD="+ w.getBuildCooldown() +")",
                        availableAp >= 1 && w.getBuildCooldown() == 0,
                        () -> {
                            Pos pos = pickAdjacentCell(in, d, p ->
                                    map.inBounds(p.x, p.y) && !map.isObstacle(p.x, p.y) && !map.isOccupied(p.x, p.y));
                            int s = (pos == null)?0:w.buildBarricade(map, pos.x, pos.y, 1);
                            refresh();
                            return s;
                        }));

                // **НОВЕ**: зручний вибір суміжної перешкоди для демонтажу
                options.add(new ActionOption("Demolish перешкоду (суміжна клітинка) (AP: 1)",
                        availableAp >= 1,
                        () -> {
                            Pos pos = pickAdjacentCell(in, d, p ->
                                    map.inBounds(p.x, p.y) && map.isObstacle(p.x, p.y));
                            int s = (pos == null)?0:w.demolish(map, pos.x, pos.y, 1);
                            refresh();
                            return s;
                        }));
            }

            options.add(new ActionOption("Назад", true, () -> -1));

            for (int i = 0; i < options.size(); i++) {
                ActionOption ao = options.get(i);
                System.out.println("  " + (i+1) + ") " + (ao.enabled? ao.label : ao.label + " (❌)"));
            }
            System.out.print("Вибір дії: ");
            int choice = parseIntSafe(readLineOrExit(in), -1);
            if (choice < 1 || choice > options.size()) { System.out.println("Нема такої дії."); continue; }
            ActionOption chosen = options.get(choice-1);
            if (!chosen.enabled) { System.out.println("Недоступно зараз."); continue; }
            int spent = chosen.handler.get();
            if (spent == -1) return -1;
            return Math.max(0, spent);
        }
    }

    /* ===================== РУХ (BFS з оверлеєм) ===================== */

    private static final int[][] DIR8 = {
            {-1,-1},{0,-1},{1,-1},
            {-1, 0}       ,{1, 0},
            {-1, 1},{0, 1},{1, 1}
    };

    /** Проста структура координат. */
    private static final class Pos {
        final int x, y;
        Pos(int x, int y){ this.x=x; this.y=y; }
        @Override public boolean equals(Object o){ if (this==o) return true; if(!(o instanceof Pos p)) return false; return x==p.x && y==p.y; }
        @Override public int hashCode(){ return Objects.hash(x,y); }
    }

    /**
     * Діалог руху: показує BFS-доступні клітинки (оверлей), дозволяє вибрати ціль, виконує кроки.
     *
     * @param in       сканер введення
     * @param d        юніт, що рухається
     * @param maxSteps максимум кроків у межах 1 AP (вже враховано slow тощо)
     * @return кількість фактично виконаних кроків (0 — якщо не рухався)
     */
    private int moveMenu(Scanner in, Droid d, int maxSteps) {
        if (d instanceof BulwarkDroid b && b.isShieldActive()) {
            System.out.println("Під щитом рух заборонено."); pause(in); return 0;
        }
        BFSResult bfs = bfsReachable(d, maxSteps);
        if (bfs.dist.isEmpty()) { System.out.println("Немає досяжних клітинок."); pause(in); return 0; }

        renderWithOverlay(bfs.dist.keySet());
        System.out.println("\nОберіть цільову клітинку для руху (індекс або 'x y'; 0 — скасувати):");

        List<Pos> list = new ArrayList<>(bfs.dist.keySet());
        list.sort(Comparator.<Pos>comparingInt(p -> bfs.dist.get(p)).thenComparingInt(p -> p.y).thenComparingInt(p -> p.x));
        for (int i = 0; i < list.size(); i++) {
            Pos p = list.get(i); int dsteps = bfs.dist.get(p);
            System.out.printf("  %d) (%d,%d) — %d крок(и)\n", i+1, p.x, p.y, dsteps);
            if (i >= 60) { System.out.println("  ... (усього " + list.size() + ")"); break; }
        }
        System.out.print("> ");
        String line = readLineOrExit(in);
        if (line.equals("0")) return 0;

        Pos target = null;
        if (line.matches("\\d+")) {
            int idx = Integer.parseInt(line);
            if (idx >= 1 && idx <= list.size()) target = list.get(idx-1);
        } else {
            String[] p = line.split("\\s+");
            if (p.length == 2) {
                try { int tx = Integer.parseInt(p[0]); int ty = Integer.parseInt(p[1]); Pos maybe = new Pos(tx,ty); if (bfs.dist.containsKey(maybe)) target = maybe; } catch (Exception ignored) {}
            }
        }
        if (target == null) { System.out.println("Недосяжно/помилка вводу."); pause(in); return 0; }

        List<Pos> path = reconstructPath(bfs.parents, new Pos(d.getX(), d.getY()), target);
        if (path.isEmpty()) return 0;

        int spentSteps = 0;
        for (int i = 1; i < path.size(); i++) {
            Pos prev = path.get(i-1), next = path.get(i);
            int dx = Integer.compare(next.x, prev.x);
            int dy = Integer.compare(next.y, prev.y);

            // Додаткова перевірка від "corner cutting": якщо діагональ — одна з ортогоналей має бути вільна
            if (dx != 0 && dy != 0) {
                int ortho1x = prev.x + dx, ortho1y = prev.y;
                int ortho2x = prev.x;
                int ortho2y = prev.y + dy;
                boolean pass = (!map.isObstacle(ortho1x, ortho1y) && map.inBounds(ortho1x, ortho1y))
                        || (!map.isObstacle(ortho2x, ortho2y) && map.inBounds(ortho2x, ortho2y));
                if (!pass) break;
            }

            if (!map.moveOccupant(prev.x, prev.y, next.x, next.y)) { System.out.println("Крок заблоковано."); pause(in); break; }
            if (!d.step(map, dx, dy)) { map.moveOccupant(next.x, next.y, prev.x, prev.y); System.out.println("Крок не вдався."); pause(in); break; }
            spentSteps++; refresh();
        }
        return spentSteps;
    }

    /** Результат BFS: дистанції та батьки вузлів для відновлення шляху. */
    private static final class BFSResult {
        final Map<Pos,Integer> dist = new HashMap<>();
        final Map<Pos,Pos> parents = new HashMap<>();
    }

    /**
     * Обчислює множину досяжних клітинок для юніта в межах {@code maxSteps}, враховуючи перешкоди/юнітів.
     *
     * @param mover     юніт, що рухається
     * @param maxSteps  ліміт кроків
     * @return структура з відстанями та батьками для кожної досяжної клітинки
     */
    private BFSResult bfsReachable(Droid mover, int maxSteps) {
        BFSResult res = new BFSResult();
        Pos start = new Pos(mover.getX(), mover.getY());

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

                // no corner cutting
                if (dir[0] != 0 && dir[1] != 0) {
                    int ortho1x = cur.x + dir[0], ortho1y = cur.y;
                    int ortho2x = cur.x,          ortho2y = cur.y + dir[1];
                    boolean pass = (!map.isObstacle(ortho1x, ortho1y) && map.inBounds(ortho1x, ortho1y))
                            || (!map.isObstacle(ortho2x, ortho2y) && map.inBounds(ortho2x, ortho2y));
                    if (!pass) continue;
                }

                if (res.dist.containsKey(np)) continue;
                res.dist.put(np, cd+1);
                res.parents.put(np, cur);
                q.add(np);
            }
        }
        res.dist.remove(start);
        return res;
    }

    /**
     * Відновлює шлях від {@code start} до {@code goal} за таблицею батьків.
     */
    private List<Pos> reconstructPath(Map<Pos,Pos> parents, Pos start, Pos goal) {
        ArrayList<Pos> path = new ArrayList<>();
        if (!parents.containsKey(goal)) return path;
        Pos cur = goal;
        while (cur != null) { path.add(cur); cur = parents.get(cur); }
        Collections.reverse(path);
        if (!path.isEmpty() && !path.get(0).equals(start)) path.add(0, start);
        return path;
    }

    /* ===================== Worker: вибір суміжної клітинки ===================== */

    /**
     * Дає гравцю вибрати суміжну клітинку навколо юніта (з фільтром предиката),
     * показуючи лише валідних кандидатів як оверлей.
     *
     * @param in         сканер введення
     * @param d          юніт (центр)
     * @param predicate  фільтр дозволених клітинок
     * @return обрана позиція або {@code null}, якщо скасовано/нема варіантів
     */
    private Pos pickAdjacentCell(Scanner in, Droid d, java.util.function.Predicate<Pos> predicate) {
        List<Pos> candidates = neighborsOf(d.getX(), d.getY());
        candidates.removeIf(p -> !predicate.test(p));
        if (candidates.isEmpty()) {
            System.out.println("Немає валідних суміжних клітинок для цієї дії.");
            pause(in);
            return null;
        }

        // показуємо лише кандидати
        renderWithOverlay(candidates);
        System.out.println("\nОберіть суміжну клітинку (індекс; 0 — скасувати):");
        for (int i = 0; i < candidates.size(); i++) {
            Pos p = candidates.get(i);
            System.out.printf("  %d) (%d,%d)\n", i+1, p.x, p.y);
        }
        System.out.print("> ");
        int ch = parseIntSafe(readLineOrExit(in), -1);
        if (ch == 0) return null;
        if (ch < 1 || ch > candidates.size()) {
            System.out.println("Хибний вибір.");
            pause(in);
            return null;
        }
        return candidates.get(ch-1);
    }

    /** Повертає список 8-сусідів (у межах карти). */
    private List<Pos> neighborsOf(int x, int y) {
        ArrayList<Pos> out = new ArrayList<>(8);
        for (int[] d : DIR8) {
            int nx = x + d[0], ny = y + d[1];
            if (map.inBounds(nx, ny)) out.add(new Pos(nx, ny));
        }
        return out;
    }

    /* ===================== УТІЛІТИ / РЕНДЕР ===================== */

    /** Після завдання шкоди: обробляє вибух Kamikaze (якщо вбили і ще не вибухав). */
    private void applyAfterDamageHooks(Droid attacker, Droid target) {
        if (target == null) return;
        if (!target.isAlive() && target instanceof KamikazeDroid k && !k.hasExploded()) {
            k.explode(units, map, true, d -> teamOf.get(d) != teamOf.get(k));
            cleanupDead();
        }
    }

    /** Звільняє клітинки на мапі, де юніти померли. */
    private void cleanupDead() { for (Droid d : units) if (!d.isAlive()) map.release(d.getX(), d.getY()); }

    /** Повертає протилежну команду. */
    private Team opposite(Team t) { return t==Team.A?Team.B:Team.A; }

    /**
     * Меню вибору живого юніта з команди (0 — завершити хід).
     *
     * @param in      сканер
     * @param roster  список доступних юнітів команди
     * @return обраний юніт або {@code null}, якщо скасовано
     */
    private Droid pickUnit(Scanner in, List<Droid> roster) {
        if (roster.isEmpty()) { System.out.println("У команди немає живих юнітів."); return null; }
        System.out.println("\nОберіть юніта (0 — завершити хід):");
        for (int i = 0; i < roster.size(); i++) System.out.println("  " + (i+1) + ") " + shortUnit(roster.get(i)) + status.badges(roster.get(i)));
        System.out.print("Ваш вибір: ");
        int ch = parseIntSafe(readLineOrExit(in), -1);
        if (ch == 0) return null;
        if (ch < 1 || ch > roster.size()) return null;
        return roster.get(ch - 1);
    }

    /**
     * Меню вибору цілі з протилежної (або своєї — для heal) команди.
     *
     * @param in        сканер
     * @param targetTeam команда, серед якої обираємо ціль
     * @param attacker  атакувальний юніт (для підказок R/LoS), може бути {@code null}
     * @return обрана ціль або {@code null}, якщо скасовано
     */
    private Droid pickTarget(Scanner in, Team targetTeam, Droid attacker) {
        List<Droid> targets = new ArrayList<>();
        for (Droid d : units) if (d.isAlive() && teamOf.get(d)==targetTeam) targets.add(d);
        if (targets.isEmpty()) return null;
        System.out.println("Обери ціль (" + targetTeam + "):");
        for (int i = 0; i < targets.size(); i++) {
            Droid t = targets.get(i);
            String inRange = (attacker!=null && attacker.isInRange(t)) ? "R✔" : "R✖";
            String los = (attacker!=null && attacker.canSeeTarget(map, t)) ? "LoS✔" : "LoS✖";
            System.out.println("  " + (i+1) + ") " + shortUnit(t) + status.badges(t) + "  ["+inRange+", "+los+"]");
        }
        System.out.print("Вибір: ");
        int ch = parseIntSafe(readLineOrExit(in), -1);
        if (ch < 1 || ch > targets.size()) return null;
        return targets.get(ch - 1);
    }

    /** Безпечний парсер координат "x y" (або null у разі помилки). */
    private int[] askCoord(Scanner in, String prompt) {
        System.out.print(prompt);
        String[] p = readLineOrExit(in).split("\\s+");
        if (p.length != 2) return null;
        try { return new int[]{ Integer.parseInt(p[0]), Integer.parseInt(p[1]) }; }
        catch (Exception e) { return null; }
    }

    /** Безпечний парсер цілих із дефолтом. */
    private int parseIntSafe(String s, int def) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; } }

    /** Читання введення. Якщо користувач ввів -1 — завершуємо гру. */
    private String readLineOrExit(Scanner in) {
        String s = in.nextLine().trim();
        if (s.equals("-1")) throw new GameExit();
        return s;
    }

    /** Пауза «натисніть Enter…». */
    private void pause(Scanner in){ System.out.print("(Enter)..."); in.nextLine(); }

    /** Буквений символ класу юніта (для рендера). */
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

    /** Токен юніта з індексом команди (¹/²). */
    private String tokenFor(Droid d) { int num = (teamOf.get(d) == Team.A) ? 1 : 2; return "" + classLetter(d) + num; }

    /**
     * Короткий опис юніта: HP, позиція, радіус (з метрикою), MS (базовий → ефективний).
     */
    private String shortUnit(Droid d) {
        if (d == null) return "(null)";

        char metric =
                (d.getDistanceMetric() == Droid.DistanceMetric.CHEBYSHEV) ? 'C' :
                        (d.getDistanceMetric() == Droid.DistanceMetric.MANHATTAN) ? 'M' : 'E';

        int baseMs = d.getMs();
        int effMs = (d instanceof BulwarkDroid b && b.isShieldActive())
                ? 0
                : status.effectiveMs(d);

        return String.format(
                "%s[%s] HP=%d/%d pos=(%d,%d) rng=%d%s ms=%d(→%d)",
                tokenFor(d), d.getId(),
                d.getHp(), d.getMaxHp(),
                d.getX(), d.getY(),
                d.getRange(), String.valueOf(metric),
                baseMs, effMs
        );
    }

    /** Публічний рендер без оверлею. */
    public void render() { renderInternal(null); }

    /** Рендер із виділенням (напр., досяжних клітинок) символом "○". */
    private void renderWithOverlay(Collection<Pos> overlay) { renderInternal(overlay); }

    /**
     * Основний рендер карти, юнітів, легенди та заголовків.
     *
     * @param overlay набір клітинок, які слід підсвітити (може бути {@code null})
     */
    private void renderInternal(Collection<Pos> overlay) {
        int width = map.getWidth(); int height = map.getHeight();
        String[][] grid = new String[height][width];
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) grid[y][x] = "·";
        for (int y = 0; y < map.getHeight(); y++) for (int x = 0; x < map.getWidth(); x++) if (map.isObstacle(x, y)) grid[y][x] = "█";
        for (Droid droid : units) { if (!droid.isAlive()) continue; int x = droid.getX(), y = droid.getY(); if (x>=0 && x<map.getWidth() && y>=0 && y<map.getHeight()) grid[y][x] = getUnitSymbol(droid); }
        if (overlay != null) for (Pos p : overlay) if (p.x>=0 && p.x<map.getWidth() && p.y>=0 && p.y<map.getHeight()) if (grid[p.y][p.x].equals("·")) grid[p.y][x(p)] = "○"; // safe overlay only on empty

        clearConsole();
        System.out.println("\n" + "═".repeat(width * 3 + 10));
        System.out.println("         КАРТА БИТВИ");
        System.out.println("═".repeat(width * 3 + 10));

        System.out.print("    "); for (int x = 0; x < width; x++) System.out.printf("%2d ", x); System.out.println();
        System.out.print("   ┌"); for (int x = 0; x < width; x++) System.out.print("───"); System.out.println("┐");
        for (int y = 0; y < height; y++) { System.out.printf("%2d │", y); for (int x = 0; x < width; x++) System.out.printf(" %s ", grid[y][x]); System.out.println("│"); }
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
        System.out.println("   ○ - Досяжна клітинка  █ - Перешкода  · - Вільно");
        System.out.println("─".repeat(50));
    }

    // helper to avoid shadowing in overlay print
    private int x(Pos p){ return p.x; }

    /** Символ юніта з маркером команди. */
    private String getUnitSymbol(Droid droid) {
        Team team = teamOf.get(droid);
        char symbol = classLetter(droid);
        String teamIndicator = (team == Team.A) ? "¹" : "²";
        return symbol + teamIndicator;
    }

    /** Очищає консоль у різних ОС. */
    private void clearConsole() {
        try {
            if (System.getProperty("os.name").contains("Windows")) {
                new ProcessBuilder("cmd", "/c", "cls").inheritIO().start().waitFor();
            } else { System.out.print("\033[H\033[2J"); System.out.flush(); }
        } catch (final Exception e) { for (int i = 0; i < 50; i++) System.out.println(); }
    }

    /** Повторний рендер із службовою шапкою. */
    private void refresh() {
        clearConsole(); render();
        System.out.println("Ходить команда: " + activeTeam + "   |   Раунд: " + roundNumber);
    }

    /* ===================== ГЕТЕРИ ===================== */

    /**
     * @return активна карта бою
     */
    public BattleField getMap() { return map; }
}
