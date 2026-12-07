package com.zhek.mobilearena;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.List;

public class MainActivity extends Activity {
    Profile profile;
    TextView header, statsView, friendsView;
    Net.Scanner scanner;
    HashMap<String, String> found = new HashMap<>();
    Handler ui = new Handler(Looper.getMainLooper());
    int chosenMode = 3, chosenDiff = 1, chosenHero = C.HERO_WARRIOR;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        profile = new Profile(this);
        buildUi();
    }

    void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(30, 24, 30, 24);
        root.setBackgroundColor(0xFF0B0E1A);

        TextView title = new TextView(this);
        title.setText("ARENA LEGENDS  MOBA");
        title.setTextColor(0xFFFFC93B);
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        header = new TextView(this);
        header.setTextColor(0xFFE8ECF2);
        header.setTextSize(16);
        header.setPadding(0, 18, 0, 6);
        root.addView(header);

        LinearLayout profRow = new LinearLayout(this);
        profRow.setOrientation(LinearLayout.HORIZONTAL);
        Button editNick = btn("Сменить ник");
        editNick.setOnClickListener(v -> {
            EditText e = new EditText(this);
            e.setText(profile.nick);
            new AlertDialog.Builder(this)
                    .setTitle("Ваш ник")
                    .setView(e)
                    .setPositiveButton("OK", (d, w) -> {
                        profile.setNick(e.getText().toString());
                        refreshHeader();
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
        });
        Button addFriend = btn("Добавить друга");
        addFriend.setOnClickListener(v -> showAddFriend());
        profRow.addView(editNick);
        profRow.addView(addFriend);
        root.addView(profRow);

        statsView = new TextView(this);
        statsView.setTextColor(0xFF8A93A5);
        statsView.setTextSize(14);
        root.addView(statsView);

        TextView modeLabel = new TextView(this);
        modeLabel.setText("Режим и сложность (против ИИ или с другом):");
        modeLabel.setTextColor(0xFFB9C4CF);
        modeLabel.setPadding(0, 20, 0, 6);
        root.addView(modeLabel);

        LinearLayout modeRow = new LinearLayout(this);
        for (int m : new int[]{1, 3, 5}) {
            Button bt = btn(m + "x" + m);
            bt.setOnClickListener(v -> {
                chosenMode = m;
                refreshHeader();
            });
            bt.setId(100 + m);
            modeRow.addView(bt);
        }
        root.addView(modeRow);

        LinearLayout diffRow = new LinearLayout(this);
        String[] names = {"Лёгкие боты", "Средние боты", "Сложные боты"};
        for (int i = 0; i < 3; i++) {
            int d = i;
            Button bt = btn(names[i]);
            bt.setOnClickListener(v -> {
                chosenDiff = d;
                refreshHeader();
            });
            bt.setId(200 + d);
            diffRow.addView(bt);
        }
        root.addView(diffRow);

        TextView heroLabel = new TextView(this);
        heroLabel.setText("Ваш герой:");
        heroLabel.setTextColor(0xFFB9C4CF);
        heroLabel.setPadding(0, 20, 0, 6);
        root.addView(heroLabel);
        LinearLayout heroRow = new LinearLayout(this);
        LinearLayout heroRow2 = new LinearLayout(this);
        for (int i = 0; i < 8; i++) {
            int h = i;
            Button bt = btn(C.HERO_NAMES[i]);
            bt.setTextSize(11);
            bt.setOnClickListener(v -> {
                chosenHero = h;
                refreshHeader();
            });
            bt.setId(300 + h);
            (i < 4 ? heroRow : heroRow2).addView(bt);
        }
        root.addView(heroRow);
        root.addView(heroRow2);

        root.addView(btn2("ИГРАТЬ ПРОТИВ ИИ", 0xFF2A4D8F, v ->
                launch(new Intent(this, GameActivity.class)
                        .putExtra(GameActivity.EXTRA_ROLE, "solo")
                        .putExtra(GameActivity.EXTRA_MODE, chosenMode)
                        .putExtra(GameActivity.EXTRA_DIFF, chosenDiff)
                        .putExtra(GameActivity.EXTRA_HERO, chosenHero))));

        root.addView(btn2("ИГРА С ДРУГОМ: СОЗДАТЬ ИГРУ (хост)", 0xFF2A6F3F, v ->
                launch(new Intent(this, GameActivity.class)
                        .putExtra(GameActivity.EXTRA_ROLE, "host")
                        .putExtra(GameActivity.EXTRA_MODE, chosenMode)
                        .putExtra(GameActivity.EXTRA_DIFF, chosenDiff)
                        .putExtra(GameActivity.EXTRA_HERO, chosenHero))));

        root.addView(btn2("ПОДКЛЮЧИТЬСЯ ПО IP ДРУГА", 0xFF6F4A2A, v -> showJoinByIp()));

        root.addView(btn2("НАЙТИ ИГРУ В WI-FI СЕТИ", 0xFF4A3A6F, v -> showScan()));

        friendsView = new TextView(this);
        friendsView.setTextColor(0xFFB9C4CF);
        friendsView.setTextSize(14);
        friendsView.setPadding(0, 16, 0, 4);
        root.addView(friendsView);

        Button manageFriends = btn("Список друзей");
        manageFriends.setOnClickListener(v -> showFriends());
        root.addView(manageFriends);

        Button help = btn("Как играть + команды консоли");
        help.setOnClickListener(v -> showHelp());
        root.addView(help);

        ScrollView sc = new ScrollView(this);
        sc.addView(root);
        setContentView(sc);
        refreshHeader();
    }

    Button btn(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(13);
        return b;
    }

    Button btn2(String s, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(15);
        b.setTextColor(0xFFFFFFFF);
        b.setBackgroundColor(color);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 16;
        b.setLayoutParams(lp);
        return b;
    }

    void refreshHeader() {
        header.setText("Ник: " + profile.nick + "    ID: " + profile.uid + "    Ранг: " + C.rankName(profile.rating) + " (" + profile.rating + ")\nВыбрано: " + chosenMode + "x" + chosenMode + ", " +
                (chosenDiff == 2 ? "сложные" : chosenDiff == 1 ? "средние" : "лёгкие") + " боты, герой: " + C.HERO_NAMES[chosenHero]);
        statsView.setText("Матчи: " + profile.matches + "   Победы: " + profile.wins + "   Поражения: " + profile.losses +
                "   Убийства: " + profile.kills + "   Смерти: " + profile.deaths);
        List<Profile.Friend> fr = profile.friends();
        friendsView.setText(fr.isEmpty() ? "Друзей пока нет — добавьте по ID или нику" : "Друзей: " + fr.size());
        for (int m : new int[]{1, 3, 5}) {
            Button bt = findViewById(100 + m);
            if (bt != null) bt.setTextColor(m == chosenMode ? 0xFFFFC93B : 0xFFE8ECF2);
        }
        for (int d = 0; d < 3; d++) {
            Button bt = findViewById(200 + d);
            if (bt != null) bt.setTextColor(d == chosenDiff ? 0xFFFFC93B : 0xFFE8ECF2);
        }
        for (int h = 0; h < 8; h++) {
            Button bt = findViewById(300 + h);
            if (bt != null) bt.setTextColor(h == chosenHero ? 0xFFFFC93B : 0xFFE8ECF2);
        }
    }

    void showAddFriend() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        EditText nickOrId = new EditText(this);
        nickOrId.setHint("Ник или ID друга");
        EditText ip = new EditText(this);
        ip.setHint("IP друга (для быстрого подключения, необязательно)");
        box.addView(nickOrId);
        box.addView(ip);
        new AlertDialog.Builder(this)
                .setTitle("Добавить в друзья")
                .setView(box)
                .setPositiveButton("Добавить", (d, w) -> {
                    String id = nickOrId.getText().toString().trim();
                    if (!id.isEmpty()) {
                        profile.addFriend(id, ip.getText().toString().trim());
                        refreshHeader();
                        Toast.makeText(this, "Добавлено: " + id, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    void showFriends() {
        List<Profile.Friend> fr = profile.friends();
        StringBuilder sb = new StringBuilder();
        for (Profile.Friend f : fr) {
            sb.append(f.nick).append("  [").append(f.uid).append("]");
            if (!f.ip.isEmpty()) sb.append("  IP: ").append(f.ip);
            sb.append("\n");
        }
        if (fr.isEmpty()) sb.append("Список пуст");
        String[] items = new String[fr.size()];
        for (int i = 0; i < fr.size(); i++) {
            Profile.Friend f = fr.get(i);
            items[i] = f.nick + " (" + f.uid + ")" + (f.ip.isEmpty() ? "" : " — " + f.ip);
        }
        new AlertDialog.Builder(this)
                .setTitle("Друзья (нажмите, чтобы удалить)")
                .setItems(items, (d, w) -> {
                    profile.removeFriend(fr.get(w).uid);
                    refreshHeader();
                })
                .setPositiveButton("OK", null)
                .show();
    }

    void showJoinByIp() {
        List<Profile.Friend> fr = profile.friends();
        String lastIp = "";
        for (Profile.Friend f : fr) if (!f.ip.isEmpty()) { lastIp = f.ip; break; }
        EditText e = new EditText(this);
        e.setHint("IP хоста, например 192.168.1.42");
        e.setText(lastIp);
        new AlertDialog.Builder(this)
                .setTitle("Подключиться к другу")
                .setView(e)
                .setPositiveButton("Играть", (d, w) -> {
                    String ip = e.getText().toString().trim();
                    if (!ip.isEmpty()) {
                        launch(new Intent(this, GameActivity.class)
                                .putExtra(GameActivity.EXTRA_ROLE, "client")
                                .putExtra(GameActivity.EXTRA_IP, ip)
                                .putExtra(GameActivity.EXTRA_HERO, chosenHero));
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    void showScan() {
        found.clear();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView status = new TextView(this);
        status.setText("Поиск игр в вашей Wi-Fi сети...");
        status.setPadding(20, 10, 20, 10);
        box.addView(status);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Игры рядом")
                .setView(box)
                .setNegativeButton("Закрыть", (d, w) -> stopScan())
                .show();
        scanner = new Net.Scanner();
        scanner.start((ip, nick, players) -> ui.post(() -> {
            if (found.containsKey(ip)) return;
            found.put(ip, nick);
            status.setText("Найдено игр: " + found.size());
            Button join = btn("Присоединиться: " + nick + " [" + ip + "]");
            join.setOnClickListener(v -> {
                stopScan();
                dialog.dismiss();
                launch(new Intent(this, GameActivity.class)
                        .putExtra(GameActivity.EXTRA_ROLE, "client")
                        .putExtra(GameActivity.EXTRA_IP, ip)
                        .putExtra(GameActivity.EXTRA_HERO, chosenHero));
            });
            box.addView(join);
        }));
    }

    void stopScan() {
        if (scanner != null) {
            scanner.stop();
            scanner = null;
        }
    }

    void showHelp() {
        new AlertDialog.Builder(this)
                .setTitle("Как играть")
                .setMessage(
                        "ЦЕЛЬ: разрушить вражескую базу. Защищайте свою.\n\n" +
                        "УПРАВЛЕНИЕ:\n" +
                        "• Левая половина экрана — джойстик движения\n" +
                        "• Кнопка АТАКА — бить ближайшего врага\n" +
                        "• 3 круглые кнопки — способности героя\n" +
                        "• МАГАЗИН — покупка предметов за золото\n" +
                        "• ЧАТ — сообщения и консоль\n\n" +
                        "ЗОЛОТО и ОПЫТ: убивайте крипов, монстров, героев и башни.\n" +
                        "КРАСНЫЙ бафф (+25% атаки) и СИНИЙ бафф (мана, быстрые скиллы) — за убийство особых монстров в лесу.\n" +
                        "Кнопка БАЗА — возврат на фонтан (3 сек, лечит полностью). У базы быстрый реген.\n\n" +
                        "МУЛЬТИПЛЕЕР:\n" +
                        "• Один создаёт игру (хост), второй подключается по IP или через поиск в Wi-Fi\n" +
                        "• Играйте вместе против ботов или друг против друга\n" +
                        "• Добавляйте друзей по нику/ID в главном меню\n\n" +
                        "КОНСОЛЬ (доступна всем, вводится в чате):\n" +
                        "#ZHDADMIN help — список команд\n" +
                        "#ZHDADMIN деньги 5000 — выдать золото\n" +
                        "#ZHDADMIN уровень 15 — поднять уровень\n" +
                        "#ZHDADMIN слить НИК — забрать всё золото у игрока/бота\n" +
                        "#ZHDADMIN победа — мгновенная победа\n" +
                        "#ZHDADMIN поражение — мгновенное поражение\n" +
                        "#ZHDADMIN лечить [НИК] — полное восстановление\n" +
                        "#ZHDADMIN убить НИК — убить игрока/бота\n\n" +
                        "Английские варианты: money, level, drain, win, lose, heal, kill.")
                .setPositiveButton("Понятно", null)
                .show();
    }

    void launch(Intent i) {
        i.putExtra(GameActivity.EXTRA_NICK, profile.nick);
        i.putExtra(GameActivity.EXTRA_UID, profile.uid);
        startActivity(i);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshHeader();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopScan();
    }
}
