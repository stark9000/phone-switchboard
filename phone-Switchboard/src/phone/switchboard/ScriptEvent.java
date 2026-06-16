package phone.switchboard;

/**
 * One event in the simulation script timeline.
 */
public class ScriptEvent {

    public enum Action {
        DIAL,        // source dials target extension
        HANGUP,      // source hangs up
        HOLD,        // source puts current call on hold
        TRANSFER,    // source transfers their call to target
        CONFERENCE   // merge source + target into a 3-way with existing call
    }

    public final long   delayMs;   // ms after simulation start
    public final int    source;    // extension initiating the action
    public final int    target;    // extension being targeted (-1 if not applicable)
    public final Action action;
    public final String label;     // human-readable description for the event log

    public ScriptEvent(long delayMs, int source, int target, Action action, String label) {
        this.delayMs = delayMs;
        this.source  = source;
        this.target  = target;
        this.action  = action;
        this.label   = label;
    }

    /** Convenience factory — no target needed (e.g. HANGUP) */
    public static ScriptEvent make(long delayMs, int source, Action action, String label) {
        return new ScriptEvent(delayMs, source, -1, action, label);
    }

    public static ScriptEvent make(long delayMs, int source, int target, Action action, String label) {
        return new ScriptEvent(delayMs, source, target, action, label);
    }
}
