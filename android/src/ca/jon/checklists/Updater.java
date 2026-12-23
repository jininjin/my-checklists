package ca.jon.checklists;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;

/** Downloads newer page files, checks every one, and only then makes them current. */
class Updater {
    static final int SHELL = 1;
    static final int NONE = 0, READY = 1, NEEDS_INSTALL = 2;
    interface Bundled { InputStream open(String name) throws IOException; }
    private final File dir; private final String base; private final Bundled bundled;
    private final int bundledVersion;

    Updater(File dir, String base, Bundled bundled) {
        this.dir = dir; this.base = base; this.bundled = bundled;
        int v = 0;
        try { v = version(text(bundled.open("version.txt"))); } catch (Exception ignored) { }
        bundledVersion = v;
    }
    static int version(String t) { try { return Integer.parseInt(t.split("\n")[0].trim()); } catch (RuntimeException e) { return 0; } }
    private int note(String name) { try { return version(text(new FileInputStream(new File(dir, name)))); } catch (Exception e) { return 0; } }
    private void note(String name, int v) throws IOException { File t = new File(dir, name + ".new"); FileOutputStream o = new FileOutputStream(t); try { o.write(("" + v).getBytes("UTF-8")); } finally { o.close(); } if (!t.renameTo(new File(dir, name))) throw new IOException("rename"); }

    /** The folder to show, or null for the files that came with the app. */
    File current() { int v = note("current"); File f = new File(dir, "v" + v); return v > bundledVersion && f.isDirectory() ? f : null; }
    int currentVersion() { File f = current(); return f == null ? bundledVersion : Integer.parseInt(f.getName().substring(1)); }
    /** Called when an update didn't start properly: go back and don't try that version again. */
    void reject() { try { int v = currentVersion(); note("bad", v); note("current", 0); } catch (IOException ignored) { } }

    int check() throws Exception { return check(false); }
    /** force: the person asked, so also retry a version that failed before. */
    synchronized int check(boolean force) throws Exception {
        if (force) new File(dir, "bad").delete();
        String list = text(get("version.txt"));
        int v = version(list), have = currentVersion();
        if (v <= have || v == note("bad")) return NONE;
        String[] lines = list.split("\n");
        if (Integer.parseInt(lines[1].trim().split(" ")[1]) > SHELL) return NEEDS_INSTALL;
        dir.mkdirs();
        File tmp = new File(dir, "tmp"), old = current(); wipe(tmp);
        for (int i = 2; i < lines.length; i++) {
            if (lines[i].trim().isEmpty()) continue;
            String want = lines[i].substring(0, 64), name = lines[i].substring(64).trim();
            if (!name.matches("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*(/[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)*)?")) throw new IOException("name " + name);
            byte[] b = null;
            try { b = bytes(old != null && new File(old, name).exists() ? new FileInputStream(new File(old, name)) : bundled.open(name)); } catch (IOException ignored) { }
            if (b == null || !sha(b).equals(want)) b = bytes(get(name));
            if (!sha(b).equals(want)) throw new IOException("checksum " + name);
            File out = new File(tmp, name); out.getParentFile().mkdirs();
            FileOutputStream o = new FileOutputStream(out); try { o.write(b); } finally { o.close(); }
        }
        FileOutputStream o = new FileOutputStream(new File(tmp, "version.txt")); try { o.write(list.getBytes("UTF-8")); } finally { o.close(); }
        File next = new File(dir, "v" + v); wipe(next);
        if (!tmp.renameTo(next)) throw new IOException("rename");
        note("current", v);
        File[] all = dir.listFiles();
        if (all != null) for (File f : all) if (f.isDirectory() && !f.equals(next) && !f.equals(old)) wipe(f);
        return READY;
    }
    private InputStream get(String name) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(base + name + "?t=" + System.currentTimeMillis()).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setUseCaches(false);
        if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
        return c.getInputStream();
    }
    static byte[] bytes(InputStream in) throws IOException { try { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > 20000000) throw new IOException("too big"); } return o.toByteArray(); } finally { in.close(); } }
    static String text(InputStream in) throws IOException { return new String(bytes(in), "UTF-8"); }
    static String sha(byte[] b) throws Exception { StringBuilder s = new StringBuilder(); for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) s.append(String.format("%02x", x)); return s.toString(); }
    static void wipe(File f) { File[] k = f.listFiles(); if (k != null) for (File x : k) wipe(x); f.delete(); }
}
