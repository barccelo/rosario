package com.barccelo.rosario;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reconocimiento local de dobles toques calibrado con señales reales.
 * Los gestos previamente basados en umbrales fijos NO se activan hasta
 * completar la calibración y dos pruebas satisfactorias.
 *
 * El acelerómetro no distingue con certeza absoluta un golpe trasero de
 * toda sacudida. Las muestras negativas y la validación reducen errores.
 */
final class BackTapDetector implements SensorEventListener {
    interface Callback { void onBackDoubleTap(); }
    interface CalibrationCallback {
        void onCalibrationEvent(String event, int completed, int total, String message);
    }

    private static final String PREFS = "rosario_back_tap";
    private static final int TRAIN = 6;
    private static final int MOVEMENT = 2;
    private static final int VERIFY = 2;
    private static final int TOTAL = TRAIN + MOVEMENT + VERIFY;
    private static final int PROFILE_VERSION = 1;

    private final SensorManager sensors;
    private final Sensor motion;
    private final Sensor gyro;
    private final Callback onTap;
    private final CalibrationCallback onCalibration;
    private final SharedPreferences preferences;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float[] gravity = new float[3];
    private final float[] smooth = new float[3];
    private final List<Frame> captureFrames = new ArrayList<>();
    private final List<Frame> liveFrames = new ArrayList<>();
    private final List<Pair> positives = new ArrayList<>();
    private final List<Float> negatives = new ArrayList<>();

    private volatile boolean hasProfile;
    private float trainedThreshold;
    private long trainedGap;
    private float trainedAxialShare;
    private boolean enabled, foreground, focused, praying, listening;
    private boolean calibration, capturing, recording;
    private int completed;
    private volatile int sensitivity = 5;
    private float gyroSpeed;
    private long gyroAt;
    private long cooldownUntil;
    private long lastEvaluate;
    private long captureStart;
    private long captureEnd;
    private long epoch;
    private long lastMotionAt;

    private static final class Frame {
        final long at;
        final float strength;
        final float axial;
        final float slowMotion;
        final float rotation;
        Frame(long t,float s,float axial,float drift,float rotation) {
            this.at=t;this.strength=s;this.axial=axial;
            this.slowMotion=drift;this.rotation=rotation;
        }
    }

    private static final class Peak {
        final long at;
        final float magnitude;
        final float axialShare;
        Peak(long at,float magnitude,float axialShare) {
            this.at=at;this.magnitude=magnitude;this.axialShare=axialShare;
        }
    }

    private static final class Pair {
        final float minimum;
        final long separation;
        final long secondAt;
        final float axialShare;
        Pair(Peak a,Peak b) {
            minimum=Math.min(a.magnitude,b.magnitude);
            separation=b.at-a.at;
            secondAt=b.at;
            axialShare=(a.axialShare+b.axialShare)*.5f;
        }
    }

    BackTapDetector(Context context, Callback onTap, CalibrationCallback onCalibration) {
        this.onTap=onTap;
        this.onCalibration=onCalibration;
        preferences=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        sensors=(SensorManager)context.getSystemService(Context.SENSOR_SERVICE);
        if(sensors==null){motion=null;gyro=null;}
        else {
            Sensor linear=sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
            motion=linear!=null?linear:sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            gyro=sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        }
        loadProfile();
    }

    boolean available(){return motion!=null;}
    boolean hasProfile(){return hasProfile;}

    private void loadProfile(){
        if(preferences.getInt("calibration_version",0)!=PROFILE_VERSION)return;
        float threshold=preferences.getFloat("calibration_threshold",0f);
        long gap=preferences.getLong("calibration_gap",0L);
        float axial=preferences.getFloat("calibration_axial",0f);
        if(threshold>=.55f&&threshold<=35f&&gap>=130&&gap<=650){
            trainedThreshold=threshold;
            trainedGap=gap;
            trainedAxialShare=axial;
            hasProfile=true;
        }
    }

    void configure(boolean active,int level){
        enabled=active;
        sensitivity=Math.max(1,Math.min(10,level));
        clearMotion();
        refresh();
    }
    void setForeground(boolean value){
        foreground=value;
        if(!value)cancelCalibration();
        refresh();
    }
    void setFocused(boolean value){
        focused=value;
        if(!value)cancelCalibration();
        refresh();
    }
    void setPraying(boolean value){praying=value;refresh();}

