package com.lubega.tonny;

import android.app.Activity;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.widget.Button;

public class MainActivity extends Activity {
    private TextToSpeech voice;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Button button = new Button(this);
        button.setText("Talk to Tonny");
        setContentView(button);

        voice = new TextToSpeech(this, status -> { });
        button.setOnClickListener(v -> voice.speak(
                "Yes, Mr. Lubega?",
                TextToSpeech.QUEUE_FLUSH, null, "hello"));
    }

    @Override
    protected void onDestroy() {
        voice.shutdown();
        super.onDestroy();
    }
}