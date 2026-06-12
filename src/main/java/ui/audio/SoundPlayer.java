package ui.audio;

import com.googlecode.lanterna.gui2.TextBox;
import com.googlecode.lanterna.gui2.WindowBasedTextGUI;

import javax.sound.sampled.*;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SoundPlayer {

    private static final List<Clip> activeClips = Collections.synchronizedList(new ArrayList<>());
    private static final List<Thread> delayThreads = Collections.synchronizedList(new ArrayList<>());

    public static void playSound(String path, int delayBefore, int delayAfter, TextBox outputArea, WindowBasedTextGUI gui, boolean block) {

        Runnable playLogic = () -> {
            try {
                if (outputArea != null && gui != null) {
                    gui.getGUIThread().invokeLater(() -> {
                        outputArea.invalidate();
                        try { gui.updateScreen(); } catch (Exception e) { e.printStackTrace(); }
                    });
                }

                if (delayBefore > 0) {
                    long end = System.currentTimeMillis() + delayBefore;
                    while (System.currentTimeMillis() < end) {
                        if (Thread.currentThread().isInterrupted()) return;
                        Thread.sleep(50);
                    }
                }

                InputStream audioSrc = SoundPlayer.class.getResourceAsStream(path);
                if (audioSrc == null) {
                    System.err.println("Sound not found: " + path);
                    return;
                }

                AudioInputStream audioStream = AudioSystem.getAudioInputStream(new BufferedInputStream(audioSrc));
                Clip clip = AudioSystem.getClip();
                clip.open(audioStream);

                synchronized (activeClips) {
                    activeClips.add(clip);
                }

                clip.start();

                if (delayAfter > 0) Thread.sleep(delayAfter);

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                e.printStackTrace();
            }
        };

        if (block) {
            playLogic.run();
        } else {
            Thread t = new Thread(playLogic);
            t.setDaemon(true);
            if (delayBefore > 0) delayThreads.add(t);  // ← hier, nach Erstellung
            t.start();
        }
    }

    public static void stopSound() {
        synchronized (delayThreads) {
            for (Thread t : delayThreads) {
                if (t != null && t.isAlive()) t.interrupt();
            }
            delayThreads.clear();
        }

        synchronized (activeClips) {
            for (Clip clip : activeClips) {
                if (clip != null && clip.isRunning()) {
                    clip.stop();
                    clip.close();
                }
            }
            activeClips.clear();
        }
    }
}