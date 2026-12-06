package com.blackbox.mirror;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.lang.reflect.Method;

/**
 * Strictly public-API-compliant reflection helper for checking optional documented Android SDK
 * methods across API 24–37 without accessing hidden non-SDK interfaces or bypassing security rules.
 */
public final class SafeReflectionMirror {

    private SafeReflectionMirror() {}

    public static boolean hasPublicMethod(
            @NonNull Class<?> targetClass,
            @NonNull String methodName,
            @NonNull Class<?>... parameterTypes
    ) {
        try {
            Method method = targetClass.getMethod(methodName, parameterTypes);
            return method != null;
        } catch (NoSuchMethodException | SecurityException e) {
            return false;
        }
    }

    @Nullable
    public static Object invokePublicStaticMethod(
            @NonNull Class<?> targetClass,
            @NonNull String methodName,
            @NonNull Class<?>[] parameterTypes,
            @NonNull Object... args
    ) {
        try {
            Method method = targetClass.getMethod(methodName, parameterTypes);
            return method.invoke(null, args);
        } catch (Exception e) {
            return null;
        }
    }
}
