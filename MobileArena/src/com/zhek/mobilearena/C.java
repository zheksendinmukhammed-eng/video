package com.zhek.mobilearena;

public class C {
    public static final int WORLD = 4000;
    public static final int TEAM_BLUE = 0, TEAM_RED = 1, TEAM_NEUTRAL = -1;

    public static final int HERO_WARRIOR = 0, HERO_MAGE = 1, HERO_MARKSMAN = 2, HERO_ASSASSIN = 3,
            HERO_EXECUTIONER = 4, HERO_STORMPRIEST = 5, HERO_HUNTRESS = 6, HERO_CHAOSBLADE = 7,
            HERO_FROST = 8, HERO_PALADIN = 9, HERO_NECRO = 10, HERO_MONK = 11;
    public static final int HERO_COUNT = 12;
    public static final String[] HERO_NAMES = {
            "Лунный Клинок", "Звёздная Ведьма", "Огненный Сокол", "Теневой Танец",
            "Палач", "Громовой Жрец", "Охотница", "Клинок Хаоса",
            "Морозная Королева", "Солнечный Паладин", "Некромант", "Монах Бури"
    };
    public static final int[] HERO_COLORS = {
            0xFF6FA8FF, 0xFFB26FFF, 0xFFFF8A3D, 0xFF4DE1C1,
            0xFFE05555, 0xFFFFD75E, 0xFF7FE07F, 0xFFC46BFF,
            0xFF7FD4FF, 0xFFFFC94D, 0xFF9FE05A, 0xFFFF9F6B
    };
    public static final String[][] SKILL_NAMES = {
            {"Прорыв", "Вихрь клинков", "Клич войны"},
            {"Звёздная стрела", "Метеор", "Прыжок сквозь пространство"},
            {"Ярость сокола", "Веер огня", "Кувырок"},
            {"Шаг в тень", "Ядовитая волна", "Невидимость"},
            {"Взмах топора", "Казнь", "Кровавый щит"},
            {"Разряд грома", "Столб бури", "Телепорт жреца"},
            {"Залп охотницы", "Ливень стрел", "Отскок"},
            {"Разлом хаоса", "Взрыв порчи", "Пелена тьмы"},
            {"Ледяная стрела", "Ледяной взрыв", "Вьюга"},
            {"Святой свет", "Удар света", "Знамя солнца"},
            {"Похищение жизни", "Проклятие", "Танец смерти"},
            {"Рывок монаха", "Стойка бури", "Ударная волна"}
    };

    public static final int SHOP_COUNT = 18;
    public static final String[] SHOP_NAMES = {
            "Клинок", "Доспех", "Сапоги", "Лук ярости", "Корона", "Клинок бури",
            "Кинжал яда", "Амулет жизни", "Талисман ветра", "Ледяное сердце",
            "Клинок вампира", "Клинок крита", "Тяжёлый молот", "Мантия мага",
            "Кольцо регена", "Сапоги скорости", "Клинок берсерка", "Корона властелина"
    };
    public static final int[] SHOP_COST = {
            900, 900, 500, 1000, 1200, 1800, 1100, 1000, 800, 1600,
            1300, 1400, 1500, 900, 1600, 700, 1700, 2400
    };
    public static final String[] SHOP_DESC = {
            "+30 к атаке", "+400 к здоровью", "+40 к скорости", "+20% к скорости атаки",
            "+150 HP, +15 к атаке", "+50 к атаке, +200 HP",
            "+25 к атаке, +10% скор. атаки", "+250 HP, +150 маны", "+25 скорости, +150 HP", "+40 атаки, +300 HP",
            "+25 атаки, +12% вампиризм", "+30 атаки, +20% крит", "+40 атаки, +250 HP", "+300 маны, +20 атаки",
            "+600 HP", "+80 скорости", "+35% скор. атаки", "+60 атаки, +400 HP, +10% крит"
    };

    public static final int BUFF_NONE = 0, BUFF_RED = 1, BUFF_BLUE = 2, CAMP_BOSS = 3, CAMP_RUNE = 4;
    public static final float BUFF_TIME = 45f;
    public static final float LORD_TIME = 60f;
    public static final float RUNE_TIME = 25f;

    public static final int MAX_LEVEL = 15;
    public static final int SIEGE_WAVE = 3; // каждая 3-я волна — осадный крип

    public static float xpNeed(int level) { return 100 + (level - 1) * 80f; }

    public static int teamColor(int team) {
        if (team == TEAM_BLUE) return 0xFF3B7BFF;
        if (team == TEAM_RED) return 0xFFFF4444;
        return 0xFFBBBB44;
    }

    public static String streakName(int streak) {
        if (streak >= 7) return "НЕОСТАНОВИМЫЙ!";
        if (streak >= 5) return "РАМПАГИЯ!";
        if (streak >= 3) return "ТРОЙНОЕ УБИЙСТВО!";
        if (streak == 2) return "ДВОЙНОЕ УБИЙСТВО!";
        return null;
    }

    public static String rankName(int rating) {
        if (rating >= 1700) return "Верховный";
        if (rating >= 1600) return "Мифик";
        if (rating >= 1500) return "Легенда";
        if (rating >= 1400) return "Эпик";
        if (rating >= 1300) return "Платина";
        if (rating >= 1200) return "Золото";
        if (rating >= 1100) return "Серебро";
        return "Бронза";
    }
}
