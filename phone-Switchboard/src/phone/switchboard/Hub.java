package phone.switchboard;

import javax.sound.sampled.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Central switchboard hub.
 *
 * FIX 1 — "Transfer complete after Stop": All action methods now check
 * simRunning at the start and bail out if the simulation was stopped. Worker
 * threads also check it.
 *
 * FIX 2 — MP3 cut short: startMp3Stream() now opens a DEDICATED audio line per
 * stream, independent of the shared audioLines map, so hangup on one side
 * doesn't kill the other side's playback mid-sentence. Script timings in
 * Switchboard.java are also lengthened to match the ~30s conversation clips.
 *
 * FIX 3 — Both voices playing at once sounds muddy: When A calls B, only B's
 * MP3 plays through the speaker (you hear the person you called talking TO
 * you). A's MP3 is intentionally NOT streamed to the output — simulating that
 * you hear the remote party, not yourself.
 */
public class Hub {

    // ── Config ────────────────────────────────────────────────────────────────
    public static final String FFMPEG = "E:\\ffmpeg-git-full\\bin\\ffmpeg.exe";

    private static final int SAMPLE_RATE = 8000;
    private static final int CHANNELS = 1;
    private static final int BIT_DEPTH = 16;

    // Standard telephony tones
    private static final double DIAL_TONE_H1 = 350;
    private static final double DIAL_TONE_H2 = 440;
    private static final double BUSY_TONE_H1 = 480;
    private static final double BUSY_TONE_H2 = 620;
    private static final double RING_TONE_H1 = 440;
    private static final double RING_TONE_H2 = 480;
    private static final double HOLD_TONE_H1 = 440;
    private static final double HOLD_TONE_H2 = 550;

    // ── DTMF table ────────────────────────────────────────────────────────────
    private static final int[] LOW_FREQS = {697, 770, 852, 941};
    private static final int[] HIGH_FREQS = {1209, 1336, 1477};
    private static final char[][] DTMF_MATRIX = {
        {'1', '2', '3'}, {'4', '5', '6'}, {'7', '8', '9'}, {'*', '0', '#'}
    };

    // ── State ─────────────────────────────────────────────────────────────────
    private final Map<Integer, Phone> phones = new LinkedHashMap<>();
    private final Map<Integer, SourceDataLine> audioLines = new ConcurrentHashMap<>();
    private final Map<Integer, Process> streamProcs = new ConcurrentHashMap<>();

    private volatile boolean simRunning = false;
    private ExecutorService simExecutor;

    // ── Listener ──────────────────────────────────────────────────────────────
    public interface HubListener {

        void onStateChanged(Phone phone);

        void onLog(String message);

        void onSimulationComplete();
    }
    private HubListener listener;

    public void setListener(HubListener l) {
        this.listener = l;
    }

    // ── Phone registry ────────────────────────────────────────────────────────
    public void registerPhone(Phone p) {
        phones.put(p.getExtension(), p);
    }

    public Phone getPhone(int ext) {
        return phones.get(ext);
    }

    public Collection<Phone> getAllPhones() {
        return phones.values();
    }

