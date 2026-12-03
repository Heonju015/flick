package dev.bimbimbambam.client;

/** PlayerFreeze: pins other players on your screen where they were when it turned on. Local only. */
public final class PlayerFreezeSettings extends ModuleSettings {
    /** Re-pin each player to its real server position every this many ms; 0 = hold the first pin. */
    public int refreshMs = 2000;
    /** Only freeze while FakeLag is holding packets. */
    public boolean withFakeLag = false;

    @Override
    protected void sanitize() {
        refreshMs = (int) snap(refreshMs, 0, 10000, 500);
    }
}