    private void refresh(){
        boolean shouldListen=available()&&foreground&&focused&&
                (calibration||(enabled&&praying&&hasProfile));
        if(shouldListen==listening)return;
        listening=shouldListen;
        clearMotion();
        if(shouldListen){
            if(!sensors.registerListener(this,motion,SensorManager.SENSOR_DELAY_GAME)){
                listening=false;
                return;
            }
            if(gyro!=null)sensors.registerListener(this,gyro,SensorManager.SENSOR_DELAY_GAME);
        } else if(sensors!=null) sensors.unregisterListener(this);
    }

    private void clearMotion(){
        for(int i=0;i<3;i++){gravity[i]=0;smooth[i]=0;}
        gyroSpeed=0;gyroAt=0;lastMotionAt=0;lastEvaluate=0;
        liveFrames.clear();
    }

    private void notifyCalibration(String event,String message){
        onCalibration.onCalibrationEvent(event,completed,TOTAL,message);
    }

    void beginCalibration(){
        if(!available()||!foreground||!focused){
            notifyCalibration("unavailable","Los sensores no están disponibles.");
            return;
        }
        cancelCalibration();
        calibration=true;
        capturing=false;
        recording=false;
        completed=0;
        positives.clear();negatives.clear();captureFrames.clear();
        epoch++;
        refresh();
        if(!listening){
            calibration=false;
            notifyCalibration("unavailable",
                    "El teléfono no pudo iniciar la lectura de los sensores.");
            return;
        }
        notifyCalibration("ready","Da seis dobles toques como los harías al rezar.");
    }

    void captureCalibrationSample(){
        if(!calibration||capturing||!foreground||!focused)return;
        capturing=true;
        recording=false;
        captureFrames.clear();
        final long generation=++epoch;
        notifyCalibration("prepare","Prepárate. Comenzará la medición.");
        handler.postDelayed(()->{
            if(!calibration||!capturing||generation!=epoch)return;
            captureFrames.clear();
            recording=true;
            captureStart=SystemClock.elapsedRealtime();
            captureEnd=captureStart+2300L;
            notifyCalibration("recording",completed>=TRAIN&&completed<TRAIN+MOVEMENT?
                    "Mueve el teléfono sin golpear la parte trasera.":
                    "Ahora da dos toques detrás del teléfono.");
        },700L);
        handler.postDelayed(()->{
            if(!calibration||!capturing||generation!=epoch)return;
            finishCapture();
        },3120L);
    }

    private static float median(List<Float> sortedInput){
        if(sortedInput.isEmpty())return 0;
        ArrayList<Float> x=new ArrayList<>(sortedInput);
        Collections.sort(x);
        int middle=x.size()/2;
        return x.size()%2==1?x.get(middle):(x.get(middle-1)+x.get(middle))*.5f;
    }
    private static long medianGap(List<Pair> pairs){
        ArrayList<Long> gaps=new ArrayList<>();
        for(Pair p:pairs)gaps.add(p.separation);
        Collections.sort(gaps);
        return gaps.get(gaps.size()/2);
    }

    private void finishCapture(){
        capturing=false;recording=false;
        if(completed<TRAIN){
            Pair sample=findPair(captureFrames,.58f,130L,660L,0f);
            if(sample==null){
                notifyCalibration("retry","No distinguí dos impactos claros. Repite el doble toque.");
                return;
            }
            positives.add(sample);
            completed++;
        }else if(completed<TRAIN+MOVEMENT){
            // El usuario marca explícitamente estas muestras como
            // movimiento SIN toques. No es preciso detectar ningún gesto.
            Pair motionPair=findPair(captureFrames,.58f,130L,660L,0f);
            negatives.add(motionPair==null?0f:motionPair.minimum);
            completed++;
        }else{
            Pair verified=findPair(captureFrames,calibrationThreshold(),
                    activeGapMin(),activeGapMax(),trainedAxialShare);
            if(verified==null){
                notifyCalibration("retry","La prueba no coincidió con tu patrón. Repítela.");
                return;
            }
            completed++;
        }
        if(completed==TRAIN+MOVEMENT && !buildCandidateProfile()){
            completed=0;
            positives.clear();negatives.clear();
            notifyCalibration("restart",
                    "El movimiento y los golpes fueron demasiado parecidos. Calibra de nuevo con el teléfono sujeto firmemente.");
            return;
        }
        if(completed>=TOTAL){
            persistProfile();
            calibration=false;
            epoch++;
            capturing=false;
            recording=false;
            enabled=true;
            preferences.edit().putBoolean("enabled",true).apply();
            refresh();
            notifyCalibration("complete",
                    "Calibración guardada. El doble toque ya puede avanzar.");
            return;
        }
        if(completed==TRAIN){
            notifyCalibration("progress",
                    "Ahora registra dos movimientos habituales SIN tocar la parte trasera.");
        }else if(completed==TRAIN+MOVEMENT){
            notifyCalibration("progress",
                    "Patrón aprendido. Comprueba dos dobles toques de prueba.");
        }else{
            notifyCalibration("progress","Muestra registrada.");
        }
    }

