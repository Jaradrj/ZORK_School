package ui.audio;

import com.googlecode.lanterna.gui2.TextBox;
import com.googlecode.lanterna.gui2.WindowBasedTextGUI;
import ui.controller.UIGameController;
import ui.game.UIEndings;

import javax.sound.sampled.*;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;

public class TypingEffect {

    public static final AtomicBoolean isSkipped = new AtomicBoolean(false);
    public static final AtomicBoolean isWaiting = new AtomicBoolean(true);
    private static volatile int pendingSignals = 0;
    public static final Object waitLock = new Object();

    private static Clip typingClip;
    private static String loadedSoundPath = null;

    private static void initTypingClip(String soundPath) {
        if (soundPath == null) return;
        if (soundPath.equals(loadedSoundPath) && typingClip != null) return;
        try {
            if (typingClip != null) typingClip.close();
            InputStream audioSrc = TypingEffect.class.getResourceAsStream(soundPath);
            if (audioSrc == null) return;
            AudioInputStream audioStream = AudioSystem.getAudioInputStream(new BufferedInputStream(audioSrc));
            typingClip = AudioSystem.getClip();
            typingClip.open(audioStream);
            loadedSoundPath = soundPath;
        } catch (Exception e) {
            System.err.println("Could not load typing sound: " + e.getMessage());
        }
    }

    private static void playTypingSound() {
        if (typingClip == null) return;
        if (typingClip.isRunning()) {
            typingClip.stop();
        }
        typingClip.setFramePosition(0);
        typingClip.start();
    }

    public static void typeWithSound(TextBox textBox, String text, WindowBasedTextGUI gui, String soundPath) {
        if (soundPath == null || soundPath.isEmpty()) soundPath = "/sounds/Terminal.wav";
        final String finalSoundPath = soundPath;
        UIGameController.setShowSkipHint(true);
        isSkipped.set(false);

        initTypingClip(finalSoundPath);

        Thread t = new Thread(() -> {
            gui.getGUIThread().invokeLater(() -> UIGameController.getCurrent().disableActionPanel());

            StringBuilder current = new StringBuilder();
            for (int i = 0; i < text.length(); i++) {
                if (isSkipped.get()) {
                    gui.getGUIThread().invokeLater(() -> {
                        textBox.setText(text);
                        try { gui.updateScreen(); } catch (IOException e) { e.printStackTrace(); }
                    });
                    break;
                }
                char c = text.charAt(i);
                current.append(c);
                final String snap = current.toString();

                gui.getGUIThread().invokeLater(() -> textBox.setText(snap));

                if (i % 2 == 0 && (Character.isLetterOrDigit(c) || Character.isWhitespace(c))) {
                    playTypingSound();
                }
                try {
                    Thread.sleep(55);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            gui.getGUIThread().invokeLater(() -> {
                UIGameController.getCurrent().enableActionPanel();
                UIGameController.setShowSkipHint(false);
            });
        });
        t.setDaemon(true);
        t.start();
    }

    public static void typeWithBanner(TextBox textBox, String text, WindowBasedTextGUI gui, String soundPath, boolean sound, boolean first, Runnable onComplete) {
        isSkipped.set(false);
        isWaiting.set(true);

        if (soundPath == null || soundPath.isEmpty()) soundPath = "/sounds/Terminal.wav";
        final String finalSoundPath = soundPath;

        int delayMillis;
        if (sound) delayMillis = 55;
        else if (soundPath.equalsIgnoreCase("TeacherEnding.wav")) delayMillis = 65;
        else if (soundPath.equalsIgnoreCase("BadEnding.wav")) delayMillis = 60;
        else delayMillis = 55;
        final int delay = delayMillis;

        if (sound) initTypingClip(finalSoundPath);

        Thread t = new Thread(() -> {
            try {
                gui.getGUIThread().invokeLater(() -> UIGameController.getCurrent().disableActionPanel());

                if (first && onComplete != null) {
                    UIGameController.setShowEnterHint(true);
                    gui.getGUIThread().invokeLater(() -> {
                        onComplete.run();
                        UIEndings.waitingForEnter(() -> {
                            try { gui.updateScreen(); } catch (IOException e) { e.printStackTrace(); }
                        });
                    });

                    synchronized (waitLock) {
                        if (pendingSignals > 0) {
                            pendingSignals--;
                        } else {
                            isWaiting.set(true);
                            while (isWaiting.get()) {
                                waitLock.wait();
                            }
                        }
                        pendingSignals = Math.max(0, pendingSignals - 1);
                    }
                    isWaiting.set(true);
                    isSkipped.set(false);
                }

                UIGameController.setShowSkipHint(true);
                StringBuilder current = new StringBuilder();

                for (int i = 0; i < text.length(); i++) {
                    if (isSkipped.get()) {
                        isWaiting.set(true);
                        gui.getGUIThread().invokeLater(() -> {
                            textBox.setText(text);
                            try { gui.updateScreen(); } catch (IOException e) { e.printStackTrace(); }
                        });
                        UIGameController.setShowEnterHint(true);

                        synchronized (waitLock) {
                            if (pendingSignals > 0) {
                                pendingSignals--;
                            } else {
                                isWaiting.set(true);
                                while (isWaiting.get()) {
                                    waitLock.wait();
                                }
                            }
                            pendingSignals = Math.max(0, pendingSignals - 1);
                        }
                        break;
                    }

                    char c = text.charAt(i);
                    current.append(c);
                    final String snap = current.toString();

                    gui.getGUIThread().invokeLater(() -> {
                        textBox.setText(snap);
                        try { gui.updateScreen(); } catch (IOException e) { e.printStackTrace(); }
                    });

                    if (sound && i % 2 == 0 && (Character.isLetterOrDigit(c) || Character.isWhitespace(c))) {
                        playTypingSound();
                    }

                    Thread.sleep(delay);
                }

                UIGameController.setShowEnterHint(true);
                UIGameController.setShowSkipHint(false);

                if (!first && onComplete != null) {
                    gui.getGUIThread().invokeLater(onComplete::run);
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                if (!UIEndings.enteredEndings) {
                    gui.getGUIThread().invokeLater(() -> {
                        UIGameController.getCurrent().enableActionPanel();
                        UIGameController.setShowEnterHint(false);
                    });
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    public static void skipTyping() {
        UIGameController.setShowSkipHint(false);
        isSkipped.set(true);
        SoundPlayer.stopSound();
        synchronized (waitLock) {
            waitLock.notifyAll();
        }
    }

    public static void stopWaiting() {
        UIGameController.setShowEnterHint(false);
        isWaiting.set(false);
        SoundPlayer.stopSound();
        synchronized (waitLock) {
            pendingSignals++;
            waitLock.notifyAll();
        }
    }
}