package phone.switchboard;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import javax.swing.Timer;

/**
 * Main switchboard dashboard UI. Shows 6 phone extension panels + event log +
 * simulate button.
 *
 * MP3 FILES: Place 6 mp3 files named phone101.mp3 … phone106.mp3 in the same
 * directory as this class (or update MP3_DIR below).
 */
public class Switchboard extends JFrame {

    // ── Config ────────────────────────────────────────────────────────────────
    private static final String MP3_DIR = "mp3/"; // relative to working dir

    private static final String[] NAMES = {"Alice", "Bob", "Carol", "Dave", "Eve", "Frank"};
    private static final int[] EXTS = {101, 102, 103, 104, 105, 106};

    // ── Colors ────────────────────────────────────────────────────────────────
    private static final Color BG = new Color(245, 246, 250);
    private static final Color CARD_BG = Color.WHITE;
    private static final Color CARD_BORDER = new Color(220, 224, 235);
    private static final Color HEADER_BG = new Color(30, 35, 50);
    private static final Color ACCENT = new Color(59, 130, 246);  // blue
    private static final Color GREEN = new Color(34, 197, 94);
    private static final Color AMBER = new Color(245, 158, 11);
    private static final Color RED = new Color(239, 68, 68);
    private static final Color PURPLE = new Color(168, 85, 247);
    private static final Color TEXT_DARK = new Color(30, 35, 50);
    private static final Color TEXT_MID = new Color(100, 110, 135);
    private static final Color TEXT_LIGHT = new Color(160, 170, 190);

    // ── State ─────────────────────────────────────────────────────────────────
    private final Hub hub = new Hub();
    private final Map<Integer, PhoneCard> cards = new LinkedHashMap<>();

    private JTextArea logArea;
    private JButton simButton;
    private JLabel clockLabel;

    // =========================================================================
    public Switchboard() {
        setTitle("DTMF Switchboard");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setBackground(BG);

        setupPhones();
        setupHub();

        JPanel root = new JPanel(new BorderLayout(0, 0));
        root.setBackground(BG);
        root.add(buildHeader(), BorderLayout.NORTH);
        root.add(buildBody(), BorderLayout.CENTER);
        root.add(buildFooter(), BorderLayout.SOUTH);

        setContentPane(root);
        setSize(1100, 720);
        setMinimumSize(new Dimension(900, 620));
        setLocationRelativeTo(null);

        startClock();
        setVisible(true);
    }

    // ── Setup ─────────────────────────────────────────────────────────────────
    private void setupPhones() {
        for (int i = 0; i < EXTS.length; i++) {
            String mp3 = MP3_DIR + "phone" + EXTS[i] + ".mp3";
            hub.registerPhone(new Phone(EXTS[i], NAMES[i], mp3));
        }
    }

    private void setupHub() {
        hub.setListener(new Hub.HubListener() {
            @Override
            public void onStateChanged(Phone phone) {
                SwingUtilities.invokeLater(() -> {
                    PhoneCard card = cards.get(phone.getExtension());
                    if (card != null) {
                        card.refresh(phone);
                    }
                });
            }

            @Override
            public void onLog(String message) {
                SwingUtilities.invokeLater(() -> appendLog(message));
            }

            @Override
            public void onSimulationComplete() {
                SwingUtilities.invokeLater(() -> {
                    simButton.setText("▶  Run Simulation");
                    simButton.setEnabled(true);
                    appendLog("─── Simulation complete ───");
                });
            }
        });
    }

    // ── UI Sections ───────────────────────────────────────────────────────────
    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(HEADER_BG);
        header.setBorder(BorderFactory.createEmptyBorder(14, 24, 14, 24));

