package com.barccelo.rosario;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;

/**
 * Detector local de dos golpes breves en la parte trasera del teléfono.
 * Solo escucha durante la oración, con Rosario en primer plano.
 *
 * RegiStar de Samsung sigue siendo un servicio distinto: Android no
 * permite anular desde esta aplicación la acción configurada allí.
 */
final class BackTapDetector implements SensorEventListener {
    interface Callback {
        void onBackDoubleTap();
    }

    private final SensorManager sensors;
    private final Sensor motion;
    private final Callback callback;
    private final float[] gravity = new float[3];
    private boolean enabled;
    private boolean foreground;
    private boolean focused;
    private boolean praying;
    private boolean listening;
    private boolean peakLatched;
    private volatile int sensitivity = 5;
    private long firstTapAt;
    private long lastPeakAt;
    private long cooldownUntil;

    BackTapDetector(Context context, Callback callback) {
        this.callback = callback;
        sensors = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        if (sensors == null) {
            motion = null;
        } else {
            Sensor linear = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
            motion = linear != null ? linear :
                    sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
    }

    boolean available() {
        return motion != null;
    }

    void configure(boolean active, int level) {
        enabled = active;
        sensitivity = Math.max(1, Math.min(10, level));
        refresh();
    }

    void setForeground(boolean value) {
        foreground = value;
        refresh();
    }

    void setFocused(boolean value) {
        focused = value;
        refresh();
    }

    void setPraying(boolean value) {
        praying = value;
        refresh();
    }

    private void refresh() {
        boolean shouldListen = enabled && foreground && focused && praying && available();
        if (shouldListen == listening) return;
        listening = shouldListen;
        resetSequence();
        if (shouldListen) {
            if (!sensors.registerListener(this, motion, SensorManager.SENSOR_DELAY_GAME)) {
                listening = false;
            }
        } else if (sensors != null) {
            sensors.unregisterListener(this);
        }
    }

    private void resetSequence() {
        firstTapAt = 0;
        lastPeakAt = 0;
        cooldownUntil = 0;
        peakLatched = false;
        gravity[0] = gravity[1] = gravity[2] = 0f;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!listening || event.sensor != motion) return;
        float x = event.values[0], y = event.values[1], z = event.values[2];
        if (motion.getType() == Sensor.TYPE_ACCELEROMETER) {
            // Alternativa para equipos que no tienen sensor virtual de
            // aceleración lineal. La gravedad se elimina lentamente.
            final float alpha = .87f;
            gravity[0] = alpha * gravity[0] + (1f - alpha) * x;
            gravity[1] = alpha * gravity[1] + (1f - alpha) * y;
            gravity[2] = alpha * gravity[2] + (1f - alpha) * z;
            x -= gravity[0];
            y -= gravity[1];
            z -= gravity[2];
        }
        final float strength = Math.abs(z);
        final float lateral = (float) Math.hypot(x, y);
        // Diez posiciones REALES de sensibilidad: cada paso reduce
        // el umbral de aceleración (m/s²). Nivel 1: golpe más fuerte;
        // nivel 10: detecta golpes más suaves. Los filtros de movimiento
        // lateral se relajan ligeramente, sin desactivarse.
        final int level = sensitivity;
        final float threshold = 10.2f - (level - 1) * 0.88f;
        final float perpendicularRatio = 1.18f - (level - 1) * 0.024f;
        final float lateralLimit = 15f + (level - 1) * 0.3f;
        boolean peak = strength >= threshold &&
                strength > lateral * perpendicularRatio &&
                lateral < lateralLimit && strength < 48f;
        if (!peak) {
            if (strength < threshold * .50f) peakLatched = false;
            return;
        }
        if (peakLatched) return;
        peakLatched = true;

        final long now = SystemClock.elapsedRealtime();
        if (now < cooldownUntil || now - lastPeakAt < 125L) return;
        lastPeakAt = now;
        final long separation = now - firstTapAt;
        if (firstTapAt > 0 && separation >= 145L && separation <= 490L) {
            firstTapAt = 0;
            cooldownUntil = now + 850L;
            callback.onBackDoubleTap();
        } else {
            firstTapAt = now;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // Ninguna calibración de sistema es necesaria.
    }

    void close() {
        enabled = false;
        refresh();
    }
}
