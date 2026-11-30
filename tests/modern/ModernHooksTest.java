package io.github.zerohomers0.onesteplite;

import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Executable;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class ModernHooksTest {
    private XposedInterface.Hooker hook;
    private boolean unhooked;
    private int calls;
    private final Fixture fixture = new Fixture();

    @Before
    public void prepare() {
        ModernHooks.attach(proxy(XposedInterface.class, (receiver, method, args) -> switch (method.getName()) {
            case "hook" -> builder();
            case "getInvoker" -> invoker((Method) args[0]);
            case "log" -> null;
            default -> throw new AssertionError(method);
        }));
    }

    @Test
    public void appliesArgumentsAndAfterResult() throws Throwable {
        HookCallback.Unhook handle = register(new HookCallback() {
            @Override protected void beforeHookedMethod(MethodHookParam call) {
                call.args[0] = 7;
                call.setObjectExtra("before", true);
            }

            @Override protected void afterHookedMethod(MethodHookParam call) {
                assertEquals(true, call.getObjectExtra("before"));
                call.setResult((Integer) call.getResult() + 1);
            }
        });
        assertEquals(15, dispatch(3));
        assertEquals(1, calls);
        handle.unhook();
        assertTrue(unhooked);
    }

    @Test
    public void skipsOriginalOnEarlyResultAndStillRunsAfter() throws Throwable {
        register(new HookCallback() {
            @Override protected void beforeHookedMethod(MethodHookParam call) { call.setResult(10); }
            @Override protected void afterHookedMethod(MethodHookParam call) {
                call.setResult((Integer) call.getResult() + 1);
            }
        });
        assertEquals(11, dispatch(3));
        assertEquals(0, calls);
    }

    @Test
    public void keepsOriginalFailureWhenAfterCallbackThrows() throws Throwable {
        register(new HookCallback() {
            @Override protected void afterHookedMethod(MethodHookParam call) {
                assertTrue(call.hasThrowable());
                call.setResult(1);
                throw new IllegalStateException("broken observer");
            }
        });
        try {
            dispatch(-1);
            fail("Original exception must propagate");
        } catch (IllegalArgumentException expected) {
            assertEquals("invalid value", expected.getMessage());
        }
        assertEquals(1, calls);
    }

    @Test
    public void invokesOriginalWithoutEnteringInterceptor() throws Throwable {
        register(new HookCallback() {
            @Override protected void beforeHookedMethod(MethodHookParam call) { call.setResult(80); }
        });
        assertEquals(14, ModernHooks.invokeOriginalMethod(target(), fixture, new Object[]{7}));
        assertEquals(80, dispatch(7));
        assertEquals(0, calls);
    }

    @Test
    public void resolvesPrivateFieldsAndPrimitiveOverloads() {
        HostReflection.setIntField(fixture, "offset", 5);
        assertEquals(5, HostReflection.getIntField(fixture, "offset"));
        assertEquals(12, HostReflection.callMethod(fixture, "add", 7));
        assertEquals(7L, HostReflection.callMethod(fixture, "widen", 7));
        assertEquals("inherited", HostReflection.callMethod(fixture, "inherited", (Object) null));
    }

    private HookCallback.Unhook register(HookCallback callback) throws NoSuchMethodException {
        return ModernHooks.hookMethod(target(), callback);
    }

    private Object dispatch(int value) throws Throwable {
        return hook.intercept(new XposedInterface.Chain() {
            @Override public Executable getExecutable() { return target(); }
            @Override public Object getThisObject() { return fixture; }
            @Override public List<Object> getArgs() { return List.of(value); }
            @Override public Object getArg(int index) { return getArgs().get(index); }
            @Override public Object proceed() { return proceed(new Object[]{value}); }
            @Override public Object proceed(Object[] args) { return proceedWith(fixture, args); }
            @Override public Object proceedWith(Object receiver) { return proceedWith(receiver, new Object[]{value}); }
            @Override public Object proceedWith(Object receiver, Object[] args) {
                calls++;
                return ((Fixture) receiver).compute((Integer) args[0]);
            }
        });
    }

    private XposedInterface.HookBuilder builder() {
        return proxy(XposedInterface.HookBuilder.class, (receiver, method, args) -> switch (method.getName()) {
            case "setPriority", "setExceptionMode" -> receiver;
            case "intercept" -> {
                hook = (XposedInterface.Hooker) args[0];
                yield proxy(XposedInterface.HookHandle.class, (handle, operation, parameters) -> {
                    assertEquals("unhook", operation.getName());
                    unhooked = true;
                    return null;
                });
            }
            default -> throw new AssertionError(method);
        });
    }

    private XposedInterface.Invoker<?, Method> invoker(Method target) {
        target.setAccessible(true);
        return proxy(XposedInterface.Invoker.class, (receiver, method, args) -> switch (method.getName()) {
            case "setType" -> {
                assertEquals(XposedInterface.Invoker.Type.ORIGIN, args[0]);
                yield receiver;
            }
            case "invoke" -> target.invoke(args[0], (Object[]) args[1]);
            default -> throw new AssertionError(method);
        });
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static Method target() {
        try { return Fixture.class.getDeclaredMethod("compute", int.class); }
        catch (NoSuchMethodException error) { throw new AssertionError(error); }
    }

    static class Parent {
        String inherited(String value) { return "inherited"; }
    }

    static final class Fixture extends Parent {
        private int offset;
        int compute(int value) {
            if (value < 0) throw new IllegalArgumentException("invalid value");
            return value * 2;
        }
        private int add(int value) { return offset + value; }
        private Object add(Object value) { return value; }
        private long widen(long value) { return value; }
    }
}
