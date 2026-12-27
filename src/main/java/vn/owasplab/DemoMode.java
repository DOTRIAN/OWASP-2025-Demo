package vn.owasplab;
/** Lab only. For each group: comment the false declaration and uncomment true. Restart. */
public final class DemoMode {
    private DemoMode() {}
    public static final boolean A01 = pick(false); // V0
    // public static final boolean A01 = pick(true); // V1

    public static final boolean A04 = pick(false); // V0
    // public static final boolean A04 = pick(true); // V1

    public static final boolean A05 = pick(false); // V0
    // public static final boolean A05 = pick(true); // V1

    public static final boolean A07 = pick(false); // V0
    // public static final boolean A07 = pick(true); // V1

    public static final boolean A10 = pick(false); // V0
    // public static final boolean A10 = pick(true); // V1

    // Prevent javac from inlining compile-time constants into LabController.
    private static boolean pick(boolean fixed) { return fixed; }

    public static String version(boolean fixed) { return fixed ? "V1" : "V0"; }
}