    private boolean buildCandidateProfile(){
        if(positives.size()!=TRAIN||negatives.size()!=MOVEMENT)return false;
        ArrayList<Float> values=new ArrayList<>(),axes=new ArrayList<>();
        float minPositive=Float.MAX_VALUE;
        for(Pair p:positives){
            values.add(p.minimum);axes.add(p.axialShare);
            minPositive=Math.min(minPositive,p.minimum);
        }
        float medianStrength=median(values);
        float strongestMovement=Math.max(negatives.get(0),negatives.get(1));
        // Permitir fluctuaciones naturales entre toques, pero impedir
        // que una sacudida conocida alcance el umbral aprendido.
        float safeThreshold=Math.max(.56f,Math.max(medianStrength*.40f,
                strongestMovement*1.18f));
        if(safeThreshold>minPositive*.94f)return false;
        trainedThreshold=safeThreshold;
        trainedGap=medianGap(positives);
        trainedAxialShare=median(axes);
        return true;
    }

    private float calibrationThreshold(){
        float factor=1.16f-(sensitivity-1)*.035f;
        return Math.max(.54f,trainedThreshold*factor);
    }
    private long activeGapMin(){
        return Math.max(130L,trainedGap-180L);
    }
    private long activeGapMax(){
        return Math.min(700L,trainedGap+210L);
    }

    private void persistProfile(){
        preferences.edit().putInt("calibration_version",PROFILE_VERSION)
          .putFloat("calibration_threshold",trainedThreshold)
          .putLong("calibration_gap",trainedGap)
          .putFloat("calibration_axial",trainedAxialShare).apply();
        hasProfile=true;
    }

    void cancelCalibration(){
        if(!calibration&&!capturing)return;
        calibration=false;capturing=false;recording=false;
        epoch++;
        captureFrames.clear();positives.clear();negatives.clear();
        loadProfile(); // Un nuevo entrenamiento cancelado no elimina el anterior.
        refresh();
        notifyCalibration("cancelled","Calibración cancelada.");
    }

    private static List<Peak> extractPeaks(List<Frame> samples,float threshold){
        List<Peak> peaks=new ArrayList<>();
        for(int i=2;i<samples.size()-2;i++){
            Frame current=samples.get(i);
            Frame before=samples.get(i-1),after=samples.get(i+1);
            if(current.strength<threshold||current.strength<before.strength||
                    current.strength<after.strength||
                    current.rotation>2.2f||current.slowMotion>5.2f)continue;
            // Un impacto es un pico aislado, no una oscilación sostenida.
            long t=current.at;
            int start=i,end=i;
            while(start>0&&t-samples.get(start-1).at<165&&
                    samples.get(start-1).strength>current.strength*.60f)start--;
            while(end+1<samples.size()&&samples.get(end+1).at-t<165&&
                    samples.get(end+1).strength>current.strength*.60f)end++;
            if(samples.get(end).at-samples.get(start).at>200L)continue;
            Peak candidate=new Peak(t,current.strength,current.axial);
            if(!peaks.isEmpty()&&t-peaks.get(peaks.size()-1).at<100L){
                if(candidate.magnitude>peaks.get(peaks.size()-1).magnitude)
                    peaks.set(peaks.size()-1,candidate);
            }else peaks.add(candidate);
        }
        return peaks;
    }

