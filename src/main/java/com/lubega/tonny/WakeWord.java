package com.lubega.tonny;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import android.content.res.AssetManager;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.Collections;

class WakeWord {
    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final OrtSession melModel, embedModel, wakeModel;
    private final float[] audio = new float[1760];
    private final float[] mel = new float[76 * 32];
    private final float[] features = new float[16 * 96];
    private int count;

    WakeWord(AssetManager assets) throws IOException, OrtException {
        melModel = load(assets, "melspectrogram.onnx");
        embedModel = load(assets, "embedding_model.onnx");
        wakeModel = load(assets, "hey_jarvis_v0.1.onnx");
        reset();
    }

    private OrtSession load(AssetManager assets, String name)
            throws IOException, OrtException {
        try (InputStream in = assets.open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return env.createSession(out.toByteArray());
        }
    }

    void reset() {
        Arrays.fill(audio, 0f);
        Arrays.fill(mel, 1f);
        Arrays.fill(features, 0f);
        count = 0;
    }

    float predict(short[] chunk) throws OrtException {
        System.arraycopy(audio, chunk.length, audio, 0, audio.length - chunk.length);
        for (int i = 0; i < chunk.length; i++) {
            audio[audio.length - chunk.length + i] = chunk[i];
        }
        float[] frames = run(melModel, audio, new long[]{1, audio.length});
        System.arraycopy(mel, frames.length, mel, 0, mel.length - frames.length);
        for (int i = 0; i < frames.length; i++) {
            mel[mel.length - frames.length + i] = frames[i] / 10f + 2f;
        }
        float[] embedding = run(embedModel, mel, new long[]{1, 76, 32, 1});
        System.arraycopy(features, 96, features, 0, features.length - 96);
        System.arraycopy(embedding, 0, features, features.length - 96, 96);
        float score = run(wakeModel, features, new long[]{1, 16, 96})[0];
        return ++count < 16 ? 0f : score;
    }

    private float[] run(OrtSession model, float[] data, long[] shape)
            throws OrtException {
        String input = model.getInputNames().iterator().next();
        try (OnnxTensor tensor = OnnxTensor.createTensor(
                     env, FloatBuffer.wrap(data), shape);
             OrtSession.Result result = model.run(
                     Collections.singletonMap(input, tensor))) {
            FloatBuffer buffer = ((OnnxTensor) result.get(0)).getFloatBuffer();
            float[] out = new float[buffer.remaining()];
            buffer.get(out);
            return out;
        }
    }

    void close() {
        try {
            melModel.close();
            embedModel.close();
            wakeModel.close();
        } catch (OrtException ignored) { }
    }
}