package io.github.zerohomers0.onesteplite;

import android.util.Log;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Set;

final class ModernHooks {
    private static volatile XposedInterface framework;

    private ModernHooks() {}

    static void attach(XposedInterface api) { framework = api; }

    static HookCallback.Unhook hookMethod(Member member, HookCallback callback) {
        if (!(member instanceof Executable target)) throw new IllegalArgumentException("Expected a method or constructor");
        var handle = framework.hook(target).setPriority(callback.priority)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept(chain -> intercept(chain, callback));
        return handle::unhook;
    }

    static Set<HookCallback.Unhook> hookAllMethods(Class<?> owner, String name, HookCallback callback) {
        Set<HookCallback.Unhook> handles = new LinkedHashSet<>();
        try {
            for (Method method : owner.getDeclaredMethods()) {
                if (method.getName().equals(name)) handles.add(hookMethod(method, callback));
            }
            return handles;
        } catch (RuntimeException | Error failure) {
            rollback(handles);
            throw failure;
        }
    }

    static Set<HookCallback.Unhook> hookAllConstructors(Class<?> owner, HookCallback callback) {
        Set<HookCallback.Unhook> handles = new LinkedHashSet<>();
        try {
            for (Constructor<?> constructor : owner.getDeclaredConstructors()) {
                handles.add(hookMethod(constructor, callback));
            }
            return handles;
        } catch (RuntimeException | Error failure) {
            rollback(handles);
            throw failure;
        }
    }

    private static void rollback(Set<HookCallback.Unhook> handles) {
        for (HookCallback.Unhook handle : handles) {
            try { handle.unhook(); } catch (RuntimeException | Error failure) { log(failure); }
        }
    }

    private static Object intercept(XposedInterface.Chain chain, HookCallback callback) throws Throwable {
        HookCallback.MethodHookParam param = new HookCallback.MethodHookParam();
        param.thisObject = chain.getThisObject();
        param.method = chain.getExecutable();
        param.args = chain.getArgs().toArray();
        try {
            callback.beforeHookedMethod(param);
        } catch (Throwable failure) {
            log(failure);
            param.early = false;
            param.complete(null, null);
        }
        if (!param.early) {
            try {
                Object result = param.thisObject == chain.getThisObject()
                        ? chain.proceed(param.args) : chain.proceedWith(param.thisObject, param.args);
                param.complete(result, null);
            } catch (Throwable failure) {
                param.complete(null, failure);
            }
        }
        Object result = param.getResult();
        Throwable originalFailure = param.getThrowable();
        try {
            callback.afterHookedMethod(param);
        } catch (Throwable failure) {
            log(failure);
            param.complete(result, originalFailure);
        }
        if (param.hasThrowable()) throw param.getThrowable();
        return param.getResult();
    }

    static Object invokeOriginalMethod(Member member, Object receiver, Object[] args)
            throws IllegalAccessException, InvocationTargetException {
        Object[] arguments = args == null ? new Object[0] : args;
        if (member instanceof Method method) {
            return framework.getInvoker(method).setType(XposedInterface.Invoker.Type.ORIGIN)
                    .invoke(receiver, arguments);
        }
        if (member instanceof Constructor<?> constructor) {
            return framework.getInvoker(constructor).setType(XposedInterface.Invoker.Type.ORIGIN)
                    .invoke(receiver, arguments);
        }
        throw new IllegalArgumentException("Expected a method or constructor");
    }

    static boolean deoptimizeMethod(Member member) {
        return member instanceof Executable target && framework.deoptimize(target);
    }

    static void log(String message) {
        if (framework != null) framework.log(Log.INFO, "OneStepLite", message);
    }

    static void log(Throwable error) {
        if (framework != null) framework.log(Log.ERROR, "OneStepLite", "Hook callback failed", error);
    }
}
