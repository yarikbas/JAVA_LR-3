package com.myGame.app;

import com.myGame.battle.BattleController;
import com.myGame.battle.BattleController.Team;
import com.myGame.droids.map.BattleField;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Точка входу до застосунку <b>Droid Battle Simulator</b> з головним меню.
 *
 * Меню:
 *  1) Задати директорію логів
 *  2) Почати гру (з логуванням у файл)
 *  3) Почати гру (без логування)
 *  4) Показати налаштування
 *  5) Прочитати збережений бій з файлу (перегляд логу)
 *  0) Вихід
 */
public class Main {

    /* ==== Параметри карти ==== */
    private static final int MAP_WIDTH = 10;
    private static final int MAP_HEIGHT = 10;
    private static final int OBSTACLE_COUNT = 8;
    private static final long MAP_SEED = 42L;

    /* ==== Налаштування логів ==== */
    private static String LOG_DIR = "./logs/";  // директорія для логів (можна змінити з меню)
    private static final String LOG_NAME_PATTERN = "battle_%s.log"; // %s -> таймштамп

    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            runMenu(scanner);
        } catch (Exception e) {
            System.err.println("Сталася неочікувана помилка: " + e.getMessage());
            e.printStackTrace();
        }
        System.out.println("\nДякуємо за гру! До зустрічі!");
    }

    /* ===================== МЕНЮ ===================== */

    private static void runMenu(Scanner scanner) {
        while (true) {
            System.out.println("\n=== DROID BATTLE SIMULATOR ===");
            System.out.println("1) Задати директорію логів (поточна: " + LOG_DIR + ")");
            System.out.println("2) Почати гру (з логуванням у файл)");
            System.out.println("3) Почати гру (без логування)");
            System.out.println("4) Показати налаштування");
            System.out.println("5) Прочитати збережений бій з файлу");
            System.out.println("0) Вихід");
            System.out.print("Ваш вибір: ");

            String line = scanner.nextLine().trim();
            switch (line) {
                case "1" -> askAndSetLogDir(scanner);
                case "2" -> startWithLogging(scanner);
                case "3" -> startWithoutLogging(scanner);
                case "4" -> printSettings();
                case "5" -> viewSavedBattle(scanner);
                case "0" -> { return; }
                default -> System.out.println("Нема такого пункту меню.");
            }
        }
    }

    private static void askAndSetLogDir(Scanner scanner) {
        System.out.println("\nВведіть абсолютний або відносний шлях до папки для логів.");
        System.out.println("Приклад:  C:/Games/Logs   або   ./logs/");
        System.out.print("LOG_DIR = ");
        String path = scanner.nextLine().trim();
        if (path.isEmpty()) {
            System.out.println("Шлях порожній — залишаю попередній: " + LOG_DIR);
            return;
        }
        // додамо роздільник в кінці для зручності
        if (!path.endsWith("/") && !path.endsWith("\\")) {
            path += File.separator;
        }
        try {
            Files.createDirectories(Path.of(path));
            LOG_DIR = path;
            System.out.println("✅ Директорію встановлено: " + LOG_DIR);
        } catch (IOException e) {
            System.out.println("❌ Не вдалося створити/перевірити директорію: " + e.getMessage());
        }
    }

    private static void startWithLogging(Scanner scanner) {
        try { Files.createDirectories(Path.of(LOG_DIR)); } catch (IOException ignored) {}

        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String logFilePath = LOG_DIR + String.format(LOG_NAME_PATTERN, stamp);

        PrintStream originalOut = System.out;
        try (FileOutputStream fos = new FileOutputStream(logFilePath)) {
            // дублюємо весь System.out в консоль і файл
            PrintStream tee = new PrintStream(new TeeOutputStream(originalOut, fos), true);
            System.setOut(tee);

            banner();
            runGame(scanner);  // увесь вивід піде і в консоль, і у файл
            System.out.println("Лог бою збережено: " + logFilePath);
        } catch (IOException io) {
            originalOut.println("⚠️ Не вдалося відкрити файл логу: " + io.getMessage());
            originalOut.println("Запускаю без логування...");
            runGame(scanner);
        } finally {
            System.setOut(originalOut); // відновити консоль
        }
    }

    private static void startWithoutLogging(Scanner scanner) {
        banner();
        runGame(scanner);
    }

    private static void printSettings() {
        System.out.println("\n=== Поточні налаштування ===");
        System.out.println("LOG_DIR: " + LOG_DIR);
        System.out.println("Шаблон імені: " + LOG_NAME_PATTERN + " (підставляється таймштамп YYYYMMDD_HHMMSS)");
        System.out.println("Розмір мапи: " + MAP_WIDTH + "x" + MAP_HEIGHT + ", перешкод: " + OBSTACLE_COUNT + ", seed: " + MAP_SEED);
    }

    /**
     * Перегляд збереженого бою (логу). Дає вибрати файл з LOG_DIR і показує його з “пейджером”.
     */
    private static void viewSavedBattle(Scanner scanner) {
        try {
            List<Path> logs = listLogFiles();
            if (logs.isEmpty()) {
                System.out.println("У директорії " + LOG_DIR + " немає лог-файлів.");
                return;
            }
            System.out.println("\nДоступні логи:");
            for (int i = 0; i < logs.size(); i++) {
                System.out.println("  " + (i + 1) + ") " + logs.get(i).getFileName());
            }
            System.out.print("Оберіть файл (0 — скасувати): ");
            String line = scanner.nextLine().trim();
            int choice;
            try { choice = Integer.parseInt(line); } catch (Exception e) { System.out.println("Хибне число."); return; }
            if (choice == 0) return;
            if (choice < 1 || choice > logs.size()) { System.out.println("Нема такого індексу."); return; }

            Path file = logs.get(choice - 1);
            System.out.println("\n=== Перегляд: " + file.getFileName() + " ===");

            // простий пейджер: показуємо chunks по N рядків
            final int PAGE_LINES = 30;
            try (BufferedReader br = Files.newBufferedReader(file)) {
                String l;
                int count = 0;
                while ((l = br.readLine()) != null) {
                    System.out.println(l);
                    count++;
                    if (count % PAGE_LINES == 0) {
                        System.out.print("\n--далі (Enter) / вийти (q)--> ");
                        String cmd = scanner.nextLine().trim();
                        if (cmd.equalsIgnoreCase("q")) break;
                    }
                }
            }
            System.out.println("\n=== Кінець файлу ===");
        } catch (IOException e) {
            System.out.println("Не вдалося прочитати логи: " + e.getMessage());
        }
    }

    private static List<Path> listLogFiles() throws IOException {
        Path dir = Path.of(LOG_DIR);
        if (!Files.exists(dir)) return Collections.emptyList();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.log")) {
            List<Path> out = new ArrayList<>();
            for (Path p : stream) out.add(p);
            // відсортуємо за часом зміни (нові зверху)
            out.sort((a, b) -> {
                try {
                    FileTime ta = Files.getLastModifiedTime(a);
                    FileTime tb = Files.getLastModifiedTime(b);
                    return -ta.compareTo(tb);
                } catch (IOException e) { return 0; }
            });
            return out;
        }
    }

    private static void banner() {
        System.out.println(" === DROID BATTLE SIMULATOR === ");
        System.out.println("        Автор: Басараб Ярослав");
        System.out.println("        Версія: 999 (було багато невдалих спроб)");
        System.out.println("=".repeat(40));
    }

    /* ===================== ГРА ===================== */

    /**
     * Повний сценарій: створення карти, контролера, драфт, авто-розстановка, бій.
     */
    private static void runGame(Scanner scanner) {
        BattleField battleMap = createBattleField();
        BattleController gameController = new BattleController(battleMap);

        conductDraftPhase(scanner, gameController);
        gameController.autoDeploy();
        startBattle(scanner, gameController);
    }

    /** Створює карту та розкидає перешкоди. */
    private static BattleField createBattleField() {
        System.out.println("\n...Створення ігрової карти...");
        BattleField map = new BattleField(MAP_WIDTH, MAP_HEIGHT);
        map.scatterObstacles(OBSTACLE_COUNT, MAP_SEED);
        System.out.printf("Карта створена: %dx%d з %d перешкодами%n",
                MAP_WIDTH, MAP_HEIGHT, OBSTACLE_COUNT);
        return map;
    }

    /** Драфт для обох команд і додавання складів у контролер. */
    private static void conductDraftPhase(Scanner scanner, BattleController controller) {
        System.out.println("\n" + "═".repeat(60));
        System.out.println("              ФАЗА ДРАФТУ");
        System.out.println("═".repeat(60));
        System.out.println("Правила:");
        System.out.println("• Максимум 4 юніти на команду");
        System.out.println("• Максимальна цінність команди: 100");
        System.out.println("• Оберіть юнітів зі списку");
        System.out.println("═".repeat(60));

        System.out.println("\n🔵 КОМАНДА A - починає вибір:");
        var teamASelection = controller.runDraft(scanner, Team.A);

        System.out.println("\n🔴 КОМАНДА B - ваш вибір:");
        var teamBSelection = controller.runDraft(scanner, Team.B);

        controller.addTeam(Team.A, teamASelection.picked);
        controller.addTeam(Team.B, teamBSelection.picked);

        displayDraftSummary(teamASelection, teamBSelection, scanner);
    }

    /** Короткий підсумок драфту. (Сканер передається, щоб не створювати новий) */
    private static void displayDraftSummary(
            BattleController.DraftResult teamA,
            BattleController.DraftResult teamB,
            Scanner scanner
    ) {
        System.out.println("\n" + "+".repeat(60));
        System.out.println("               ПІДСУМКИ ДРАФТУ");
        System.out.println("+".repeat(60));

        System.out.printf("🔵 Команда A: %d юнітів, цінність %d/100%n",
                teamA.picked.size(), teamA.totalCost);
        System.out.printf("🔴 Команда B: %d юнітів, цінність %d/100%n",
                teamB.picked.size(), teamB.totalCost);

        System.out.println("\n Баланс команд:");
        int balanceScore = Math.abs(teamA.totalCost - teamB.totalCost);
        if (balanceScore <= 10) {
            System.out.println("✅ Команди добре збалансовані!");
        } else if (balanceScore <= 25) {
            System.out.println("⚠️  Помірний дисбаланс команд");
        } else {
            System.out.println("❗ Значний дисбаланс команд");
        }

        waitForEnterPress(scanner);
    }

    /** Старт бою: рендер, запуск матчу, фінал. */
    private static void startBattle(Scanner scanner, BattleController controller) {
        System.out.println("\n" + "X".repeat(60));
        System.out.println("               ПОЧИНАЄТЬСЯ БИТВА!");
        System.out.println("X".repeat(60));

        controller.render();

        System.out.println("\n Гра починається! Команда A ходить першою.");
        System.out.println("Натисніть Enter для початку гри...");
        scanner.nextLine();

        Team winner = controller.runMatch(scanner);

        displayFinalResults(winner);
    }

    /** Фінальний результат. */
    private static void displayFinalResults(Team winner) {
        System.out.println("\n" + "*".repeat(60));
        System.out.println("               РЕЗУЛЬТАТИ ГРИ");
        System.out.println("*".repeat(60));

        if (winner == null) {
            System.out.println("🤝 НІЧИЯ! Обидві команди билися однаково добре!");
        } else {
            System.out.printf("🎉 ПЕРЕМОГА КОМАНДИ %s! Вітаємо переможців!%n", winner);
        }

        System.out.println("🏁 Гра завершена!");
    }

    /** Пауза «натисніть Enter». */
    private static void waitForEnterPress(Scanner scanner) {
        System.out.print("\n↵ Натисніть Enter для продовження...");
        scanner.nextLine();
    }

    /* ===================== УТІЛІТИ ===================== */

    /** Потік, який дублює байти у два OutputStream (консоль + файл). */
    private static class TeeOutputStream extends OutputStream {
        private final OutputStream a, b;
        TeeOutputStream(OutputStream a, OutputStream b) { this.a = a; this.b = b; }
        @Override public void write(int i) throws IOException { a.write(i); b.write(i); }
        @Override public void write(byte[] buf, int off, int len) throws IOException { a.write(buf, off, len); b.write(buf, off, len); }
        @Override public void flush() throws IOException { a.flush(); b.flush(); }
        @Override public void close() throws IOException { try { a.flush(); } finally { b.flush(); } }
    }
}
