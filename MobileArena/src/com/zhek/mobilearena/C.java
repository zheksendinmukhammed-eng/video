package com.zhek.mobilearena;

public class C {
    public static final int WORLD = 4000;
    public static final int TEAM_BLUE = 0, TEAM_RED = 1, TEAM_NEUTRAL = -1;

    public static final int HERO_WARRIOR = 0, HERO_MAGE = 1, HERO_MARKSMAN = 2, HERO_ASSASSIN = 3,
            HERO_EXECUTIONER = 4, HERO_STORMPRIEST = 5, HERO_HUNTRESS = 6, HERO_CHAOSBLADE = 7;
    public static final String[] HERO_NAMES = {
            "Лунный Клинок", "Звёздная Ведьма", "Огненный Сокол", "Теневой Танец",
            "Палач", "Громовой Жрец", "Охотница", "Клинок Хаоса"
    };
    public static final int[] HERO_COLORS = {
            0xFF6FA8FF, 0xFFB26FFF, 0xFFFF8A3D, 0xFF4DE1C1,
            0xFFE05555, 0xFFFFD75E, 0xFF7FE07F, 0xFFC46BFF
    };
    public static final String[][] SKILL_NAMES = {
            {"Прорыв", "Вихрь клинков", "Клич войны"},
            {"Звёздная стрела", "Метеор", "Прыжок сквозь пространство"},
            {"Ярость сокола", "Веер огня", "Кувырок"},
            {"Шаг в тень", "Ядовитая волна", "Невидимость"},
            {"Взмах топора", "Казнь", "Кровавый щит"},
            {"Разряд грома", "Столб бури", "Телепорт жреца"},
            {"Залп охотницы", "Ливень стрел", "Отскок"},
            {"Разлом хаоса", "Взрыв порчи", "Пелена тьмы"}
    };

    public static final int SHOP_COUNT = 10;
    public static final String[] SHOP_NAMES = {
            "Клинок", "Доспех", "Сапоги", "Лук ярости", "Корона", "Клинок бури",
            "Кинжал яда", "Амулет жизни", "Талисман ветра", "Ледяное сердце"
    };
    public static final int[] SHOP_COST = {900, 900, 500, 1000, 1200, 1800, 1100, 1000, 800, 1600};
    public static final String[] SHOP_DESC = {
            "+30 к атаке", "+400 к здоровью", "+40 к скорости", "+20% к скорости атаки",
            "+150 HP, +15 к атаке", "+50 к атаке, +200 HP",
            "+25 к атаке, +10% скор. атаки", "+250 HP, +150 маны", "+25 скорости, +150 HP", "+40 атаки, +300 HP"
    };

    public static final int BUFF_NONE = 0, BUFF_RED = 1, BUFF_BLUE = 2;
    public static final float BUFF_TIME = 45f;

    public static final int MAX_LEVEL = 15;

    public static float xpNeed(int level) { return 100 + (level - 1) * 80f; }

    public static int teamColor(int team) {
        if (team == TEAM_BLUE) return 0xFF3B7BFF;
        if (team == TEAM_RED) return 0xFFFF4444;
        return 0xFFBBBB44;
    }

    public static String rankName(int rating) {
        if (rating >= 1600) return "Мифик";
        if (rating >= 1500) return "Легенда";
        if (rating >= 1400) return "Эпик";
        if (rating >= 1300) return "Платина";
        if (rating >= 1200) return "Золото";
        if (rating >= 1100) return "Серебро";
        return "Бронза";
    }
}
