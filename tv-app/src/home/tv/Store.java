package home.tv;

import android.content.Context;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

// Keeps what the page downloads on the TV's own storage, so it only has to be fetched once.
final class Store {
    static final long MINUTE = 60000, HOUR = 60 * MINUTE, FOREVER = Long.MAX_VALUE;
    static final long MOST = 60L << 20;
    // Pictures and slow lists wait in separate lines, so a slow list never holds up a picture.
    static final ExecutorService PICTURES = line(4), LISTS = line(3);
    static final AtomicInteger saved = new AtomicInteger();

    final File dir;

    Store(Context c) {
        dir = new File(c.getCacheDir(), "kept");
        dir.mkdirs();
        LISTS.execute(this::trim);
    }

    static ExecutorService line(int n) {
        return Executors.newFixedThreadPool(n, r -> {
            Thread t = new Thread(() -> {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND + android.os.Process.THREAD_PRIORITY_MORE_FAVORABLE);
                r.run();
            }, "home-store");
            t.setDaemon(true);
            return t;
        });
    }

    // A saved copy if it's fresh enough, otherwise a new one. If that fails, a copy up to `stale` old is better than nothing.
    byte[] keep(String key, long fresh, long stale, Callable<byte[]> make) throws IOException {
        File f = new File(dir, name(key));
        long age = f.exists() ? Math.max(0, System.currentTimeMillis() - f.lastModified()) : -1;
        if (age >= 0 && (fresh == FOREVER || age < fresh)) {
            try {
                byte[] b = read(f);
                if (fresh == FOREVER && age > 24 * HOUR) f.setLastModified(System.currentTimeMillis()); // still in use: keep it longest
                return b;
            } catch (IOException e) { age = -1; }
        }
        byte[] b;
        try { b = make.call(); } catch (Exception e) {
            if (age >= 0 && age < stale) return read(f);
            throw e instanceof IOException ? (IOException) e : new IOException(e);
        }
        save(f, b);
        return b;
    }

    void save(File f, byte[] b) {
        File part = new File(dir, f.getName() + "." + Thread.currentThread().getId());
        try {
            try (FileOutputStream o = new FileOutputStream(part)) { o.write(b); }
            if (!part.renameTo(f)) part.delete();
        } catch (IOException e) { part.delete(); }
        if (saved.incrementAndGet() % 60 == 0) trim();
    }

    // Over the limit: drop what hasn't been used for longest.
    void trim() {
        File[] l = dir.listFiles();
        if (l == null) return;
        long all = 0;
        for (File f : l) all += f.length();
        if (all <= MOST) return;
        long[][] by = new long[l.length][];
        for (int i = 0; i < l.length; i++) by[i] = new long[] {l[i].lastModified(), i};
        Arrays.sort(by, (a, b) -> Long.compare(a[0], b[0]));
        for (long[] x : by) {
            if (all <= MOST * 3 / 4) return;
            File f = l[(int) x[1]];
            all -= f.length();
            f.delete();
        }
    }

    static byte[] read(File f) throws IOException {
        try (InputStream i = new FileInputStream(f)) { return Page.read(i); }
    }

    static String name(String key) {
        try { return new BigInteger(1, MessageDigest.getInstance("SHA-1").digest(key.getBytes("UTF-8"))).toString(36); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    // An answer that isn't ready yet. WebView asks for one thing at a time and waits for each answer, so
    // answering right away and filling it in later lets everything load side by side.
    static final class Later extends InputStream {
        final Future<byte[]> f;
        ByteArrayInputStream in;

        Later(ExecutorService line, Callable<byte[]> make) { f = line.submit(make); }

        ByteArrayInputStream in() throws IOException {
            if (in == null) try { in = new ByteArrayInputStream(f.get()); }
            catch (InterruptedException | ExecutionException e) { throw new IOException(e); }
            return in;
        }

        @Override public int read() throws IOException { return in().read(); }
        @Override public int read(byte[] b, int off, int len) throws IOException { return in().read(b, off, len); }
        @Override public long skip(long n) throws IOException { return in().skip(n); }
        @Override public int available() throws IOException { return in().available(); }
    }
}
