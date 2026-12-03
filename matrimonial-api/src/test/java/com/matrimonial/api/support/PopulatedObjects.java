package com.matrimonial.api.support;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Test helper that builds a bean with every field set to a deterministic non-default value, so a mapper round trip can be
 * asserted field by field. Deterministic: values depend only on the field name and type.
 */
public final class PopulatedObjects {

    private static final Instant FIXED = Instant.parse("2025-03-04T05:06:07Z");

    private PopulatedObjects() {
    }

    public static <T> T populated(Class<T> type) {
        return type.cast(value(type, type, "root", 0));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object value(Class<?> raw, Type generic, String name, int depth) {
        if (raw == String.class || raw == CharSequence.class) return name + "-value";
        if (raw == boolean.class || raw == Boolean.class) return Boolean.TRUE;
        if (raw == int.class || raw == Integer.class) return 7;
        if (raw == long.class || raw == Long.class) return 11L;
        if (raw == double.class || raw == Double.class) return 1.5d;
        if (raw == float.class || raw == Float.class) return 2.5f;
        if (raw == short.class || raw == Short.class) return (short) 3;
        if (raw == byte.class || raw == Byte.class) return (byte) 1;
        if (raw == char.class || raw == Character.class) return 'x';
        // Already in plain form: incomes are read back without the storage padding of numeric(19,4) (AmountCurrency.plain).
        if (raw == BigDecimal.class) return new BigDecimal("12.5");
        if (raw == Instant.class) return FIXED;
        if (raw == LocalDate.class) return LocalDate.of(1995, 2, 3);
        if (raw == LocalDateTime.class) return LocalDateTime.of(2025, 3, 4, 5, 6, 7);
        if (raw == LocalTime.class) return LocalTime.of(5, 6, 7);
        if (raw == byte[].class) return new byte[]{1, 2, 3};
        if (raw.isEnum()) return raw.getEnumConstants()[raw.getEnumConstants().length - 1];
        if (raw == Object.class) return name + "-object";
        if (List.class.isAssignableFrom(raw) || raw == java.util.Collection.class) {
            List list = new ArrayList();
            Object element = elementOf(generic, 0, name, depth);
            if (element != null) list.add(element);
            return list;
        }
        if (Set.class.isAssignableFrom(raw)) {
            Set set = new HashSet();
            Object element = elementOf(generic, 0, name, depth);
            if (element != null) set.add(element);
            return set;
        }
        if (Map.class.isAssignableFrom(raw)) {
            Map map = new LinkedHashMap();
            Object key = elementOf(generic, 0, name, depth);
            Object val = elementOf(generic, 1, name, depth);
            if (key != null) map.put(key, val);
            return map;
        }
        if (depth > 3) return null;
        try {
            var ctor = raw.getDeclaredConstructor();
            ctor.setAccessible(true);
            Object bean = ctor.newInstance();
            for (Class<?> c = raw; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
                    f.setAccessible(true);
                    f.set(bean, value(f.getType(), f.getGenericType(), f.getName(), depth + 1));
                }
            }
            return bean;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot populate " + raw.getName(), e);
        }
    }

    private static Object elementOf(Type generic, int index, String name, int depth) {
        if (generic instanceof ParameterizedType pt && pt.getActualTypeArguments().length > index) {
            Type arg = pt.getActualTypeArguments()[index];
            if (arg instanceof Class<?> c) return value(c, c, name, depth + 1);
            if (arg instanceof ParameterizedType p && p.getRawType() instanceof Class<?> c) return value(c, p, name, depth + 1);
        }
        return name + "-element";
    }
}
