package com.lubega.tonny;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.AlarmClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class JarvisService extends Service {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> finishCommand("I did not hear you.");
    private TextToSpeech voice;
    private SpeechRecognizer recognizer;
    private PowerManager.WakeLock lock;
    private WakeWord wake;
    private Thread listener;
    private volatile boolean running;
    private boolean started;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        if (started) return START_NOT_STICKY;
        started = true;
        NotificationChannel channel = new NotificationChannel(
                "jarvis", "Tonny", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class)
                .createNotificationChannel(channel);
        startForeground(1, new Notification.Builder(this, "jarvis")
                .setContentTitle("Tonny is listening")
                .setContentText("Say Hey Jarvis")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .build());
        lock = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tonny:listen");
        lock.acquire();
        try {
            wake = new WakeWord(getAssets());
        } catch (Exception e) {
            android.util.Log.e("Tonny", "Model error", e);
            stopSelf();
            return START_NOT_STICKY;
        }
        voice = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS) {
                stopSelf();
                return;
            }
            voice.setLanguage(Locale.US);
            voice.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                public void onStart(String u) { }
                public void onDone(String u) { main.post(() -> after(u)); }
                public void onError(String u) { main.post(() -> after(u)); }
            });
            say("Tonny ready", "reply");
        });
        return START_NOT_STICKY;
    }

    private void after(String id) {
        if (!started) return;
        if (id.equals("ask")) listenCommand();
        else startWake();
    }

    private void startWake() {
        if (running || !started) return;
        running = true;
        wake.reset();
        listener = new Thread(() -> {
            int size = Math.max(12800, AudioRecord.getMinBufferSize(16000,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT));
            AudioRecord mic = null;
            boolean heard = false;
            try {
                mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        16000, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, size);
                mic.startRecording();
                short[] chunk = new short[1280];
                while (running && !heard) {
                    int got = 0;
                    while (got < chunk.length) {
                        int n = mic.read(chunk, got, chunk.length - got);
                        if (n <= 0) throw new IllegalStateException("Mic error");
                        got += n;
                    }
                    heard = wake.predict(chunk) > 0.35f;
                }
            } catch (Exception e) {
                android.util.Log.e("Tonny", "Listening error", e);
                main.postDelayed(this::startWake, 3000);
            } finally {
                if (mic != null) mic.release();
                running = false;
            }
            if (heard) main.post(() -> say("Yes, Mr. Lubega?", "ask"));
        });
        listener.start();
    }

    private void listenCommand() {
        closeRecognizer();
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            public void onResults(Bundle b) {
                ArrayList<String> words = b.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                if (words == null || words.isEmpty()) {
                    finishCommand("I did not hear you.");
                    return;
                }
                closeRecognizer();
                handle(words.get(0).toLowerCase(Locale.US));
            }
            public void onError(int error) {
                finishCommand("I could not understand. Error " + error);
            }
            public void onReadyForSpeech(Bundle b) { }
            public void onBeginningOfSpeech() { }
            public void onRmsChanged(float v) { }
            public void onBufferReceived(byte[] b) { }
            public void onEndOfSpeech() { }
            public void onPartialResults(Bundle b) { }
            public void onEvent(int type, Bundle b) { }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        main.postDelayed(timeout, 12000);
        recognizer.startListening(i);
    }

    private void closeRecognizer() {
        main.removeCallbacks(timeout);
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
    }

    private void finishCommand(String message) {
        closeRecognizer();
        say(message, "reply");
    }

    private void handle(String text) {
        if (text.contains("alarm")) {
            setAlarm(text);
        } else if (text.startsWith("search")) {
            String query = text.replaceFirst("search( for)?", "").trim();
            open(new Intent(Intent.ACTION_VIEW, Uri.parse(
                    "https://www.google.com/search?q=" + Uri.encode(query))),
                    "Searching for " + query);
        } else if (text.startsWith("open ")) {
            openApp(text.substring(5));
        } else if (text.contains("time")) {
            say("It is " + now("h:mm a"), "reply");
        } else if (text.contains("date") || text.contains("day")) {
            say("Today is " + now("EEEE, d MMMM yyyy"), "reply");
        } else {
            say("Sorry, I don't know that command yet.", "reply");
        }
    }

    private void setAlarm(String text) {
        Matcher m = Pattern.compile("(\\d{1,2})(?:[:. ]?(\\d{2}))?(?!\\d)")
                .matcher(text);
        if (!m.find()) {
            say("Please say the alarm time.", "reply");
            return;
        }
        int hour = Integer.parseInt(m.group(1));
        int minute = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        boolean pm = text.matches(".*\\d\\s*p\\.?\\s?m.*");
        boolean am = text.matches(".*\\d\\s*a\\.?\\s?m.*");
        if (pm && hour < 12) hour += 12;
        if (am && hour == 12) hour = 0;
        if (hour > 23 || minute > 59) {
            say("I did not understand that time.", "reply");
            return;
        }
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM);
        i.putExtra(AlarmClock.EXTRA_HOUR, hour);
        i.putExtra(AlarmClock.EXTRA_MINUTES, minute);
        i.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        open(i, "Setting your alarm.");
    }

    private void openApp(String name) {
        String wanted = name.replace(" ", "");
        Intent all = new Intent(Intent.ACTION_MAIN);
        all.addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo app : getPackageManager().queryIntentActivities(all, 0)) {
            String label = app.loadLabel(getPackageManager()).toString();
            if (label.toLowerCase(Locale.US).replace(" ", "").equals(wanted)) {
                open(getPackageManager().getLaunchIntentForPackage(
                        app.activityInfo.packageName), "Opening " + label);
                return;
            }
        }
        say("I could not find " + name, "reply");
    }

    private void open(Intent intent, String message) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            say(message, "reply");
        } catch (Exception e) {
            say("I could not do that.", "reply");
        }
    }

    private String now(String pattern) {
        return new SimpleDateFormat(pattern, Locale.US).format(new Date());
    }

    private void say(String words, String id) {
        voice.speak(words, TextToSpeech.QUEUE_FLUSH, null, id);
    }

    @Override
    public void onDestroy() {
        started = false;
        running = false;
        main.removeCallbacksAndMessages(null);
        try {
            if (listener != null) listener.join(1000);
        } catch (InterruptedException ignored) { }
        closeRecognizer();
        if (voice != null) voice.shutdown();
        if (wake != null) wake.close();
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }
}