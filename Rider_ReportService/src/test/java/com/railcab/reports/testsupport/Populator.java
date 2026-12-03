package com.railcab.reports.testsupport;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Test helper that fills every non-static field of a bean with a deterministic, non-null value so mapper round-trips
 * (domain to entity and back) can assert that no field is dropped.
 */
public final class Populator {

    public static final Instant FIXED_INSTANT = Instant.parse("2026-01-15T10:15:30Z");

    private Populator() {
    }

    /** Creates an instance through its no-arg constructor and fills its fields. */
    public static <T> T populated(Class<T> type) {
        try {
            var ctor = type.getDeclaredConstructor();
            ctor.setAccessible(true);
            T bean = ctor.newInstance();
            fill(bean);
            return bean;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot populate " + type, e);
        }
    }

    /** Fills every field of the bean (declared on the class and its superclasses) that has a supported type. */
    public static void fill(Object bean) {
        for (Class<?> c = bean.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())
                        || "ownerTenantId".equals(f.getName())) {
                    continue;
                }
                Object v = valueFor(f.getType(), f.getName(), f.getGenericType());
                if (v == null) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    f.set(bean, v);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
    }

    private static boolean elementIsString(java.lang.reflect.Type generic) {
        return generic instanceof java.lang.reflect.ParameterizedType p && p.getActualTypeArguments().length == 1
                && p.getActualTypeArguments()[0] == String.class;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object valueFor(Class<?> t, String name, java.lang.reflect.Type generic) {
        if (t == String.class) {
            return name + "-v";
        }
        if (t == Boolean.class || t == boolean.class) {
            return Boolean.TRUE;
        }
        if (t == Integer.class || t == int.class) {
            return 3;
        }
        if (t == Long.class || t == long.class) {
            return 4L;
        }
        if (t == Double.class || t == double.class) {
            return 1.5d;
        }
        if (t == BigDecimal.class) {
            return new BigDecimal("2.50");
        }
        if (t == Instant.class) {
            return FIXED_INSTANT;
        }
        if (t == LocalDate.class) {
            return LocalDate.of(2026, 1, 15);
        }
        if (t == LocalDateTime.class) {
            return LocalDateTime.of(2026, 1, 15, 10, 15, 30);
        }
        if (t == Date.class) {
            return Date.from(FIXED_INSTANT);
        }
        if (t == List.class) {
            return elementIsString(generic) ? new ArrayList<>(List.of("a")) : null;
        }
        if (t == Map.class) {
            if (!(generic instanceof java.lang.reflect.ParameterizedType)) {
                return null;
            }
            Map m = new HashMap();
            m.put("k", "v");
            return m;
        }
        if (t.isEnum()) {
            Object[] constants = t.getEnumConstants();
            return constants.length > 0 ? constants[0] : null;
        }
        return null;
    }
}
