package com.barccelo.rosario;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.DownloadManager;
import android.content.Intent;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import java.io.File;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;
import android.database.Cursor;
import android.net.Uri;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.os.VibrationEffect;
import android.os.Bundle;
import android.os.Environment;
import android.os.Build;
import android.Manifest;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.View;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;

/** Android shell for the same static Rosary files served on GitHub Pages. */
public final class MainActivity extends Activity {
    private static final String ROOT =
            "https://appassets.androidplatform.net/assets/www/index.html";
    private WebView webView;
    private BackTapDetector backTapDetector;
    private static final String BACK_TAP_PREFERENCES = "rosario_back_tap";
    private static final String BACK_TAP_ENABLED = "enabled";
    private static final String BACK_TAP_SENSITIVITY = "sensitivity";
    private static final String BACK_TAP_SCALE_V2 = "sensitivity_scale_v2";
    private volatile boolean prayerActive = false;
    private volatile boolean upIsSystem = false;
    private volatile boolean downIsSystem = false;
    private boolean nativeFullscreen = false;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 42;
    private boolean requestExactAfterNotificationPermission = false;
    private static final String NOTIFICATION_PREFS = "rosario_permissions";
    private static final String FIRST_NOTIFICATION_REQUEST = "first_reminder_prompt";
    private static final String FIRST_EXACT_REMINDER_REQUEST = "first_exact_reminder_prompt";
    private static final String UPDATE_PREFERENCES = "rosario_updates";
    private static final String UPDATE_DOWNLOAD_ID = "download_id";
    private static final String UPDATE_DOWNLOAD_TAG = "download_tag";
    private static final String APK_MIME = "application/vnd.android.package-archive";
    private static final String GITHUB_RELEASE_API =
            "https://api.github.com/repos/barccelo/rosario/releases/latest";
    // Android reabre la Activity sin volver a cargar la página; por eso
    // el chequeo no puede depender sólo de DOMContentLoaded o visibilitychange.
    private boolean updatePageReady = false;
    private boolean updateCheckRunning = false;
    private long updateLastCheckAt = 0L;

