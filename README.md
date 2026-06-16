# ☎ phone-Switchboard

> A Java Swing desktop simulation of a classic DTMF telephone switchboard — complete with real telephony tones, MP3 voice playback, scripted call sequences, and a live dashboard UI.

---

## ✨ Features

- **6-Extension Switchboard** — extensions 101–106 (Alice, Bob, Carol, Dave, Eve, Frank), each with its own call state panel
- **Realistic Telephony Tones** — dial tone (350 + 440 Hz), ring tone (440 + 480 Hz), busy tone (480 + 620 Hz), and hold tone (440 + 550 Hz), all generated in real time via `javax.sound.sampled`
- **DTMF Tone Generation** — full 4×3 keypad matrix (697/770/852/941 Hz × 1209/1336/1477 Hz)
- **MP3 Voice Simulation** — each extension plays its own MP3 file through a dedicated audio line; when A calls B, you hear B's voice (the remote party), just like a real call
- **Call Operations** — `DIAL`, `HANGUP`, `HOLD`, `TRANSFER`, and `CONFERENCE` (3-way merge)
- **Scripted Simulation** — a timeline of `ScriptEvent` objects drives a fully automated call scenario at the click of a button
- **Live Dashboard** — colour-coded phone cards update in real time (IDLE → DIALLING → RINGING → CONNECTED → ON_HOLD → BUSY)
- **Event Log** — scrolling timestamped log panel shows every action as it happens

---

## 🗂 Project Structure

```
phone-Switchboard/
├── src/
│   └── phone/switchboard/
│       ├── PhoneSwitchboard.java   # Entry point (main)
│       ├── Switchboard.java        # Swing dashboard UI + simulation runner
│       ├── Hub.java                # Core call-routing engine + audio engine
│       ├── Phone.java              # Phone extension model (state holder)
│       └── ScriptEvent.java        # Simulation script event (action + timing)
├── mp3/
│   ├── phone101.mp3                # Alice's voice clip
│   ├── phone102.mp3                # Bob's voice clip
│   ├── phone103.mp3                # Carol's voice clip
│   ├── phone104.mp3                # Dave's voice clip
│   ├── phone105.mp3                # Eve's voice clip
│   └── phone106.mp3                # Frank's voice clip
├── build.xml                       # Apache Ant build file
└── nbproject/                      # NetBeans project metadata
```

---

## 🚀 Getting Started

### Prerequisites

| Tool | Version |
|------|---------|
| Java JDK | 8 or later |
| FFmpeg | Any recent build (used for MP3 decoding) |
| Apache Ant *(optional)* | For command-line builds |
| NetBeans IDE *(optional)* | Project files included |

### FFmpeg Setup

`Hub.java` uses FFmpeg to decode MP3 files into a raw PCM stream. Update the path at the top of `Hub.java` to match your FFmpeg installation:

```java
public static final String FFMPEG = "C:\\path\\to\\ffmpeg.exe";
// or on Linux/macOS:
public static final String FFMPEG = "/usr/bin/ffmpeg";
```

### Build & Run

**With NetBeans:**
Open the project folder and click **Run**.

**With Ant:**
```bash
ant clean build run
```

**With javac directly:**
```bash
javac -d build/classes src/phone/switchboard/*.java
java -cp build/classes phone.switchboard.PhoneSwitchboard
```

---

## 🖥 The Dashboard

The Swing UI is divided into three regions:

```
┌─────────────────────────────────────────────────────────┐
│  ☎  DTMF Switchboard                         HH:MM:SS  │  ← Header
├──────────┬──────────┬──────────┬──────────┬─────────────┤
│ 101      │ 102      │ 103      │ 104      │ 105  │ 106  │  ← Phone cards
│ Alice    │ Bob      │ Carol    │ Dave     │ Eve  │Frank │
│ ● IDLE   │ ● RINGING│ ● CONN.. │ ● IDLE   │ ...  │ ... │
├──────────┴──────────┴──────────┴──────────┴─────────────┤
│ Event log                              [▶ Run Simulation]│  ← Footer
│ 00:01  101→102  DIAL                                     │
│ 00:03  102 answered                                      │
└─────────────────────────────────────────────────────────┘
```

**Phone card colours:**

| Colour | State |
|--------|-------|
| 🟢 Green | `CONNECTED` |
| 🟡 Amber | `RINGING` or `DIALLING` |
| 🔵 Blue | `ON_HOLD` |
| 🔴 Red | `BUSY` |
| ⚪ Grey | `IDLE` |

---

## 📜 How the Simulation Works

Clicking **▶ Run Simulation** replays a scripted sequence of `ScriptEvent` objects defined in `Switchboard.java`. Each event fires at a precise millisecond offset:

```java
// Example events
ScriptEvent.make(0,    101, 102, Action.DIAL,      "Alice dials Bob"),
ScriptEvent.make(2000, 102, 101, Action.DIAL,      "Bob answers"),
ScriptEvent.make(8000, 101,      Action.HOLD,      "Alice puts Bob on hold"),
ScriptEvent.make(10000,101, 103, Action.DIAL,      "Alice dials Carol"),
ScriptEvent.make(18000,101, 102, Action.TRANSFER,  "Alice transfers Bob to Carol"),
ScriptEvent.make(25000,102,      Action.HANGUP,    "Bob hangs up"),
```

The `Hub` processes each event, updates phone states, triggers the correct tone or MP3 stream, and fires listener callbacks to refresh the UI.

---

## 🏗 Architecture

```
Switchboard (UI)
     │  registers HubListener
     ▼
   Hub (engine)
     ├── Phone registry  (extension → Phone)
     ├── Audio line map  (extension → SourceDataLine)
     ├── Stream proc map (extension → FFmpeg Process)
     └── SimExecutor     (ScheduledExecutorService)
          │ fires ScriptEvents on schedule
          ▼
       Phone (state)
         IDLE → DIALLING → RINGING → CONNECTED → ON_HOLD → BUSY
```

Key design decisions:
- **Dedicated audio line per stream** — hangup on one side never cuts off the other party's voice mid-sentence
- **Only the remote party's MP3 plays** — you hear the person you called, not yourself, matching real telephony behaviour
- **`simRunning` guard** — all action methods bail out immediately if the simulation has been stopped, preventing ghost events after a manual stop

---

## 🛠 Extending the Project

**Add more extensions** — register extra `Phone` objects in `setupPhones()` and add matching MP3 files.

**Write a new script** — add `ScriptEvent` entries to the list in `Switchboard.java`; the `Hub` handles the rest.

**Replace FFmpeg with JavaFX Media** — swap `startMp3Stream()` in `Hub.java` for a `javafx.scene.media.MediaPlayer` if you'd rather avoid an external binary.

**Add a real keypad** — wire DTMF tone generation (already in `Hub`) to on-screen buttons so users can dial manually.

---

## 📄 License

This project is released for educational and personal use. See `manifest.mf` for package metadata.

---

<p align="center">Built with Java Swing · Apache Ant · FFmpeg</p>
