package cobble.rt;

import com.google.gson.internal.$Gson$Types;
import java.lang.annotation.Annotation;
import java.lang.reflect.*;
import java.util.*;

/**
 * TeaVM forgets generic types and field annotations. KeepTypes writes them into GenericTable at build time, and
 * every call to Field.getGenericType, Class.getGenericSuperclass, ... in the woven classes comes here instead.
 */
public final class Generics {
	private Generics() {}

	public static Type field(Field f) { Type t = GenericTable.field(f.getDeclaringClass().getName(), f.getName()); return t != null ? t : raw(f.getType()); }
	public static Type superclass(Class<?> c) { Type[] t = GenericTable.supers(c.getName()); return t != null && t[0] != null ? t[0] : raw(c.getSuperclass()); }
	public static Type[] interfaces(Class<?> c) {
		Type[] t = GenericTable.supers(c.getName());
		if (t != null) return Arrays.copyOfRange(t, 1, t.length);
		Class<?>[] i = c.getInterfaces(); Type[] out = new Type[i.length];
		for (int k = 0; k < i.length; k++) out[k] = raw(i[k]);
		return out;
	}
	@SuppressWarnings("rawtypes")
	public static TypeVariable[] params(Class<?> c) {
		String s = GenericTable.params(c.getName()); if (s == null) return new TypeVariable[0];
		String[] n = s.split(","); TypeVariable[] out = new TypeVariable[n.length];
		for (int k = 0; k < n.length; k++) out[k] = new Var(c, n[k]);
		return out;
	}
	private static final Annotation[] NONE = {};
	public static Annotation[] annotations(Field f) { Annotation[] a = GenericTable.annotations(f.getDeclaringClass().getName(), f.getName()); return a == null ? NONE : a; }
	public static Annotation annotation(Field f, Class<?> type) { for (Annotation a : annotations(f)) if (type.isInstance(a)) return a; return null; }
	public static Annotation annotation(Method m, Class<?> type) { return null; }
	/** "f" = was final in the source, "l" = lateinit */
	public static boolean has(Field f, String flag) { String s = GenericTable.flags(f.getDeclaringClass().getName(), f.getName()); return s != null && s.contains(flag); }

	public static com.google.gson.reflect.TypeToken<?> parameterized(Type raw, Type[] args) { return com.google.gson.reflect.TypeToken.get($Gson$Types.newParameterizedTypeWithOwner(null, raw, args)); }

	// used by the generated table
	static Type raw(Class<?> c) { return (Type) (Object) c; }
	static Type param(Class<?> owner, Class<?> raw, Type[] args) { return $Gson$Types.newParameterizedTypeWithOwner(owner == null ? null : raw(owner), raw(raw), args); }
	static Type array(Type t) { return $Gson$Types.arrayOf(t); }
	static Type upper(Type t) { return $Gson$Types.subtypeOf(t); }
	static Type lower(Type t) { return $Gson$Types.supertypeOf(t); }
	static Type var(Class<?> c, String name) { return new Var(c, name); }

	/** Collection -> its element, Map -> key and value. Java's own collections have no table, their arguments are used as they are. */
	public static Type element(Type context, Class<?> raw) { Type[] a = args(context, raw, Collection.class); return a == null ? Object.class : a[0]; }
	public static Type[] keyValue(Type context, Class<?> raw) {
		if (context == Properties.class) return new Type[] { String.class, String.class };
		Type[] a = args(context, raw, Map.class);
		return a == null || a.length < 2 ? new Type[] { Object.class, Object.class } : a;
	}
	private static Type[] args(Type context, Class<?> raw, Class<?> target) {
		if (context instanceof WildcardType w) context = w.getUpperBounds()[0];
		for (int depth = 0; depth < 20; depth++) {
			if (GenericTable.supers(raw.getName()) == null) {
				if (!(context instanceof ParameterizedType p)) return null;
				Type[] a = p.getActualTypeArguments().clone();
				for (int k = 0; k < a.length; k++) if (a[k] instanceof WildcardType w) a[k] = w.getUpperBounds()[0];
				return a;
			}
			Type next = null;
			if (raw.getSuperclass() != null && target.isAssignableFrom(raw.getSuperclass())) next = superclass(raw);
			else for (Type t : interfaces(raw)) if (target.isAssignableFrom($Gson$Types.getRawType(t))) { next = t; break; }
			if (next == null) return null;
			context = $Gson$Types.resolve(context, raw, next); raw = $Gson$Types.getRawType(next);
		}
		return null;
	}

	static final class Var implements TypeVariable<Class<?>> {
		final Class<?> owner; final String name;
		Var(Class<?> owner, String name) { this.owner = owner; this.name = name; }
		public Type[] getBounds() { return new Type[] { raw(Object.class) }; }
		public Class<?> getGenericDeclaration() { return owner; }
		public String getName() { return name; }
		public AnnotatedType[] getAnnotatedBounds() { return null; }
		public <T extends Annotation> T getAnnotation(Class<T> c) { return null; }
		public Annotation[] getAnnotations() { return NONE; }
		public Annotation[] getDeclaredAnnotations() { return NONE; }
		@Override public boolean equals(Object o) { return o instanceof Var v && v.owner == owner && v.name.equals(name); }
		@Override public int hashCode() { return owner.hashCode() * 31 + name.hashCode(); }
		@Override public String toString() { return name; }
	}
}