    private static Pair findPair(List<Frame> frames,float threshold,
                                 long minGap,long maxGap,float trainedAxis){
        if(frames.size()<8)return null;
        List<Peak> peaks=extractPeaks(frames,threshold);
        Pair strongest=null;
        float best=0;
        for(int i=0;i<peaks.size();i++){
            Peak first=peaks.get(i);
            for(int j=i+1;j<peaks.size();j++){
                Peak second=peaks.get(j);
                long gap=second.at-first.at;
                if(gap<minGap||gap>maxGap)continue;
                float small=Math.min(first.magnitude,second.magnitude);
                if(small<threshold)continue;
                if(trainedAxis>.32f &&
                    (first.axialShare+second.axialShare)*.5f<
                        Math.max(.23f,trainedAxis*.42f))continue;
                // La señal debe volver hacia reposo entre impactos.
                boolean released=false;
                float quiet=small*.68f;
                for(Frame f:frames){
                    if(f.at>first.at+30L&&f.at<second.at-25L &&
                        f.strength<quiet){
                        released=true;break;
                    }
                }
                if(!released)continue;
                // Evitar aceptar dos aceleraciones dentro de un
                // movimiento continuo prolongado.
                int busy=0,total=0;
                for(Frame f:frames){
                    if(f.at>=first.at-90L&&f.at<=second.at+90L){
                        total++;
                        if(f.slowMotion>4f||f.rotation>1.6f)busy++;
                    }
                }
                if(total>0&&busy>total*.42f)continue;
                if(small>best){
                    best=small;
                    strongest=new Pair(first,second);
                }
            }
        }
        return strongest;
    }

    @Override public void onSensorChanged(SensorEvent event){
        if(!listening)return;
        long now=SystemClock.elapsedRealtime();
        if(event.sensor==gyro){
            float x=event.values[0],y=event.values[1],z=event.values[2];
            gyroSpeed=(float)Math.sqrt(x*x+y*y+z*z);
            gyroAt=now;
            return;
        }
        if(event.sensor!=motion)return;
        float x=event.values[0],y=event.values[1],z=event.values[2];
        if(motion.getType()==Sensor.TYPE_ACCELEROMETER){
            float alpha=.89f;
            gravity[0]=gravity[0]*alpha+(1-alpha)*x;
            gravity[1]=gravity[1]*alpha+(1-alpha)*y;
            gravity[2]=gravity[2]*alpha+(1-alpha)*z;
            x-=gravity[0];y-=gravity[1];z-=gravity[2];
        }
        float[] v={x,y,z};
        float[] high=new float[3];
        for(int i=0;i<3;i++){
            smooth[i]=smooth[i]*.87f+v[i]*.13f;
            high[i]=v[i]-smooth[i];
        }
        float lateral=(float)Math.hypot(high[0],high[1]);
        float strength=(float)Math.hypot(high[2],lateral*.35f);
        float magnitude=(float)Math.hypot(high[2],lateral);
        float axial=magnitude>0.001f?Math.abs(high[2])/magnitude:0f;
        float drift=(float)Math.sqrt(smooth[0]*smooth[0]+
                smooth[1]*smooth[1]+smooth[2]*smooth[2]);
        Frame frame=new Frame(now,strength,axial,drift,
                now-gyroAt<180L?gyroSpeed:0f);

        if(lastMotionAt!=0&&now-lastMotionAt>160L){
            liveFrames.clear();
        }
        lastMotionAt=now;

        if(calibration){
            if(recording&&now>=captureStart&&now<=captureEnd&&
                captureFrames.size()<500)captureFrames.add(frame);
            return;
        }
        if(!enabled||!praying||!hasProfile||now<cooldownUntil)return;
        liveFrames.add(frame);
        while(!liveFrames.isEmpty()&&
              now-liveFrames.get(0).at>1100L)liveFrames.remove(0);
        if(now-lastEvaluate<65L)return;
        lastEvaluate=now;
        Pair pair=findPair(liveFrames,calibrationThreshold(),
                activeGapMin(),activeGapMax(),trainedAxialShare);
        if(pair!=null&&now-pair.secondAt>=85L&&
                now-pair.secondAt<400L){
            cooldownUntil=now+1100L;
            liveFrames.clear();
            onTap.onBackDoubleTap();
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}

    void close(){
        cancelCalibration();
        enabled=false;foreground=false;focused=false;
        refresh();
    }
}
