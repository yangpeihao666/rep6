import java.lang.reflect.*;
import java.io.File;
import java.util.*;
/** 离线环境无 surefire 插件时的等价运行器：反射执行所有 @Test 方法并汇总。 */
public class TestRunner {
    public static void main(String[] args) throws Exception {
        List<Class<?>> classes = new ArrayList<>();
        collect(new File(args[0]), "", classes);
        int passed = 0, failed = 0;
        for (Class<?> clazz : classes) {
            for (Method m : clazz.getDeclaredMethods()) {
                boolean isTest = Arrays.stream(m.getAnnotations())
                    .anyMatch(a -> a.annotationType().getName().equals("org.junit.jupiter.api.Test"));
                if (!isTest) continue;
                try {
                    java.lang.reflect.Constructor<?> ctor = clazz.getDeclaredConstructor(); ctor.setAccessible(true); Object instance = ctor.newInstance();
                    m.setAccessible(true);
                    m.invoke(instance);
                    System.out.println("PASS " + clazz.getSimpleName() + "." + m.getName());
                    passed++;
                } catch (InvocationTargetException e) {
                    System.out.println("FAIL " + clazz.getSimpleName() + "." + m.getName() + " -> " + e.getCause());
                    failed++;
                }
            }
        }
        System.out.println("Tests run: " + (passed + failed) + ", passed: " + passed + ", failed: " + failed);
        if (failed > 0) System.exit(1);
    }
    static void collect(File dir, String pkg, List<Class<?>> out) throws Exception {
        for (File f : dir.listFiles()) {
            if (f.isDirectory()) collect(f, pkg + f.getName() + ".", out);
            else if (f.getName().endsWith("Test.class") && !f.getName().contains("$"))
                out.add(Class.forName(pkg + f.getName().replace(".class", "")));
        }
    }
}
