package io.github.dbstjr3377.dungeontrain.sim;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.MethodModel;
import java.lang.reflect.AccessFlag;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * 서버 없이 게임 코드를 그대로 돌린다. 인자: 단계 이름, 결과 폴더, 스레드 수.
 * 전투 코드는 static 상태를 쓰므로 스레드마다 클래스를 따로 읽어 서로 섞이지 않게 한다.
 */
public final class Launcher {
    private static final String PKG = "io.github.dbstjr3377.dungeontrain.sim.";
    /** 서버 레지스트리가 있어야 초기화되는 클래스. 값은 쓰지 않으므로 초기화를 지우고 null로 둔다. */
    private static final Set<String> NO_INIT = Set.of("org.bukkit.Sound", "org.bukkit.attribute.Attribute");
    /** 쓰는 메서드만 만든 추상 클래스. 추상 표시를 지워 바로 만들 수 있게 한다. */
    private static final Set<String> CONCRETE = Set.of(PKG + "SimPlayer", PKG + "SimWorld", PKG + "SimScheduler",
            PKG + "SimTask", PKG + "SimScale", PKG + "SimBlock");

    private Launcher() {}

    public static void main(String[] args) throws Exception {
        String phase = args[0];
        Path dir = Path.of(args[1]);
        int threads = Integer.parseInt(args[2]);
        Files.createDirectories(dir);
        long start = System.nanoTime();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<List<String>>> parts = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            int shard = i;
            parts.add(pool.submit((Callable<List<String>>) () -> run(phase, dir, shard, threads)));
        }
        List<String> out = new ArrayList<>();
        try {
            for (Future<List<String>> f : parts) out.addAll(f.get());
        } finally {
            pool.shutdownNow();
        }
        Files.write(dir.resolve(phase + ".tsv"), out);
        System.out.printf("%s: %d줄, %.1f초%n", phase, out.size(), (System.nanoTime() - start) / 1e9);
    }

    @SuppressWarnings("unchecked")
    private static List<String> run(String phase, Path dir, int shard, int shards) throws Exception {
        Loader l = new Loader();
        Thread.currentThread().setContextClassLoader(l);
        Class<?> c = l.loadClass(PKG + "Phases");
        return (List<String>) c.getMethod("run", String.class, Path.class, int.class, int.class).invoke(null, phase, dir, shard, shards);
    }

    private static final class Loader extends URLClassLoader {
        Loader() throws MalformedURLException { super(urls(), ClassLoader.getPlatformClassLoader()); }

        private static URL[] urls() throws MalformedURLException {
            List<URL> l = new ArrayList<>();
            for (String s : System.getProperty("java.class.path").split(File.pathSeparator))
                if (!s.isEmpty()) l.add(Path.of(s).toUri().toURL());
            return l.toArray(URL[]::new);
        }

        @Override protected Class<?> findClass(String name) throws ClassNotFoundException {
            if (!NO_INIT.contains(name) && !CONCRETE.contains(name)) return super.findClass(name);
            try (InputStream in = findResource(name.replace('.', '/') + ".class").openStream()) {
                ClassFile cf = ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(
                        java.lang.classfile.ClassHierarchyResolver.ofResourceParsing(this)));
                ClassModel m = cf.parse(in.readAllBytes());
                byte[] b = cf.transformClass(m, (builder, e) -> {
                    if (e instanceof MethodModel x && NO_INIT.contains(name) && x.methodName().equalsString("<clinit>")) return;
                    if (e instanceof java.lang.classfile.AccessFlags f && CONCRETE.contains(name))
                        builder.withFlags(f.flagsMask() & ~AccessFlag.ABSTRACT.mask());
                    else builder.with(e);
                });
                return defineClass(name, b, 0, b.length);
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }
}
