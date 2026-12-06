package com.zhek.mobilearena;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class Net {
    public static final int TCP_PORT = 45454;
    public static final int UDP_PORT = 45455;

    public interface Listener {
        void onLine(JSONObject msg);
        void onPeerJoined(int pid, String nick, String uid);
        void onDisconnected();
    }

    public static class Conn {
        public Socket socket;
        public PrintWriter out;
        public int pid;
        public String nick = "?";
        public String uid = "";
        public int heroType;

        public void send(JSONObject o) {
            try {
                if (out != null) out.println(o.toString());
            } catch (Exception ignored) {
            }
        }
    }

    public static class Server {
        public ServerSocket server;
        public List<Conn> clients = new CopyOnWriteArrayList<>();
        public Listener listener;
        public volatile boolean running;
        public int nextPid = 1;
        Thread acceptThread;

        public void start(Listener l) throws Exception {
            listener = l;
            server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(TCP_PORT), 8);
            running = true;
            acceptThread = new Thread(() -> {
                while (running) {
                    try {
                        Socket s = server.accept();
                        Conn c = new Conn();
                        c.socket = s;
                        c.out = new PrintWriter(s.getOutputStream(), true);
                        c.pid = nextPid++;
                        clients.add(c);
                        BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()));
                        Thread t = new Thread(() -> readLoop(c, in));
                        t.setDaemon(true);
                        t.start();
                        if (listener != null) listener.onPeerJoined(c.pid, c.nick, c.uid);
                    } catch (Exception e) {
                        if (running) break;
                    }
                }
            });
            acceptThread.setDaemon(true);
            acceptThread.start();
        }

        void readLoop(Conn c, BufferedReader in) {
            try {
                String line;
                while (running && (line = in.readLine()) != null) {
                    try {
                        JSONObject o = new JSONObject(line);
                        if (c.nick.equals("?") && o.has("t") && o.getString("t").equals("hello")) {
                            c.nick = o.optString("nick", "Игрок");
                            c.uid = o.optString("uid", "");
                        }
                        if (listener != null) listener.onLine(o);
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception ignored) {
            }
            clients.remove(c);
            try { c.socket.close(); } catch (Exception ignored) {}
            if (listener != null) {
                Handler h = new Handler(Looper.getMainLooper());
                h.post(() -> {
                    if (listener != null) listener.onDisconnected();
                });
            }
        }

        public void broadcast(JSONObject o) {
            for (Conn c : clients) c.send(o);
        }

        public void stop() {
            running = false;
            try { server.close(); } catch (Exception ignored) {}
            for (Conn c : clients) {
                try { c.socket.close(); } catch (Exception ignored) {}
            }
            clients.clear();
        }
    }

    public static class Client {
        public Socket socket;
        public PrintWriter out;
        public Listener listener;
        public volatile boolean connected;
        Thread reader;

        public void connect(String host, Listener l) throws Exception {
            listener = l;
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, TCP_PORT), 6000);
            socket.setTcpNoDelay(true);
            out = new PrintWriter(socket.getOutputStream(), true);
            connected = true;
            reader = new Thread(() -> {
                try {
                    BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                    String line;
                    while (connected && (line = in.readLine()) != null) {
                        try {
                            JSONObject o = new JSONObject(line);
                            if (listener != null) listener.onLine(o);
                        } catch (Exception ignored) {
                        }
                    }
                } catch (Exception ignored) {
                }
                connected = false;
                if (listener != null) {
                    Handler h = new Handler(Looper.getMainLooper());
                    h.post(() -> {
                        if (listener != null) listener.onDisconnected();
                    });
                }
            });
            reader.setDaemon(true);
            reader.start();
        }

        public void send(JSONObject o) {
            try {
                if (out != null && connected) out.println(o.toString());
            } catch (Exception ignored) {
            }
        }

        public void stop() {
            connected = false;
            try { socket.close(); } catch (Exception ignored) {}
        }
    }

    public interface DiscoveryCb {
        void onFound(String ip, String nick, int players);
    }

    public static class Advertiser {
        DatagramSocket socket;
        volatile boolean running;

        public void start(String nick, int players) {
            running = true;
            Thread t = new Thread(() -> {
                try {
                    socket = new DatagramSocket();
                    socket.setBroadcast(true);
                    while (running) {
                        try {
                            JSONObject o = new JSONObject();
                            o.put("t", "adv");
                            o.put("nick", nick);
                            o.put("players", players);
                            o.put("app", "arena");
                            byte[] b = o.toString().getBytes("UTF-8");
                            for (String bip : new String[]{"255.255.255.255", "192.168.1.255", "192.168.0.255"}) {
                                try {
                                    socket.send(new DatagramPacket(b, b.length, InetAddress.getByName(bip), UDP_PORT));
                                } catch (Exception ignored) {
                                }
                            }
                        } catch (Exception ignored) {
                        }
                        try { Thread.sleep(2000); } catch (Exception ignored) {}
                    }
                } catch (Exception ignored) {
                }
            });
            t.setDaemon(true);
            t.start();
        }

        public void stop() {
            running = false;
            if (socket != null) socket.close();
        }
    }

    public static class Scanner {
        MulticastSocket socket;
        volatile boolean running;

        public void start(DiscoveryCb cb) {
            running = true;
            Thread t = new Thread(() -> {
                try {
                    socket = new MulticastSocket(UDP_PORT);
                    socket.setBroadcast(true);
                    byte[] buf = new byte[2048];
                    while (running) {
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        try {
                            socket.receive(p);
                            String s = new String(p.getData(), 0, p.getLength(), "UTF-8");
                            JSONObject o = new JSONObject(s);
                            if (o.optString("app", "").equals("arena") && o.optString("t").equals("adv")) {
                                if (cb != null) cb.onFound(p.getAddress().getHostAddress(), o.optString("nick", "?"), o.optInt("players", 1));
                            }
                        } catch (Exception ignored) {
                        }
                    }
                } catch (Exception ignored) {
                }
            });
            t.setDaemon(true);
            t.start();
        }

        public void stop() {
            running = false;
            if (socket != null) socket.close();
        }
    }

    public static String localIp() {
        try {
            java.util.Enumeration<java.net.NetworkInterface> en = java.net.NetworkInterface.getNetworkInterfaces();
            while (en.hasMoreElements()) {
                java.net.NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                java.util.Enumeration<InetAddress> ad = ni.getInetAddresses();
                while (ad.hasMoreElements()) {
                    InetAddress a = ad.nextElement();
                    if (a instanceof java.net.Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) {
        }
        return "127.0.0.1";
    }
}