        // Left — title
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);

        JLabel icon = new JLabel("☎");
        icon.setFont(new Font("Dialog", Font.PLAIN, 26));
        icon.setForeground(ACCENT);
        icon.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 12));

        JPanel titles = new JPanel(new BorderLayout());
        titles.setOpaque(false);
        JLabel title = new JLabel("DTMF Switchboard");
        title.setFont(new Font("Monospaced", Font.BOLD, 18));
        title.setForeground(Color.WHITE);
        JLabel sub = new JLabel("6-Extension Office PBX Simulator");
        sub.setFont(new Font("Monospaced", Font.PLAIN, 11));
        sub.setForeground(new Color(130, 145, 175));
        titles.add(title, BorderLayout.NORTH);
        titles.add(sub, BorderLayout.SOUTH);

        left.add(icon);
        left.add(titles);
        header.add(left, BorderLayout.WEST);

        // Right — clock + status dot
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        right.setOpaque(false);

        JLabel statusDot = new JLabel("● SYSTEM READY");
        statusDot.setFont(new Font("Monospaced", Font.BOLD, 11));
        statusDot.setForeground(GREEN);

        clockLabel = new JLabel("00:00:00");
        clockLabel.setFont(new Font("Monospaced", Font.PLAIN, 13));
        clockLabel.setForeground(new Color(130, 145, 175));

        right.add(statusDot);
        right.add(clockLabel);
        header.add(right, BorderLayout.EAST);

        return header;
    }

    private JPanel buildBody() {
        JPanel body = new JPanel(new BorderLayout(16, 0));
        body.setBackground(BG);
        body.setBorder(BorderFactory.createEmptyBorder(16, 16, 0, 16));

        // Left — phone grid
        JPanel phoneGrid = new JPanel(new GridLayout(2, 3, 12, 12));
        phoneGrid.setBackground(BG);

        for (int ext : EXTS) {
            Phone phone = hub.getPhone(ext);
            PhoneCard card = new PhoneCard(phone);
            cards.put(ext, card);
            phoneGrid.add(card);
        }
        body.add(phoneGrid, BorderLayout.CENTER);

        // Right — event log
        JPanel logPanel = new JPanel(new BorderLayout(0, 6));
        logPanel.setBackground(BG);
        logPanel.setPreferredSize(new Dimension(270, 0));

        JLabel logTitle = new JLabel("Event Log");
        logTitle.setFont(new Font("Monospaced", Font.BOLD, 12));
        logTitle.setForeground(TEXT_DARK);
        logTitle.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));

        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font("Monospaced", Font.PLAIN, 11));
        logArea.setBackground(HEADER_BG);
        logArea.setForeground(new Color(180, 200, 230));
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        logArea.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JScrollPane scroll = new JScrollPane(logArea);
        scroll.setBorder(new LineBorder(CARD_BORDER, 1));
        scroll.setBackground(HEADER_BG);

        logPanel.add(logTitle, BorderLayout.NORTH);
        logPanel.add(scroll, BorderLayout.CENTER);
        body.add(logPanel, BorderLayout.EAST);

        return body;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.setBackground(BG);
        footer.setBorder(BorderFactory.createEmptyBorder(12, 16, 16, 16));

        // Script description
        JLabel desc = new JLabel(
                "<html><font color='#64748b' face='Monospaced' size='2'>"
                + "Scenario: Alice calls Bob → Carol tries Dave (busy) → "
                + "Alice transfers Bob to Carol → Eve calls Frank → All hang up"
                + "</font></html>"
        );
        footer.add(desc, BorderLayout.CENTER);

        // Buttons
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        buttons.setOpaque(false);

        JButton clearBtn = buildButton("Clear Log", TEXT_MID, e -> logArea.setText(""));
        simButton = buildButton("▶  Run Simulation", ACCENT, e -> toggleSimulation());

        buttons.add(clearBtn);
        buttons.add(simButton);
        footer.add(buttons, BorderLayout.EAST);

        return footer;
    }

    // ── Simulation ────────────────────────────────────────────────────────────
    private void toggleSimulation() {
        if (hub.isSimRunning()) {
            hub.stopSimulation();
            simButton.setText("▶  Run Simulation");
        } else {
            simButton.setText("■  Stop");
            appendLog("─── Simulation started ───");
            hub.runSimulation(buildScript());
        }
    }

    /**
     * The scripted office scenario. Adjust delays (ms) to taste.
     */
    private List<ScriptEvent> buildScript() {
        List<ScriptEvent> s = new ArrayList<>();

        // T+0.5s  Alice calls Bob — ~3s dial/ring, then MP3s start
        // Alice hears Bob's voice; Bob hears Alice's voice (not both at once)
        s.add(ScriptEvent.make(500, 101, 102, ScriptEvent.Action.DIAL, "Alice dials Bob"));

        // T+5s  Dave calls Carol — independent call running in parallel
        s.add(ScriptEvent.make(5000, 104, 103, ScriptEvent.Action.DIAL, "Dave dials Carol"));

        // T+9s  Eve tries Bob — Bob busy, gets busy tone
        s.add(ScriptEvent.make(9000, 105, 102, ScriptEvent.Action.DIAL, "Eve dials Bob (busy)"));

        // T+17s  Alice puts Bob on hold (~14s of conversation heard)
        s.add(ScriptEvent.make(17000, 101, ScriptEvent.Action.HOLD, "Alice puts Bob on hold"));

        // T+20s  Alice transfers Bob to Frank
        s.add(ScriptEvent.make(20000, 101, 106, ScriptEvent.Action.TRANSFER, "Alice transfers Bob to Frank"));

        // T+28s  Dave hangs up — Dave/Carol clip mostly done
        s.add(ScriptEvent.make(28000, 104, ScriptEvent.Action.HANGUP, "Dave hangs up"));

        // T+31s  Eve (idle after busy tone) calls Carol (now free)
        s.add(ScriptEvent.make(31000, 105, 103, ScriptEvent.Action.DIAL, "Eve dials Carol"));

        // T+52s  Bob and Frank finish (~32s of their conversation)
        s.add(ScriptEvent.make(52000, 102, ScriptEvent.Action.HANGUP, "Bob hangs up with Frank"));

        // T+55s  Eve and Carol finish
        s.add(ScriptEvent.make(55000, 105, ScriptEvent.Action.HANGUP, "Eve hangs up with Carol"));

        return s;
    }

    // ── Phone Card ────────────────────────────────────────────────────────────
    class PhoneCard extends JPanel {

        private final JLabel stateLabel;
        private final JLabel nameLabel;
        private final JLabel extLabel;
        private final JLabel connLabel;
        private final JPanel indicator;
        private Color indicatorColor = TEXT_LIGHT;

        PhoneCard(Phone phone) {
            setLayout(new BorderLayout(0, 0));
            setBackground(CARD_BG);
            setBorder(BorderFactory.createCompoundBorder(
                    new LineBorder(CARD_BORDER, 1, true),
                    BorderFactory.createEmptyBorder(16, 18, 16, 18)
            ));

            // Top row: indicator dot + name + ext
            JPanel topRow = new JPanel(new BorderLayout(10, 0));
            topRow.setOpaque(false);

            indicator = new JPanel() {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(indicatorColor);
                    g2.fillOval(2, 2, getWidth() - 4, getHeight() - 4);
                    // Glow
                    g2.setColor(new Color(
                            indicatorColor.getRed(),
                            indicatorColor.getGreen(),
                            indicatorColor.getBlue(), 40));
                    g2.fillOval(0, 0, getWidth(), getHeight());
                    g2.dispose();
                }
            };
            indicator.setOpaque(false);
            indicator.setPreferredSize(new Dimension(14, 14));

            JPanel nameBlock = new JPanel(new BorderLayout());
            nameBlock.setOpaque(false);
            nameLabel = new JLabel(phone.getName());
            nameLabel.setFont(new Font("Monospaced", Font.BOLD, 15));
            nameLabel.setForeground(TEXT_DARK);
            extLabel = new JLabel("Ext " + phone.getExtension());
            extLabel.setFont(new Font("Monospaced", Font.PLAIN, 10));
            extLabel.setForeground(TEXT_LIGHT);
            nameBlock.add(nameLabel, BorderLayout.NORTH);
            nameBlock.add(extLabel, BorderLayout.SOUTH);

            topRow.add(indicator, BorderLayout.WEST);
            topRow.add(nameBlock, BorderLayout.CENTER);

            // State label
            stateLabel = new JLabel("IDLE");
            stateLabel.setFont(new Font("Monospaced", Font.BOLD, 11));
            stateLabel.setForeground(TEXT_LIGHT);
            stateLabel.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));

            // Connected-to label
            connLabel = new JLabel(" ");
            connLabel.setFont(new Font("Monospaced", Font.PLAIN, 10));
            connLabel.setForeground(TEXT_MID);

            JPanel bottomBlock = new JPanel(new BorderLayout());
            bottomBlock.setOpaque(false);
            bottomBlock.add(stateLabel, BorderLayout.NORTH);
            bottomBlock.add(connLabel, BorderLayout.SOUTH);

            // Phone icon (simple ASCII art in a label)
            JLabel phoneIcon = new JLabel("☎", SwingConstants.RIGHT);
            phoneIcon.setFont(new Font("Dialog", Font.PLAIN, 28));
            phoneIcon.setForeground(CARD_BORDER);

            add(topRow, BorderLayout.NORTH);
            add(phoneIcon, BorderLayout.EAST);
            add(bottomBlock, BorderLayout.SOUTH);

            refresh(phone);
        }

        void refresh(Phone phone) {
            Phone.State state = phone.getState();

            switch (state) {
                case IDLE:
                    indicatorColor = TEXT_LIGHT;
                    stateLabel.setText("IDLE");
                    stateLabel.setForeground(TEXT_LIGHT);
                    connLabel.setText(" ");
                    setBackground(CARD_BG);
                    break;
                case DIALLING:
                    indicatorColor = AMBER;
                    stateLabel.setText("DIALLING...");
                    stateLabel.setForeground(AMBER);
                    connLabel.setText("→ " + phone.getConnectedTo());
                    setBackground(new Color(255, 251, 235));
                    break;
                case RINGING:
                    indicatorColor = AMBER;
                    stateLabel.setText("RINGING");
                    stateLabel.setForeground(AMBER);
                    connLabel.setText("← " + phone.getConnectedTo());
                    setBackground(new Color(255, 251, 235));
                    break;
                case CONNECTED:
                    indicatorColor = GREEN;
                    stateLabel.setText("CONNECTED");
                    stateLabel.setForeground(GREEN);
                    int other = phone.getConnectedTo();
                    Phone otherPhone = hub.getPhone(other);
                    String otherName = otherPhone != null ? otherPhone.getName() : String.valueOf(other);
                    connLabel.setText("↔ " + otherName + " (" + other + ")");
                    setBackground(new Color(240, 253, 244));
                    break;
                case ON_HOLD:
                    indicatorColor = PURPLE;
                    stateLabel.setText("ON HOLD");
                    stateLabel.setForeground(PURPLE);
                    connLabel.setText("hold music playing");
                    setBackground(new Color(250, 245, 255));
                    break;
                case BUSY:
                    indicatorColor = RED;
                    stateLabel.setText("BUSY");
                    stateLabel.setForeground(RED);
                    connLabel.setText("busy tone");
                    setBackground(new Color(254, 242, 242));
                    break;
            }

            // Flash the indicator
            indicatorColor = stateColor(state);
            repaint();
        }

        private Color stateColor(Phone.State s) {
            switch (s) {
                case CONNECTED:
                    return GREEN;
                case DIALLING:
                case RINGING:
                    return AMBER;
                case ON_HOLD:
                    return PURPLE;
                case BUSY:
                    return RED;
                default:
                    return TEXT_LIGHT;
            }
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────
    private void appendLog(String msg) {
        logArea.append(msg + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private JButton buildButton(String label, Color accent, ActionListener al) {
        JButton btn = new JButton(label) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean press = getModel().isPressed();
                boolean hover = getModel().isRollover();
                Color bg = press ? accent.darker()
                        : hover ? accent.brighter()
                                : accent;
                g2.setColor(bg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                g2.setFont(new Font("Monospaced", Font.BOLD, 12));
                FontMetrics fm = g2.getFontMetrics();
                g2.setColor(Color.WHITE);
                g2.drawString(getText(),
                        (getWidth() - fm.stringWidth(getText())) / 2,
                        (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                g2.dispose();
            }
        };
        btn.setPreferredSize(new Dimension(180, 36));
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.addActionListener(al);
        return btn;
    }

    private void startClock() {
        new Timer(1000, e -> {
            Calendar cal = Calendar.getInstance();
            clockLabel.setText(String.format("%02d:%02d:%02d",
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    cal.get(Calendar.SECOND)));
        }).start();
    }

    // ── Entry point ───────────────────────────────────────────────────────────
    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        SwingUtilities.invokeLater(Switchboard::new);
    }
}