    /** Consulta GitHub Releases directamente desde Android y publica el
     * resultado en la WebView. La consulta JS es un respaldo independiente:
     * si WebView bloquea CORS no se pierde el aviso automático. */
    private void checkGitHubReleaseAutomatically() {
        if (webView == null || !updatePageReady || updateCheckRunning ||
                System.currentTimeMillis() - updateLastCheckAt < 12000L) return;
        updateCheckRunning = true;
        updateLastCheckAt = System.currentTimeMillis();
        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(GITHUB_RELEASE_API).openConnection();
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", "Rosario-Android-UpdateCheck");
                connection.setConnectTimeout(8500);
                connection.setReadTimeout(8500);
                if (connection.getResponseCode() != HttpURLConnection.HTTP_OK)
                    throw new java.io.IOException("GitHub release unavailable");
                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(),
                                StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        body.append(line);
                        if (body.length() > 200000)
                            throw new java.io.IOException("Release payload too large");
                    }
                }
                JSONObject release = new JSONObject(body.toString());
                String tag = release.optString("tag_name", "");
                if (!tag.matches("v[0-9]+\\.[0-9]+\\.[0-9]+") ||
                        release.optBoolean("draft", true) ||
                        release.optBoolean("prerelease", true))
                    throw new java.io.IOException("No signed stable release");
                String name = "Rosario-" + tag + ".apk";
                String expected = "https://github.com/barccelo/rosario/releases/download/"
                        + tag + "/" + name;
                JSONArray assets = release.optJSONArray("assets");
                boolean available = false;
                if (assets != null) for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.optJSONObject(i);
                    if (asset != null &&
                            name.equals(asset.optString("name")) &&
                            "uploaded".equals(asset.optString("state")) &&
                            expected.equals(asset.optString("browser_download_url"))) {
                        available = true;
                        break;
                    }
                }
                if (!available) throw new java.io.IOException("APK not uploaded");
                final String script = "window.rosarioNativeReleaseAvailable&&" +
                        "window.rosarioNativeReleaseAvailable(" +
                        JSONObject.quote(tag) + "," + JSONObject.quote(expected) + ")";
                runOnUiThread(() -> {
                    updateCheckRunning = false;
                    if (webView != null && updatePageReady)
                        webView.evaluateJavascript(script, null);
                });
            } catch (Exception ignored) {
                // La comprobación de JavaScript sigue disponible como respaldo.
                runOnUiThread(() -> updateCheckRunning = false);
            } finally {
                if (connection != null) connection.disconnect();
            }
        }, "Rosario-GitHub-Updates").start();
    }

    // Migrar la preferencia anterior (1 Normal, 2 Alta) a la
    // escala real de 10 niveles, una sola vez. No reinterpretar después
    // las preferencias 1 y 2 introducidas por el nuevo deslizador.
    private int storedBackTapSensitivity() {
        SharedPreferences p=getSharedPreferences(BACK_TAP_PREFERENCES,MODE_PRIVATE);
        int level=p.getInt(BACK_TAP_SENSITIVITY,1);
        if (!p.getBoolean(BACK_TAP_SCALE_V2,false)) {
            level=level==2?8:5;
            p.edit().putInt(BACK_TAP_SENSITIVITY,level)
                .putBoolean(BACK_TAP_SCALE_V2,true).apply();
        }
        return Math.max(1,Math.min(10,level));
    }

    // Eventos de calibración disponibles para la pantalla de Ajustes.
    // JavaScript sólo presenta el asistente; los sensores y el modelo
    // permanecen en la APK, también sin conexión a Internet.
    private void sendBackTapCalibration(String type,int completed,int total,String message){
        final String javascript=
            "window.rosarioBackTapCalibrationEvent&&"+
            "window.rosarioBackTapCalibrationEvent("+
            JSONObject.quote(type)+","+completed+","+total+","+
            JSONObject.quote(message)+")";
        runOnUiThread(()->{
            if(webView!=null&&!isFinishing())webView.evaluateJavascript(javascript,null);
        });
    }

    // Los patrones de un pulso se reproducen con un único tramo
    // continuo de vibración. Nunca insertar una pausa artificial: algunos
    // motores interpretan incluso 8 ms de silencio como dos pulsos.

    public final class RosarioBridge {
        @JavascriptInterface
        public void setPrayerActive(boolean active) {
            prayerActive = active;
            runOnUiThread(() -> {
                if (backTapDetector != null) backTapDetector.setPraying(active);
            });
        }

        // Exclusivo de APK: el navegador no instala ni lee sensores.
        @JavascriptInterface
        public String getBackTapSettings() {
            SharedPreferences p=getSharedPreferences(BACK_TAP_PREFERENCES,MODE_PRIVATE);
            return (p.getBoolean(BACK_TAP_ENABLED,false)?"1":"0")+"|"+
                storedBackTapSensitivity()+"|"+
                (backTapDetector!=null&&backTapDetector.available()?"1":"0")+"|"+
                (backTapDetector!=null&&backTapDetector.hasProfile()?"1":"0");
        }

        @JavascriptInterface
        public void configureBackTap(boolean active, int sensitivity) {
            final int level=Math.max(1,Math.min(10,sensitivity));
            getSharedPreferences(BACK_TAP_PREFERENCES,MODE_PRIVATE).edit()
                .putBoolean(BACK_TAP_ENABLED,active)
                .putInt(BACK_TAP_SENSITIVITY,level)
                .putBoolean(BACK_TAP_SCALE_V2,true)
                .apply();
            runOnUiThread(() -> {
                if (backTapDetector != null) backTapDetector.configure(active,level);
            });
        }

        @JavascriptInterface
        public void beginBackTapCalibration() {
            runOnUiThread(()->{
                if(backTapDetector!=null)backTapDetector.beginCalibration();
            });
        }

        @JavascriptInterface
        public void captureBackTapCalibration() {
            runOnUiThread(()->{
                if(backTapDetector!=null)backTapDetector.captureCalibrationSample();
            });
        }

        @JavascriptInterface
        public void cancelBackTapCalibration() {
            runOnUiThread(()->{
                if(backTapDetector!=null)backTapDetector.cancelCalibration();
            });
        }

        @JavascriptInterface
        public void vibrate(int milliseconds) {
            if (milliseconds <= 0) return;
            // Usar createWaveform también en el pulso individual,
            // sin segmentarlo en dos encendidos distintos.
            vibrateSequence(Integer.toString(Math.min(milliseconds, 1100)));
        }

        @JavascriptInterface
        public void vibratePattern(int firstMs, int pauseMs, int secondMs) {
            final int first = Math.max(1, Math.min(firstMs, 1100));
            final int pause = Math.max(20, Math.min(pauseMs, 450));
            final int second = Math.max(1, Math.min(secondMs, 1100));
            final long[] pattern = new long[]{0, first, pause, second};
            runOnUiThread(() -> {
                try {
                    Vibrator vibrator;
                    if (Build.VERSION.SDK_INT >= 31) {
                        VibratorManager manager = (VibratorManager)
                            getSystemService(VIBRATOR_MANAGER_SERVICE);
                        vibrator = manager != null ? manager.getDefaultVibrator() : null;
                    } else {
                        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                    }
                    if (vibrator == null || !vibrator.hasVibrator()) return;
                    if (Build.VERSION.SDK_INT >= 26) {
                        vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1));
                    } else {
                        vibrator.vibrate(pattern, -1);
                    }
                } catch (SecurityException ignored) {
                    // La vibración puede estar restringida por Android.
                }
            });
        }

        // Admite tres pulsos sin temporizadores de JavaScript.
        @JavascriptInterface
        public void vibrateSequence(String values) {
            if (values == null || values.length() > 80) return;
            final String[] items = values.split(",");
            if (items.length < 1 || items.length > 9 || items.length % 2 == 0) return;
            final long[] waveform = new long[items.length + 1];
            waveform[0] = 0;
            try {
                for (int i = 0; i < items.length; i++) {
                    int ms = Integer.parseInt(items[i].trim());
                    if (ms < 1 || ms > 1100) return;
                    waveform[i + 1] = ms;
                }
            } catch (NumberFormatException ex) {
                return;
            }
            final long[] playable = waveform;
            runOnUiThread(() -> {
                try {
                    Vibrator vibrator;
                    if (Build.VERSION.SDK_INT >= 31) {
                        VibratorManager manager = (VibratorManager)
                            getSystemService(VIBRATOR_MANAGER_SERVICE);
                        vibrator = manager != null ? manager.getDefaultVibrator() : null;
                    } else {
                        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                    }
                    if (vibrator == null || !vibrator.hasVibrator()) return;
                    if (Build.VERSION.SDK_INT >= 26)
                        vibrator.vibrate(VibrationEffect.createWaveform(playable, -1));
                    else vibrator.vibrate(playable, -1);
                } catch (SecurityException ignored) {
                    // Android puede restringir la vibración.
                }
            });
        }

        // Control de amplitud real (API 26+); comparte el mismo patrón
        // de tiempos con el modo predeterminado y respeta Android antiguo.
        @JavascriptInterface
        public void vibrateWithAmplitude(String values, int amplitude) {
            if (values == null || values.length() > 80) return;
            if (amplitude < 1 || amplitude > 255) return;
            final String[] items = values.split(",");
            if (items.length < 1 || items.length > 9 || items.length % 2 == 0) return;
            final long[] timings = new long[items.length + 1];
            final int[] strengths = new int[items.length + 1];
            timings[0] = 0;
            strengths[0] = 0;
            try {
                for (int i = 0; i < items.length; i++) {
                    int duration = Integer.parseInt(items[i].trim());
                    if (duration < 1 || duration > 1100) return;
                    timings[i + 1] = duration;
                    strengths[i + 1] = (i % 2 == 0) ? amplitude : 0;
                }
            } catch (NumberFormatException ex) {
                return;
            }
            // Mantener un solo tramo ON para corta/larga; las pausas
            // explícitas de doble/triple se conservan sin cambios.
            final long[] playable = timings;
            final int[] playableStrengths = strengths;
            runOnUiThread(() -> {
                try {
                    Vibrator vibrator;
                    if (Build.VERSION.SDK_INT >= 31) {
                        VibratorManager manager = (VibratorManager)
                            getSystemService(VIBRATOR_MANAGER_SERVICE);
                        vibrator = manager != null ? manager.getDefaultVibrator() : null;
                    } else {
                        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                    }
                    if (vibrator == null || !vibrator.hasVibrator()) return;
                    if (Build.VERSION.SDK_INT >= 26) {
                        // La intensidad personalizada sólo puede modularse
                        // cuando el motor admite control de amplitud. En
                        // otros Android usamos los mismos tiempos, pero con
                        // pulsos encendido/apagado de máxima compatibilidad.
                        if (vibrator.hasAmplitudeControl()) {
                            vibrator.vibrate(VibrationEffect.createWaveform(
                                playable, playableStrengths, -1));
                        } else {
                            vibrator.vibrate(VibrationEffect.createWaveform(
                                playable, -1));
                        }
                    } else {
                        vibrator.vibrate(playable, -1);
                    }
                } catch (SecurityException ignored) {
                    // El dispositivo puede limitar las vibraciones.
                }
            });
        }

        // Actualizador voluntario: una comprobación web al abrir; el
        // botón descarga la APK firmada mediante DownloadManager. Android
        // siempre exige que el usuario confirme su instalación.
        @JavascriptInterface
        public String getAppVersion() {
            try {
                String version = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
                return version != null ? version : "v0.0.0";
            } catch (PackageManager.NameNotFoundException ignored) {
                return "v0.0.0";
            }
        }

        @JavascriptInterface
        public boolean downloadUpdate(String url, String version) {
            if (url == null || version == null ||
                !version.matches("v[0-9]+\\.[0-9]+\\.[0-9]+")) return false;
            String expected = "https://github.com/barccelo/rosario/releases/download/"
                + version + "/Rosario-" + version + ".apk";
            if (!expected.equals(url)) return false;
            int previousStatus=getUpdateDownloadStatus();
            if (version.equals(getDownloadedUpdateVersion()) &&
                (previousStatus==DownloadManager.STATUS_PENDING ||
                 previousStatus==DownloadManager.STATUS_RUNNING ||
                 previousStatus==DownloadManager.STATUS_PAUSED ||
                 previousStatus==DownloadManager.STATUS_SUCCESSFUL)) return true;
            try {
                // Una descarga fallida de la misma versión puede dejar un
                // archivo parcial. Limpiar sólo ese APK antes de reintentar.
                File directory=getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (directory == null) return false;
                File partial=new File(directory,"Rosario-" + version + ".apk");
                if (partial.exists()&&!partial.delete())return false;
                DownloadManager manager=(DownloadManager)
                    getSystemService(Context.DOWNLOAD_SERVICE);
                if (manager == null) return false;
                DownloadManager.Request request=new DownloadManager.Request(Uri.parse(url));
                request.setTitle("Rosario " + version);
                request.setDescription("Descargando actualización para instalarla");
                request.setMimeType(APK_MIME);
                request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                // Carpeta propia: sin permisos de almacenamiento adicionales
                // en Android 7-15. DownloadManager proporciona content URI
                // para que el instalador del sistema lea el APK.
                request.setDestinationInExternalFilesDir(MainActivity.this,
                    Environment.DIRECTORY_DOWNLOADS,"Rosario-" + version + ".apk");
                long id=manager.enqueue(request);
                getSharedPreferences(UPDATE_PREFERENCES,MODE_PRIVATE).edit()
                    .putLong(UPDATE_DOWNLOAD_ID,id)
                    .putString(UPDATE_DOWNLOAD_TAG,version).apply();
                return true;
            } catch (Exception ignored) {
                return false;
            }
        }

        @JavascriptInterface
        public String getDownloadedUpdateVersion() {
            return getSharedPreferences(UPDATE_PREFERENCES,MODE_PRIVATE)
                .getString(UPDATE_DOWNLOAD_TAG,"");
        }

        @JavascriptInterface
        public int getUpdateDownloadStatus() {
            long id=getSharedPreferences(UPDATE_PREFERENCES,MODE_PRIVATE)
                .getLong(UPDATE_DOWNLOAD_ID,-1);
            if (id < 0) return 0;
            try {
                DownloadManager manager=(DownloadManager)
                    getSystemService(Context.DOWNLOAD_SERVICE);
                if (manager == null) return 0;
                DownloadManager.Query query=new DownloadManager.Query().setFilterById(id);
                try (Cursor cursor=manager.query(query)) {
                    if (cursor != null && cursor.moveToFirst())
                        return cursor.getInt(cursor.getColumnIndexOrThrow(
                            DownloadManager.COLUMN_STATUS));
                }
            } catch (Exception ignored) {
                return 0;
            }
            return 0;
        }

        @JavascriptInterface
        public void installDownloadedUpdate() {
            runOnUiThread(() -> {
                if (getUpdateDownloadStatus()!=DownloadManager.STATUS_SUCCESSFUL)return;
                if (Build.VERSION.SDK_INT >= 26 &&
                    !getPackageManager().canRequestPackageInstalls()) {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) {}
                    return;
                }
                try {
                    long id=getSharedPreferences(UPDATE_PREFERENCES,MODE_PRIVATE)
                        .getLong(UPDATE_DOWNLOAD_ID,-1);
                    DownloadManager manager=(DownloadManager)
                        getSystemService(Context.DOWNLOAD_SERVICE);
                    if (manager == null) return;
                    Uri apk=manager.getUriForDownloadedFile(id);
                    if (apk == null) return;
                    Intent install=new Intent(Intent.ACTION_VIEW);
                    install.setDataAndType(apk,APK_MIME);
                    install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(install);
                } catch (Exception ignored) {
                    // La app queda utilizable; Android sigue teniendo la APK
                    // descargada y el usuario puede reintentar la instalación.
                }
            });
        }

        @JavascriptInterface
        public void setFullscreen(boolean enabled) {
            runOnUiThread(() -> applyFullscreen(enabled));
        }

        @JavascriptInterface
        public void configureVolumeActions(String up, String down) {
            upIsSystem = "system".equals(up);
            downIsSystem = "system".equals(down);
        }

        @JavascriptInterface
        public String getReminderSettings() {
            return ReminderScheduler.getSettings(MainActivity.this);
        }

        @JavascriptInterface
        public boolean canScheduleExactReminder() {
            return ReminderScheduler.canScheduleExact(MainActivity.this);
        }

        @JavascriptInterface
        public void requestExactReminderPermission() {
            runOnUiThread(MainActivity.this::requestExactReminderAccess);
        }

        @JavascriptInterface
        public void configureReminder(boolean enabled, int hour, int minute, String weekdays) {
            runOnUiThread(() -> {
                ReminderScheduler.save(MainActivity.this, enabled, hour, minute, weekdays);
                if (enabled && Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    requestExactAfterNotificationPermission=true;
                    requestPermissions(new String[] {
                        Manifest.permission.POST_NOTIFICATIONS
                    }, NOTIFICATION_PERMISSION_REQUEST);
                } else {
                    ReminderScheduler.schedule(MainActivity.this);
                    notifyReminderPermission();
                    if (enabled) requestExactReminderAccess();
                    else notifyReminderExactPermission();
                }
            });
        }
    }

    private void applyFullscreen(boolean enabled) {
        nativeFullscreen = enabled;
        // El tema oculta la barra ya durante el splash. Al salir de
        // pantalla completa hay que limpiar también el flag nativo:
        // WindowInsetsController.show() solo no revierte el tema.
        if (enabled) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
        View decor = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = decor.getWindowInsetsController();
            if (controller != null) {
                if (enabled) {
                    controller.hide(WindowInsets.Type.statusBars() |
                        WindowInsets.Type.navigationBars());
                    controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                } else {
                    controller.show(WindowInsets.Type.statusBars() |
                        WindowInsets.Type.navigationBars());
                }
            }
        } else {
            int flags = enabled ?
                View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE : 0;
            decor.setSystemUiVisibility(flags);
        }
        if (webView != null) {
            webView.evaluateJavascript(
                "window.rosarioNativeFullscreenChanged&&" +
                "window.rosarioNativeFullscreenChanged(" + enabled + ")", null);
        }
    }

    private void requestExactReminderAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ReminderScheduler.canScheduleExact(this)) {
            ReminderScheduler.schedule(this);
            notifyReminderExactPermission();
            return;
        }
        try {
            Intent intent=new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception ignored) {
            // El fabricante puede no ofrecer la pantalla de acceso especial.
            notifyReminderExactPermission();
        }
    }

    private void notifyReminderExactPermission() {
        boolean allowed=ReminderScheduler.canScheduleExact(this);
        if (webView != null) {
            webView.evaluateJavascript(
                "window.rosarioAndroidReminderExactPermission&&" +
                "window.rosarioAndroidReminderExactPermission(" + allowed + ")", null);
        }
    }

    private void requestDefaultExactReminderOnce() {
        // El recordatorio viene activado diariamente a las 15:00. Ofrecer
        // la autorización de puntualidad durante la configuración inicial,
        // sin obligar a buscarla manualmente dentro de Ajustes de Rosario.
        // Android exige confirmar el acceso especial en su propia pantalla.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ReminderScheduler.canScheduleExact(this)) return;
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;
        if (!getSharedPreferences("rosario_reminder", MODE_PRIVATE)
                .getBoolean("enabled", true)) return;
        SharedPreferences flags = getSharedPreferences(NOTIFICATION_PREFS, MODE_PRIVATE);
        if (flags.getBoolean(FIRST_EXACT_REMINDER_REQUEST, false)) return;
        // Una sola solicitud automática por instalación, aunque el usuario
        // decida no autorizarla. Sigue disponible el botón de Ajustes.
        flags.edit().putBoolean(FIRST_EXACT_REMINDER_REQUEST, true).apply();
        requestExactReminderAccess();
    }

    private void askFirstReminderPermission() {
        // Android 13+ requiere consentimiento explícito. Pedirlo una
        // sola vez al abrir Rosario por primera vez, después de cargar
        // la pantalla. Si el usuario lo rechaza, no repetir el diálogo
        // cada vez que vuelva a abrir; se puede activar en Ajustes.
        if (Build.VERSION.SDK_INT < 33) {
            notifyReminderPermission();
            requestDefaultExactReminderOnce();
            return;
        }
        SharedPreferences p=getSharedPreferences(NOTIFICATION_PREFS,MODE_PRIVATE);
        if (p.getBoolean(FIRST_NOTIFICATION_REQUEST,false)) {
            notifyReminderPermission();
            requestDefaultExactReminderOnce();
            return;
        }
        p.edit().putBoolean(FIRST_NOTIFICATION_REQUEST,true).apply();
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                NOTIFICATION_PERMISSION_REQUEST);
        } else {
            ReminderScheduler.schedule(this);
            notifyReminderPermission();
            requestDefaultExactReminderOnce();
        }
    }

    private void notifyReminderPermission() {
        boolean allowed = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        if (webView != null) {
            webView.evaluateJavascript(
                "window.rosarioAndroidReminderPermission&&" +
                "window.rosarioAndroidReminderPermission(" + allowed + ")", null);
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST) {
            ReminderScheduler.schedule(this);
            notifyReminderPermission();
            boolean requestExact=requestExactAfterNotificationPermission;
            requestExactAfterNotificationPermission=false;
            boolean notificationAllowed=grantResults.length>0 &&
                grantResults[0]==PackageManager.PERMISSION_GRANTED;
            if (notificationAllowed && requestExact) {
                requestExactReminderAccess();
            } else if (notificationAllowed) {
                requestDefaultExactReminderOnce();
            } else {
                notifyReminderExactPermission();
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        // El sensor escucha únicamente con Rosario visible y rezando.
        backTapDetector=new BackTapDetector(this,()->{
            if (webView != null && prayerActive && !isFinishing()) {
                webView.evaluateJavascript(
                    "window.rosarioBackTapAdvance&&window.rosarioBackTapAdvance()",null);
            }
        },this::sendBackTapCalibration);
        SharedPreferences backTapPreferences=getSharedPreferences(
            BACK_TAP_PREFERENCES,MODE_PRIVATE);
        backTapDetector.configure(
            backTapPreferences.getBoolean(BACK_TAP_ENABLED,false),
            storedBackTapSensitivity());

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(32, 41, 36));
        // Prevent Android 12+ edge stretch from visually spreading bead columns.
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportMultipleWindows(false);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                // La interfaz web debe conocer el modo inicial después de
                // instalar sus controles. Sin esto el botón de pantalla
                // completa podría mostrar el estado contrario al de Android.
                if (ROOT.equals(url)) {
                    updatePageReady = true;
                    checkGitHubReleaseAutomatically();
                    view.evaluateJavascript(
                        "window.rosarioNativeFullscreenChanged&&" +
                        "window.rosarioNativeFullscreenChanged(" + nativeFullscreen + ")",
                        null);
                    view.post(() -> {
                        askFirstReminderPermission();
                        notifyReminderExactPermission();
                    });
                }
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(
                    WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("appassets.androidplatform.net".equals(uri.getHost())
                        && uri.getPath() != null
                        && uri.getPath().startsWith("/assets/www/")) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) {
                    // No browser available; keep the Rosary open.
                }
                return true;
            }
        });
        webView.addJavascriptInterface(new RosarioBridge(), "RosarioAndroid");
        setContentView(webView);
        // En Android el rosario comienza directamente en pantalla
        // completa. El botón de la interfaz permite salir y regresar;
        // no se fuerza otra vez si el usuario decidió desactivarla.
        applyFullscreen(true);
        ReminderScheduler.ensureDefaults(this);
        ReminderScheduler.schedule(this);
        webView.loadUrl(ROOT);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (backTapDetector != null) backTapDetector.setForeground(true);
        // El permiso se puede conceder o revocar en Ajustes de Android.
        // Reprogramar con la modalidad disponible al regresar a Rosario.
        if (webView != null) {
            ReminderScheduler.schedule(this);
            webView.post(() -> {
                notifyReminderPermission();
                notifyReminderExactPermission();
                if (updatePageReady) {
                    // Cada regreso al primer plano realiza una comprobación
                    // automática. Ningún botón de Ajustes es necesario.
                    webView.evaluateJavascript(
                        "window.rosarioAutomaticUpdateCheck&&" +
                        "window.rosarioAutomaticUpdateCheck()", null);
                    checkGitHubReleaseAutomatically();
                }
            });
        }
    }

    @Override
    protected void onPause() {
        if (backTapDetector != null) backTapDetector.setForeground(false);
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (backTapDetector != null) backTapDetector.setFocused(hasFocus);
        // Los diálogos del sistema y el cambio de aplicación pueden
        // devolver las barras: restaurarlas sólo si sigue activado el
        // modo inmersivo elegido por el usuario.
        if (hasFocus && nativeFullscreen) applyFullscreen(true);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        final int keyCode = event.getKeyCode();
        final boolean assigned =
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP && !upIsSystem) ||
            (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && !downIsSystem);
        // Interceptar antes de que WebView procese la tecla. Sólo es
        // posible cuando Android realmente entrega el evento a esta Activity.
        if (prayerActive && assigned) {
            if (event.getAction() == KeyEvent.ACTION_DOWN &&
                    event.getRepeatCount() == 0 && webView != null) {
                final String direction =
                    keyCode == KeyEvent.KEYCODE_VOLUME_UP ? "up" : "down";
                webView.evaluateJavascript(
                    "window.rosarioHardwareKey && window.rosarioHardwareKey('"
                        + direction + "')", null);
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (webView == null) {
            super.onBackPressed();
            return;
        }
        webView.evaluateJavascript(
                "(function(){if(window.rosarioNavigateBack&&" +
                "window.rosarioNavigateBack())return true;" +
                "const m=document.getElementById('modal');" +
                "if(m&&m.open){m.close();return true;}return false;})()",
                result -> {
                    if (!"true".equals(result)) {
                        if (nativeFullscreen) applyFullscreen(false);
                        else if (webView.canGoBack()) webView.goBack();
                        else MainActivity.super.onBackPressed();
                    }
                });
    }

    @Override
    protected void onDestroy() {
        prayerActive = false;
        if (backTapDetector != null) {
            backTapDetector.close();
            backTapDetector = null;
        }
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
