package com.lubega.tonny;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.widget.Button;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private TextToSpeech voice;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Button button = new Button(this);
        button.setText("Talk to Tonny");
        setContentView(button);
        voice = new TextToSpeech(this, status -> {
    if (status == TextToSpeech.SUCCESS) {
        voice.setLanguage(Locale.US);
        voice.setSpeechRate(1.1f);
        say("Tonny ready");
    }
});
        button.setOnClickListener(v -> listen());
    }

    private void listen() {
        voice.stop();
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Yes, Mr. Lubega?");
i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        try {
            startActivityForResult(i, 1);
        } catch (Exception e) {
            say("Speech recognition is not available.");
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 1 || result != RESULT_OK || data == null) return;
        ArrayList<String> words = data.getStringArrayListExtra(
                RecognizerIntent.EXTRA_RESULTS);
        if (words == null || words.isEmpty()) return;
        handle(words.get(0).toLowerCase(Locale.US));
    }

    private void handle(String text) {
        if (text.contains("alarm")) {
            setAlarm(text);
        } else if (text.startsWith("search")) {
            String query = text.replaceFirst("search( for)?", "").trim();
            say("Searching for " + query);
            open(new Intent(Intent.ACTION_VIEW, Uri.parse(
                    "https://www.google.com/search?q=" + Uri.encode(query))));
        } else if (text.startsWith("open ")) {
            openApp(text.substring(5));
        } else if (text.contains("time")) {
            say("It is " + now("h:mm a"));
        } else if (text.contains("date") || text.contains("day")) {
            say("Today is " + now("EEEE, d MMMM yyyy"));
        } else {
            say("Sorry, I don't know that command yet.");
        }
    }

    private void setAlarm(String text) {
        Matcher m = Pattern.compile("(\\d{1,2})(?:[:. ]?(\\d{2}))?(?!\\d)")
                .matcher(text);
        if (!m.find()) {
            say("Please say the alarm time, for example, 6 AM.");
            return;
        }
        int hour = Integer.parseInt(m.group(1));
        int minute = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        boolean pm = text.matches(".*\\d\\s*p\\.?\\s?m.*");
        boolean am = text.matches(".*\\d\\s*a\\.?\\s?m.*");
        if (pm && hour < 12) hour += 12;
        if (am && hour == 12) hour = 0;
        if (hour > 23 || minute > 59) {
            say("I did not understand that time.");
            return;
        }
        say("Setting your alarm.");
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM);
        i.putExtra(AlarmClock.EXTRA_HOUR, hour);
        i.putExtra(AlarmClock.EXTRA_MINUTES, minute);
        open(i);
    }

    private void openApp(String name) {
        String wanted = name.replace(" ", "");
        Intent all = new Intent(Intent.ACTION_MAIN);
        all.addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo app : getPackageManager().queryIntentActivities(all, 0)) {
            String label = app.loadLabel(getPackageManager()).toString();
            if (label.toLowerCase(Locale.US).replace(" ", "").equals(wanted)) {
                say("Opening " + label);
                open(getPackageManager().getLaunchIntentForPackage(
                        app.activityInfo.packageName));
                return;
            }
        }
        say("I could not find " + name);
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (Exception e) {
            say("I could not do that.");
        }
    }

    private String now(String pattern) {
        return new SimpleDateFormat(pattern, Locale.US).format(new Date());
    }

    private void say(String words) {
        voice.speak(words, TextToSpeech.QUEUE_FLUSH, null, "reply");
    }

    @Override
    protected void onDestroy() {
        voice.shutdown();
        super.onDestroy();
    }
}