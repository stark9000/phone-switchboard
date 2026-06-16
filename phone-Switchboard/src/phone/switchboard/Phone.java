package phone.switchboard;

/**
 * Represents a single phone extension on the switchboard.
 * Holds state only — audio and routing handled by Hub.
 */
public class Phone {

    public enum State {
        IDLE, DIALLING, RINGING, CONNECTED, ON_HOLD, BUSY
    }

    // Extension number e.g. 101–106
    private final int extension;

    // Display name e.g. "Alice", "Bob"
    private final String name;

    // Absolute path to this phone's MP3 voice file
    private final String mp3Path;

    // Current call state
    private volatile State state = State.IDLE;

    // The extension this phone is currently connected to (or -1)
    private volatile int connectedTo = -1;

    public Phone(int extension, String name, String mp3Path) {
        this.extension = extension;
        this.name      = name;
        this.mp3Path   = mp3Path;
    }

    // ── Getters ───────────────────────────────────────────────────────────────

    public int    getExtension()  { return extension; }
    public String getName()       { return name; }
    public String getMp3Path()    { return mp3Path; }
    public State  getState()      { return state; }
    public int    getConnectedTo(){ return connectedTo; }

    // ── State mutators ────────────────────────────────────────────────────────

    public void setState(State state)        { this.state = state; }
    public void setConnectedTo(int ext)      { this.connectedTo = ext; }

    public void reset() {
        this.state       = State.IDLE;
        this.connectedTo = -1;
    }

    @Override
    public String toString() {
        return "[" + extension + " " + name + " " + state + "]";
    }
}
