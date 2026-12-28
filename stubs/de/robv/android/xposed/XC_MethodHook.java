package de.robv.android.xposed;
public abstract class XC_MethodHook {
    public static final class MethodHookParam { public Object thisObject; }
    protected void afterHookedMethod(MethodHookParam p) throws Throwable {}
    public class Unhook {}
}
