package app.mg4dash.radiodash;

import android.content.Context;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cache de réflexion et d'identifiants de ressources partagé par tout le module : évite de répéter Class.forName,
 * getMethod, getDeclaredField et Resources.getIdentifier dans les boucles d'affichage et de rafraîchissement.
 */
final class Reflect {
    private Reflect() {}

    private static final Object MISS = new Object();
    private static final ConcurrentHashMap<String, Object> CLASSES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Object> METHODS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Object> FIELDS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Object> CTORS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Integer> IDS = new ConcurrentHashMap<>();

    static Class<?> cls(String name) {
        if (name == null) return null;
        Object v = CLASSES.get(name);
        if (v != null) return v == MISS ? null : (Class<?>) v;
        try {
            Class<?> c = Class.forName(name);
            CLASSES.put(name, c);
            return c;
        } catch (Throwable t) {
            CLASSES.put(name, MISS);
            return null;
        }
    }

    static Method method(Class<?> c, String name, Class<?>... params) {
        if (c == null || name == null) return null;
        String key = methodKey(c, name, params);
        Object v = METHODS.get(key);
        if (v != null) return v == MISS ? null : (Method) v;
        try {
            Method m = c.getMethod(name, params);
            m.setAccessible(true);
            METHODS.put(key, m);
            return m;
        } catch (Throwable t) {
            METHODS.put(key, MISS);
            return null;
        }
    }

    static Field field(Class<?> c, String name) {
        if (c == null || name == null) return null;
        String key = c.getName() + "#" + name;
        Object v = FIELDS.get(key);
        if (v != null) return v == MISS ? null : (Field) v;
        for (Class<?> cur = c; cur != null; cur = cur.getSuperclass()) {
            try {
                Field f = cur.getDeclaredField(name);
                f.setAccessible(true);
                FIELDS.put(key, f);
                return f;
            } catch (NoSuchFieldException ignored) {
            } catch (Throwable t) {
                FIELDS.put(key, MISS);
                return null;
            }
        }
        FIELDS.put(key, MISS);
        return null;
    }

    static Constructor<?> ctor(Class<?> c, Class<?>... params) {
        if (c == null) return null;
        String key = methodKey(c, "<init>", params);
        Object v = CTORS.get(key);
        if (v != null) return v == MISS ? null : (Constructor<?>) v;
        try {
            Constructor<?> ct = c.getConstructor(params);
            ct.setAccessible(true);
            CTORS.put(key, ct);
            return ct;
        } catch (Throwable t) {
            CTORS.put(key, MISS);
            return null;
        }
    }

    static Object call(Object target, String name) {
        if (target == null) return null;
        Method m = method(target.getClass(), name);
        if (m == null) return null;
        try { return m.invoke(target); } catch (Throwable t) { return null; }
    }

    static Object call(Object target, String name, Class<?> p0, Object a0) {
        if (target == null) return null;
        Method m = method(target.getClass(), name, p0);
        if (m == null) return null;
        try { return m.invoke(target, a0); } catch (Throwable t) { return null; }
    }

    static Object fieldValue(Object target, String name) {
        if (target == null) return null;
        Field f = field(target.getClass(), name);
        if (f == null) return null;
        try { return f.get(target); } catch (Throwable t) { return null; }
    }

    static int id(Context c, String name, String defType) {
        if (c == null || name == null || defType == null) return 0;
        String pkg = c.getPackageName();
        String key = (pkg == null ? "" : pkg) + ":" + defType + ":" + name;
        Integer cached = IDS.get(key);
        if (cached != null) return cached;
        int id = c.getResources().getIdentifier(name, defType, pkg);
        IDS.put(key, id);
        return id;
    }

    private static String methodKey(Class<?> c, String name, Class<?>[] params) {
        if (params == null || params.length == 0) return c.getName() + "#" + name + "()";
        StringBuilder sb = new StringBuilder(c.getName()).append('#').append(name).append('(');
        for (int i = 0; i < params.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(params[i] == null ? "null" : params[i].getName());
        }
        return sb.append(')').toString();
    }
}
