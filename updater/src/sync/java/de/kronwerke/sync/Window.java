package de.kronwerke.sync;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;

/** The small window that shows the sync at work: from which version to which, how far, which file. */
final class Window {
    private static final Color NIGHT = new Color(0x14, 0x19, 0x36), ICE = new Color(0x43, 0xBD, 0xF2), GOLD = new Color(0xFF, 0xF2, 0xB0), PALE = new Color(0xC2, 0xD0, 0xE6);
    private JFrame frame;
    private JProgressBar bar;
    private JLabel file;
    private volatile long shown;

    static Window open(String from, String to) {
        Window w = new Window();
        try {
            SwingUtilities.invokeAndWait(() -> {
                boolean de = Main.german();
                JLabel title = new JLabel("Kronwerke");
                title.setForeground(GOLD);
                title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
                JLabel what = new JLabel(de ? "Das Pack wird aktualisiert: " + from + " → " + to : "Updating the pack: " + from + " → " + to);
                what.setForeground(Color.WHITE);
                what.setFont(what.getFont().deriveFont(14f));
                w.file = new JLabel(" ");
                w.file.setForeground(PALE);
                w.file.setFont(w.file.getFont().deriveFont(11f));
                w.bar = new JProgressBar(0, 1000);
                w.bar.setForeground(ICE);
                w.bar.setBackground(NIGHT.darker());
                w.bar.setBorderPainted(false);
                w.bar.setPreferredSize(new Dimension(420, 10));
                JPanel top = new JPanel(new BorderLayout(0, 6));
                top.setOpaque(false);
                top.add(title, BorderLayout.NORTH);
                top.add(what, BorderLayout.SOUTH);
                JPanel all = new JPanel(new BorderLayout(0, 14));
                all.setBackground(NIGHT);
                all.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ICE, 1), BorderFactory.createEmptyBorder(18, 22, 16, 22)));
                all.add(top, BorderLayout.NORTH);
                all.add(w.bar, BorderLayout.CENTER);
                all.add(w.file, BorderLayout.SOUTH);
                w.frame = new JFrame("Kronwerke");
                w.frame.setUndecorated(true);
                w.frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
                w.frame.setContentPane(all);
                w.frame.pack();
                w.frame.setLocationRelativeTo(null);
                w.frame.setAlwaysOnTop(true);
                w.frame.setVisible(true);
            });
        } catch (Exception | Error e) {
            return null;                               // no window on this system: the sync runs without one
        }
        return w;
    }

    void progress(long done, long total, String path) {
        long now = System.currentTimeMillis();
        if (now - shown < 80) return;
        shown = now;
        SwingUtilities.invokeLater(() -> {
            bar.setValue(total <= 0 ? 0 : (int) Math.min(1000, done * 1000 / total));
            file.setText(path.substring(path.lastIndexOf('/') + 1));
        });
    }

    void close() {
        SwingUtilities.invokeLater(() -> {
            if (frame != null) frame.dispose();
        });
    }
}
