package com.barccelo.rosario;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;

/**
 * Detecta dos IMPACTOS cortos, no dos máximos de aceleración.
 *
 * El acelerómetro por sí solo no distingue perfectamente un golpe de
 * cualquier movimiento. Por ello se exigen reposo previo, flancos rápidos,
 * liberación corta, separación entre impactos y ausencia de rotación.
 * Nunca registra sensores cuando Rosario no está en primer plano rezando.
 */
final class BackTapDetector implements SensorEventListener {
    interface Callback {
        void onBackDoubleTap();
    }

    private static final int IDLE = 0;
    private static final int FIRST_IMPACT = 1;
    private static final int AWAIT_SECOND = 2;
    private static final int SECOND_IMPACT = 3;

    private final SensorManager sensors;
    private final Sensor motion;
    private final Sensor gyroscope;
    private final Callback callback;
    private final float[] gravity = new float[3];
    private boolean enabled;
    private boolean foreground;
    private boolean focused;
    private boolean praying;
    private boolean listening;
    private volatile int sensitivity = 5;

    private int phase = IDLE;
    private long calmSince;
    private long impactStart;
    private long firstImpactAt;
    private long firstReleasedAt;
    private long cooldownUntil;
    private long rotationBlockUntil;
    private long lastSampleAt;
    private long lastGyroAt;
    private float rotationSpeed;
    private float slowZ;
    private float previousHighZ;

    BackTapDetector(Context context, Callback callback) {
        this.callback = callback;
        sensors = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        if (sensors == null) {
            motion = null;
            gyroscope = null;
        } else {
            Sensor linear = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
            motion = linear != null ? linear :
                    sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            gyroscope = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        }
    }

    boolean available() {
        return motion != null;
    }

    void configure(boolean active, int level) {
        enabled = active;
        sensitivity = Math.max(1, Math.min(10, level));
        // Al cambiar de sensibilidad nunca contar un impacto pendiente
        // obtenido con el umbral anterior.
        resetSequence();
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
        boolean needed = enabled && foreground && focused && praying && available();
        if (needed == listening) return;
        listening = needed;
        resetSequence();
        if (needed) {
            boolean registered =
                    sensors.registerListener(this, motion, SensorManager.SENSOR_DELAY_GAME);
            if (!registered) {
                listening = false;
                return;
            }
            if (gyroscope != null) {
                sensors.registerListener(this, gyroscope, SensorManager.SENSOR_DELAY_GAME);
            }
        } else if (sensors != null) {
            sensors.unregisterListener(this);
        }
    }

    private void resetSequence() {
        phase = IDLE;
        calmSince = 0L;
        impactStart = 0L;
        firstImpactAt = 0L;
        firstReleasedAt = 0L;
        lastSampleAt = 0L;
        previousHighZ = 0f;
        slowZ = 0f;
        gravity[0] = gravity[1] = gravity[2] = 0f;
    }

    private void rejectMotion(long now) {
        phase = IDLE;
        firstImpactAt = 0L;
        calmSince = 0L;
        cooldownUntil = Math.max(cooldownUntil, now + 280L);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!listening) return;
        final long now = SystemClock.elapsedRealtime();

        if (event.sensor == gyroscope) {
            float gx = event.values[0], gy = event.values[1], gz = event.values[2];
            rotationSpeed = (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
            lastGyroAt = now;
            // Sacudidas y cambios de orientación no son golpes traseros.
            if (rotationSpeed > 1.05f) {
                rotationBlockUntil = now + 330L;
                rejectMotion(now);
            }
            return;
        }
        if (event.sensor != motion) return;

        float x = event.values[0], y = event.values[1], z = event.values[2];
        if (motion.getType() == Sensor.TYPE_ACCELEROMETER) {
            // Alternativa sin sensor virtual de aceleración lineal.
            final float alpha = .87f;
            gravity[0] = alpha * gravity[0] + (1f - alpha) * x;
            gravity[1] = alpha * gravity[1] + (1f - alpha) * y;
            gravity[2] = alpha * gravity[2] + (1f - alpha) * z;
            x -= gravity[0];
            y -= gravity[1];
            z -= gravity[2];
        }

        // La componente de alta frecuencia suprime traslaciones lentas
        // y movimientos continuos, conservando impactos abruptos.
        slowZ = slowZ * .90f + z * .10f;
        float highZ = z - slowZ;
        float absolute = Math.abs(highZ);
        float lateral = (float) Math.hypot(x, y);
        float rise = absolute - Math.abs(previousHighZ);
        previousHighZ = highZ;

        final int level = sensitivity;
        // Todos los niveles siguen modificando la física; a 10/10 el
        // umbral no baja tanto como para aceptar desplazamientos normales.
        final float threshold = 10.4f - (level - 1) * .75f;
        final float quietLimit = Math.min(1.35f, threshold * .31f);
        boolean rotating = now - lastGyroAt < 120L && rotationSpeed > .72f;
        boolean calm = absolute < quietLimit && lateral < 2.15f && !rotating;
        long calmBefore = calmSince == 0L ? 0L : now - calmSince;
        if (calm) {
            if (calmSince == 0L) calmSince = now;
        } else {
            calmSince = 0L;
        }

        if (lastSampleAt > 0L && now - lastSampleAt > 140L) {
            phase = IDLE;
            firstImpactAt = 0L;
            calmSince = 0L;
        }
        lastSampleAt = now;

        if (now < cooldownUntil || now < rotationBlockUntil) {
            phase = IDLE;
            firstImpactAt = 0L;
            return;
        }
        // Un movimiento lateral fuerte es un giro/agitamiento, no un
        // toque trasero. Rechazar toda la secuencia, incluso si hay dos
        // aceleraciones importantes en el eje Z.
        if (lateral > 8.0f) {
            rejectMotion(now);
            return;
        }

        boolean suddenImpact = absolute >= threshold
                && rise >= threshold * .57f
                && absolute > lateral * 1.22f
                && absolute < 48f
                && !rotating;

        switch (phase) {
            case IDLE:
                // No comenzar durante una sacudida: antes del primer
                // impacto el teléfono debe estar en reposo >= 130 ms.
                if (suddenImpact && calmBefore >= 130L) {
                    phase = FIRST_IMPACT;
                    impactStart = now;
                    firstImpactAt = now;
                }
                break;

            case FIRST_IMPACT:
                if (now - impactStart > 100L) {
                    rejectMotion(now); // pulso sostenido: movimiento
                } else if (calm) {
                    firstReleasedAt = now;
                    phase = AWAIT_SECOND;
                }
                break;

            case AWAIT_SECOND:
                if (now - firstImpactAt > 500L) {
                    phase = IDLE;
                    firstImpactAt = 0L;
                } else if (suddenImpact &&
                        now - firstImpactAt >= 155L &&
                        now - firstReleasedAt >= 65L) {
                    phase = SECOND_IMPACT;
                    impactStart = now;
                }
                break;

            case SECOND_IMPACT:
                if (now - impactStart > 100L) {
                    rejectMotion(now);
                } else if (calm) {
                    // Confirmar solo al liberar también el segundo
                    // impacto. Dos picos de una sola sacudida no bastan.
                    phase = IDLE;
                    firstImpactAt = 0L;
                    cooldownUntil = now + 950L;
                    calmSince = 0L;
                    callback.onBackDoubleTap();
                }
                break;

            default:
                phase = IDLE;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No se requiere calibración del sistema.
    }

    void close() {
        enabled = false;
        refresh();
    }
}