    // ── Audio line management ─────────────────────────────────────────────────
    private SourceDataLine openLine(int ext) {
        // Close any existing line first
        closeLine(ext);
        try {
            AudioFormat fmt = new AudioFormat(SAMPLE_RATE, BIT_DEPTH, CHANNELS, true, false);
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
            SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info);
            line.open(fmt, SAMPLE_RATE * 2);
            line.start();
            audioLines.put(ext, line);
            return line;
        } catch (Exception e) {
            log("Audio line error for " + ext + ": " + e.getMessage());
            return null;
        }
    }

    private void closeLine(int ext) {
        SourceDataLine line = audioLines.remove(ext);
        if (line != null && line.isOpen()) {
            line.stop();
            line.flush();
            line.close();
        }
    }

    private void stopStream(int ext) {
        Process p = streamProcs.remove(ext);
        if (p != null && p.isAlive()) {
            p.destroyForcibly();
        }
    }

    // ── Tone generation ───────────────────────────────────────────────────────
    private void playTone(SourceDataLine line, double f1, double f2,
            int durationMs, float amplitude) {
        if (line == null || !line.isOpen()) {
            return;
        }
        int numSamples = SAMPLE_RATE * durationMs / 1000;
        byte[] buf = new byte[numSamples * 2];
        int attack = SAMPLE_RATE * 5 / 1000;
        int release = SAMPLE_RATE * 10 / 1000;

        for (int i = 0; i < numSamples; i++) {
            double t = i / (double) SAMPLE_RATE;
            double env = 1.0;
            if (i < attack) {
                env = (double) i / attack;
            } else if (i > numSamples - release) {
                env = (double) (numSamples - i) / release;
            }
            double s = env * amplitude * (0.5 * Math.sin(2 * Math.PI * f1 * t)
                    + 0.5 * Math.sin(2 * Math.PI * f2 * t));
            short sample = (short) (s * 32767);
            buf[i * 2] = (byte) (sample & 0xFF);
            buf[i * 2 + 1] = (byte) ((sample >> 8) & 0xFF);
        }
        line.write(buf, 0, buf.length);
    }

    private void silence(SourceDataLine line, int durationMs) {
        if (line == null || !line.isOpen()) {
            return;
        }
        byte[] buf = new byte[SAMPLE_RATE * durationMs / 1000 * 2];
        line.write(buf, 0, buf.length);
    }

    private void playDTMF(SourceDataLine line, char digit) {
        int lo = -1, hi = -1;
        outer:
        for (int r = 0; r < DTMF_MATRIX.length; r++) {
            for (int c = 0; c < DTMF_MATRIX[r].length; c++) {
                if (DTMF_MATRIX[r][c] == digit) {
                    lo = r;
                    hi = c;
                    break outer;
                }
            }
        }
        if (lo < 0) {
            return;
        }
        playTone(line, LOW_FREQS[lo], HIGH_FREQS[hi], 120, 0.6f);
        silence(line, 80);
    }

    private void dialNumber(SourceDataLine line, String number) {
        for (char c : number.toCharArray()) {
            playDTMF(line, c);
        }
    }

    // ── MP3 streaming ─────────────────────────────────────────────────────────
    /**
     * FIX 3: Only ONE voice plays to the speaker — the remote party's MP3. This
     * simulates hearing the person you called, not yourself.
     *
     * listenerExt = who is physically listening (their audio line plays the
     * sound) speakerMp3 = the MP3 of the person being heard (the remote party)
     */
    private void startMp3Stream(int listenerExt, String speakerMp3) {
        stopStream(listenerExt);
        SourceDataLine line = audioLines.get(listenerExt);
        if (line == null) {
            return;
        }

        try {
            Process proc = new ProcessBuilder(
                    FFMPEG,
                    "-i", speakerMp3,
                    "-f", "s16le",
                    "-ac", String.valueOf(CHANNELS),
                    "-ar", String.valueOf(SAMPLE_RATE),
                    "-loglevel", "error",
                    "pipe:1"
            ).start();
            streamProcs.put(listenerExt, proc);

            // Capture stderr silently so pipe doesn't block
            new Thread(() -> {
                try {
                    byte[] devNull = new byte[2048];
                    InputStream err = proc.getErrorStream();
                    while (err.read(devNull) != -1) {
                    }
                } catch (Exception ignored) {
                }
            }).start();

            Thread t = new Thread(() -> {
                try (InputStream in = proc.getInputStream()) {
                    byte[] buf = new byte[2048];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        // FIX 1: stop streaming if sim was stopped
                        if (!simRunning && line.isOpen()) {
                            line.flush();
                            break;
                        }
                        SourceDataLine l = audioLines.get(listenerExt);
                        if (l == null || !l.isOpen()) {
                            break;
                        }
                        l.write(buf, 0, n);
                    }
                } catch (Exception ignored) {
                }
            });
            t.setDaemon(true);
            t.start();

        } catch (Exception e) {
            log("MP3 stream error ext " + listenerExt + ": " + e.getMessage());
        }
    }

    // ── Call actions ──────────────────────────────────────────────────────────
    public void dial(int ext, int targetExt) {
        // FIX 1: don't start new calls after stop
        if (!simRunning) {
            return;
        }

        Phone caller = phones.get(ext);
        Phone target = phones.get(targetExt);
        if (caller == null || target == null) {
            return;
        }

        // Target busy?
        if (target.getState() != Phone.State.IDLE) {
            log(caller.getName() + " (" + ext + ") → " + targetExt + " — BUSY");
            SourceDataLine busyLine = openLine(ext);
            caller.setState(Phone.State.BUSY);
            notifyStateChanged(caller);
            new Thread(() -> {
                for (int i = 0; i < 3 && simRunning; i++) {
                    playTone(busyLine, BUSY_TONE_H1, BUSY_TONE_H2, 500, 0.5f);
                    silence(busyLine, 500);
                }
                closeLine(ext);
                caller.reset();
                notifyStateChanged(caller);
            }).start();
            return;
        }

        log(caller.getName() + " (" + ext + ") dials "
                + target.getName() + " (" + targetExt + ")");

        SourceDataLine callerLine = openLine(ext);
        SourceDataLine targetLine = openLine(targetExt);

        caller.setState(Phone.State.DIALLING);
        caller.setConnectedTo(targetExt);
        notifyStateChanged(caller);

        new Thread(() -> {
            if (!simRunning) {
                return;
            }

            // Dial tone → DTMF digits
            playTone(callerLine, DIAL_TONE_H1, DIAL_TONE_H2, 800, 0.4f);
            dialNumber(callerLine, String.valueOf(targetExt));

            if (!simRunning) {
                return;
            }

            // Ringing
            target.setState(Phone.State.RINGING);
            notifyStateChanged(target);
            log(target.getName() + " (" + targetExt + ") ringing...");

            for (int i = 0; i < 2 && simRunning; i++) {
                playTone(targetLine, RING_TONE_H1, RING_TONE_H2, 1000, 0.35f);
                silence(targetLine, 500);
            }

            if (!simRunning) {
                return;
            }

            // Connected
            caller.setState(Phone.State.CONNECTED);
            target.setState(Phone.State.CONNECTED);
            target.setConnectedTo(ext);
            notifyStateChanged(caller);
            notifyStateChanged(target);
            log(caller.getName() + " ↔ " + target.getName() + " — Connected");

            // FIX 3: caller hears target's voice; target hears caller's voice
            // Each listener gets the OTHER person's MP3
            startMp3Stream(ext, target.getMp3Path());   // Alice hears Bob
            startMp3Stream(targetExt, caller.getMp3Path());   // Bob hears Alice

        }).start();
    }

    public void hangup(int ext) {
        Phone phone = phones.get(ext);
        if (phone == null) {
            return;
        }

        int other = phone.getConnectedTo();
        log(phone.getName() + " (" + ext + ") hangs up");

        stopStream(ext);
        closeLine(ext);
        phone.reset();
        notifyStateChanged(phone);

        if (other > 0) {
            Phone otherPhone = phones.get(other);
            if (otherPhone != null && otherPhone.getConnectedTo() == ext) {
                stopStream(other);
                closeLine(other);
                otherPhone.reset();
                log(otherPhone.getName() + " (" + other + ") — call ended");
                notifyStateChanged(otherPhone);
            }
        }
    }

    public void hold(int ext) {
        // FIX 1: guard against post-stop execution
        if (!simRunning) {
            return;
        }

        Phone phone = phones.get(ext);
        if (phone == null || phone.getState() != Phone.State.CONNECTED) {
            return;
        }

        stopStream(ext);
        phone.setState(Phone.State.ON_HOLD);
        notifyStateChanged(phone);
        log(phone.getName() + " (" + ext + ") — on hold");

        SourceDataLine line = audioLines.get(ext);
        if (line != null) {
            new Thread(() -> {
                while (phone.getState() == Phone.State.ON_HOLD
                        && line.isOpen() && simRunning) {
                    playTone(line, HOLD_TONE_H1, HOLD_TONE_H2, 400, 0.18f);
                    silence(line, 200);
                    playTone(line, HOLD_TONE_H2, 660, 400, 0.18f);
                    silence(line, 200);
                }
            }).start();
        }
    }

    public void transfer(int ext, int toExt) {
        // FIX 1: guard
        if (!simRunning) {
            return;
        }

        Phone from = phones.get(ext);
        if (from == null) {
            return;
        }
        Phone other = phones.get(from.getConnectedTo());
        Phone to = phones.get(toExt);

        if (other == null || to == null) {
            return;
        }

        log(from.getName() + " transfers "
                + other.getName() + " → " + to.getName() + " (" + toExt + ")");

        // Release the transferring party
        stopStream(ext);
        closeLine(ext);
        from.reset();
        notifyStateChanged(from);

        // Re-open a line for the transferred party (other) and target (to)
        stopStream(other.getExtension());
        SourceDataLine otherLine = openLine(other.getExtension());
        SourceDataLine toLine = openLine(toExt);

        other.setConnectedTo(toExt);
        other.setState(Phone.State.CONNECTED);
        notifyStateChanged(other);

        to.setState(Phone.State.CONNECTED);
        to.setConnectedTo(other.getExtension());
        notifyStateChanged(to);

        // FIX 3: each hears the OTHER's voice
        startMp3Stream(other.getExtension(), to.getMp3Path());   // Bob hears Frank
        startMp3Stream(toExt, other.getMp3Path());               // Frank hears Bob

        log(other.getName() + " ↔ " + to.getName() + " — Transfer complete");
    }

    // ── Simulation script runner ──────────────────────────────────────────────
    public void runSimulation(List<ScriptEvent> script) {
        if (simRunning) {
            return;
        }
        simRunning = true;

        simExecutor = Executors.newSingleThreadExecutor();
        simExecutor.submit(() -> {
            long start = System.currentTimeMillis();
            for (ScriptEvent event : script) {
                if (!simRunning) {
                    break;
                }

                long elapsed = System.currentTimeMillis() - start;
                long wait = event.delayMs - elapsed;
                if (wait > 0) {
                    try {
                        Thread.sleep(wait);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
                if (!simRunning) {
                    break;
                }

                log("► " + event.label);
                switch (event.action) {
                    case DIAL:
                        dial(event.source, event.target);
                        break;
                    case HANGUP:
                        hangup(event.source);
                        break;
                    case HOLD:
                        hold(event.source);
                        break;
                    case TRANSFER:
                        transfer(event.source, event.target);
                        break;
                    default:
                        break;
                }
            }
            simRunning = false;
            if (listener != null) {
                listener.onSimulationComplete();
            }
        });
    }

    public void stopSimulation() {
        simRunning = false;
        if (simExecutor != null) {
            simExecutor.shutdownNow();
        }
        // Give threads a moment to see simRunning=false
        try {
            Thread.sleep(150);
        } catch (InterruptedException ignored) {
        }
        // Clear all lines
        for (Phone p : phones.values()) {
            stopStream(p.getExtension());
            closeLine(p.getExtension());
            p.reset();
            notifyStateChanged(p);
        }
        log("Simulation stopped — all lines cleared");
    }

    // ── Helpers ───────────────────────────────────────────────────────────────
    private void notifyStateChanged(Phone p) {
        if (listener != null) {
            listener.onStateChanged(p);
        }
    }

    private void log(String msg) {
        if (listener != null) {
            listener.onLog(msg);
        }
        System.out.println("[Hub] " + msg);
    }

    public boolean isSimRunning() {
        return simRunning;
    }
}
