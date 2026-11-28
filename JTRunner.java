import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.security.Permission;

/* Helper used by Java Tutor's Run button. It stays loaded in one Java session,
   compiles each submission with javac and runs it in a fresh class loader. */
public class JTRunner {
    static String DIR = "/files/";
    static int runs = 0;
    static File current = null;

    static class ExitTrap extends SecurityException { final int code; ExitTrap(int c) { super("System.exit(" + c + ")"); code = c; } }
    static class Guard extends SecurityManager {
        volatile boolean active = false;
        @Override public void checkPermission(Permission p) { }
        @Override public void checkPermission(Permission p, Object ctx) { }
        @Override public void checkExit(int status) { if (active) throw new ExitTrap(status); }
    }
    static final Guard GUARD = new Guard();
    static { try { System.setSecurityManager(GUARD); } catch (Throwable t) { } }

    /* Capped output: stops storing after 40,000 characters. */
    static class Cap extends OutputStream {
        final ByteArrayOutputStream buf = new ByteArrayOutputStream(); boolean cut = false;
        @Override public void write(int b) { if (buf.size() < 40000) buf.write(b); else cut = true; }
        @Override public void write(byte[] b, int o, int n) { int room = 40000 - buf.size(); if (room <= 0) { cut = true; return; } if (n > room) { cut = true; n = room; } buf.write(b, o, n); }
        String text() { try { return buf.toString("UTF-8") + (cut ? "\n... (output cut off)" : ""); } catch (UnsupportedEncodingException e) { return buf.toString(); } }
    }
    static void deleteTree(File f) { File[] k = f.listFiles(); if (k != null) for (File c : k) deleteTree(c); f.delete(); }

    /* sources: file paths separated by \n. Returns "0\n" or "<code>\n<compiler messages>". */
    public static String compile(String sources) {
        if (current != null) deleteTree(current);
        current = new File(DIR + "jt/r" + (++runs));
        current.mkdirs();
        java.util.List<String> all = new java.util.ArrayList<String>(java.util.Arrays.asList(
            "-d", current.getPath(), "-g", "-nowarn", "-encoding", "UTF-8", "-Xmaxerrs", "50"));
        for (String f : sources.split("\n")) if (!f.isEmpty()) all.add(f);
        StringWriter sw = new StringWriter();
        int rc = com.sun.tools.javac.Main.compile(all.toArray(new String[0]), new PrintWriter(sw, true));
        return rc + "\n" + sw.toString();
    }

    /* inFiles / outFiles: names separated by \n (may be empty). Returns the console text. */
    public static String run(String mainClass, String stdinPath, String inFiles, String outFiles) {
        PrintStream oldOut = System.out, oldErr = System.err; InputStream oldIn = System.in;
        Cap cap = new Cap();
        PrintStream ps;
        try { ps = new PrintStream(cap, true, "UTF-8"); } catch (UnsupportedEncodingException e) { ps = new PrintStream(cap, true); }
        try {
            for (String f : inFiles.split("\n")) if (!f.isEmpty()) copy(new File("/str/jtin_" + f), new File(DIR + f));
            for (String f : outFiles.split("\n")) if (!f.isEmpty()) new File(DIR + f).delete();
            System.setIn(new FileInputStream(stdinPath));
            System.setOut(ps); System.setErr(ps);
            URLClassLoader cl = new URLClassLoader(new URL[] { current.toURI().toURL() }, JTRunner.class.getClassLoader());
            Method m = Class.forName(mainClass, true, cl).getMethod("main", String[].class);
            GUARD.active = true;
            try {
                m.invoke(null, (Object) new String[0]);
            } catch (InvocationTargetException e) {
                Throwable t = e.getCause();
                if (!(t instanceof ExitTrap)) report(ps, t);
            } catch (ExceptionInInitializerError e) {
                report(ps, e.getCause() != null ? e.getCause() : e);
            } finally {
                GUARD.active = false;
            }
        } catch (Throwable t) {
            if (!(t instanceof ExitTrap)) report(ps, t);
        } finally {
            ps.flush();
            System.setOut(oldOut); System.setErr(oldErr); System.setIn(oldIn);
        }
        return cap.text();
    }
    static void report(PrintStream ps, Throwable t) {
        ps.flush();
        ps.println();
        ps.println("Exception in thread \"main\" " + t);
        for (StackTraceElement s : t.getStackTrace()) {
            String k = s.getClassName();
            if (k.startsWith("JTRunner")) break;
            if (k.startsWith("java.") || k.startsWith("sun.") || k.startsWith("jdk.")) continue;
            ps.println("\tat " + s);
        }
    }
    static void copy(File a, File b) throws IOException {
        try (InputStream in = new FileInputStream(a); OutputStream out = new FileOutputStream(b)) {
            byte[] buf = new byte[8192]; int n; while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
    }
    /* quick local test */
    public static void main(String[] a) { System.out.println("ok"); }
}
