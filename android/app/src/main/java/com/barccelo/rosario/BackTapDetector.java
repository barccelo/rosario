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
    private static final int SCRATCH = 3;
    private static final int MOVEMENT = 2;
    private static final int VERIFY = 2;
    private static final int TOTAL = TRAIN + SCRATCH + MOVEMENT + VERIFY;
    // v1 sólo guardaba amplitud y tiempo: no podía distinguir roces.
    // Recalibrar una vez con ejemplos reales de deslizamiento del dedo.
    private static final int PROFILE_VERSION = 2;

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
    private final List<Pair> negatives = new ArrayList<>();
    private final List<Pair> trainedPositives = new ArrayList<>();
    private final List<Pair> trainedNegatives = new ArrayList<>();

    private volatile boolean hasProfile;
    private float trainedThreshold;
    private long trainedGap;
    private float trainedAxialShare;
    private float trainedWidth;
    private float trainedActivity;
    private float trainedQuiet;
    private float trainedExtraPeaks;
    private long trainedGapTolerance;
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
        final float width;
        final float sharpness;
        Peak(long at,float magnitude,float axialShare,float width,float sharpness) {
            this.at=at;this.magnitude=magnitude;this.axialShare=axialShare;
            this.width=width;this.sharpness=sharpness;
        }
    }

    // Huella de cada doble golpe, no sólo dos umbrales de fuerza:
    // intervalo, duración de pulsos, actividad de roce entre ellos,
    // reposo, impactos adicionales y forma abrupta de los picos.
    private static final class Pair {
        final float minimum;
        final long separation;
        final long secondAt;
        final float axialShare;
        final float width;
        final float activity;
        final float quiet;
        final float sharpness;
        final float extras;

        Pair(Peak a,Peak b,List<Frame> samples,List<Peak> peaks) {
            minimum=Math.min(a.magnitude,b.magnitude);
            separation=b.at-a.at;
            secondAt=b.at;
            axialShare=(a.axialShare+b.axialShare)*.5f;
            width=(a.width+b.width)*.5f;
            sharpness=(a.sharpness+b.sharpness)*.5f;
            float energy=0;
            int background=0,between=0,calm=0;
            for(Frame f:samples){
                if(f.at>=a.at-190L&&f.at<=b.at+190L&&
                    Math.abs(f.at-a.at)>75L&&Math.abs(f.at-b.at)>75L){
                    energy+=Math.min(3f,f.strength/Math.max(.6f,minimum));
                    background++;
                }
                if(f.at>a.at+35L&&f.at<b.at-25L){
                    between++;
                    if(f.strength<minimum*.45f)calm++;
                }
            }
            activity=background==0?0:energy/background;
            quiet=between==0?0:(float)calm/between;
            int extra=0;
            for(Peak p:peaks)if(p.at>=a.at-190L&&p.at<=b.at+190L&&
                Math.abs(p.at-a.at)>75L&&Math.abs(p.at-b.at)>75L&&
                p.magnitude>minimum*.48f)extra++;
            extras=extra;
        }

        // Restaurar una plantilla guardada: no es una muestra cruda.
        Pair(float minimum,long separation,float axialShare,float width,
             float activity,float quiet,float sharpness,float extras){
            this.minimum=minimum;this.separation=separation;
            this.secondAt=0L;this.axialShare=axialShare;this.width=width;
            this.activity=activity;this.quiet=quiet;
            this.sharpness=sharpness;this.extras=extras;
        }

        String encoded(){
            return minimum+","+separation+","+axialShare+","+width+","+
                activity+","+quiet+","+sharpness+","+extras;
        }
        static Pair decode(String raw){
            try{
                String[] p=raw.split(",");
                if(p.length!=8)return null;
                float min=Float.parseFloat(p[0]);
                long gap=Long.parseLong(p[1]);
                float axial=Float.parseFloat(p[2]),width=Float.parseFloat(p[3]);
                float activity=Float.parseFloat(p[4]),quiet=Float.parseFloat(p[5]);
                float sharp=Float.parseFloat(p[6]),extra=Float.parseFloat(p[7]);
                if(!Float.isFinite(min)||!Float.isFinite(axial)||
                   !Float.isFinite(width)||!Float.isFinite(activity)||
                   !Float.isFinite(quiet)||!Float.isFinite(sharp)||
                   !Float.isFinite(extra)||gap<120||gap>750||
                   min<.1f||min>90f||width<0||width>250f||
                   activity<0||activity>3f||quiet<0||quiet>1f)return null;
                return new Pair(min,gap,axial,width,activity,quiet,sharp,extra);
            }catch(Exception ignored){return null;}
        }
    }

    private static String encodePairs(List<Pair> pairs){
        StringBuilder text=new StringBuilder();
        for(Pair pair:pairs){
            if(text.length()>0)text.append(";");
            text.append(pair.encoded());
        }
        return text.toString();
    }

    private static boolean decodePairs(String encoded,List<Pair> into){
        into.clear();
        if(encoded==null||encoded.isEmpty())return true;
        for(String raw:encoded.split(";")){
            Pair pair=Pair.decode(raw);
            if(pair==null){into.clear();return false;}
            into.add(pair);
        }
        return true;
    }

    private static float signatureDistance(Pair a,Pair b){
        float gap=Math.abs(a.separation-b.separation)/160f;
        float width=Math.abs(a.width-b.width)/85f;
        float background=Math.abs(a.activity-b.activity)/.65f;
        float quiet=Math.abs(a.quiet-b.quiet)/.55f;
        float sharp=Math.abs(a.sharpness-b.sharpness)/4f;
        float extras=Math.abs(a.extras-b.extras)/3f;
        float axis=Math.abs(a.axialShare-b.axialShare)/.45f;
        return gap*.27f+width*.18f+background*.23f+
            quiet*.12f+sharp*.08f+extras*.07f+axis*.05f;
    }

    private static float distanceTo(Pair candidate,List<Pair> references){
        float minimum=Float.POSITIVE_INFINITY;
        for(Pair reference:references)
            minimum=Math.min(minimum,signatureDistance(candidate,reference));
        return minimum;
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
        hasProfile=false;
        trainedPositives.clear();
        trainedNegatives.clear();
        if(preferences.getInt("calibration_version",0)!=PROFILE_VERSION)return;
        float threshold=preferences.getFloat("calibration_threshold",0f);
        long gap=preferences.getLong("calibration_gap",0L);
        float axial=preferences.getFloat("calibration_axial",0f);
        float width=preferences.getFloat("calibration_width",0f);
        float activity=preferences.getFloat("calibration_activity",-1f);
        float quiet=preferences.getFloat("calibration_quiet",-1f);
        float extras=preferences.getFloat("calibration_extras",-1f);
        long tolerance=preferences.getLong("calibration_gap_tolerance",0L);
        boolean decoded=decodePairs(preferences.getString("calibration_positive",""),
                       trainedPositives)&&
            decodePairs(preferences.getString("calibration_negative",""),
                       trainedNegatives);
        // Si un roce no produce ni siquiera un falso par, es una
        // muestra negativa válida: no exigir que existan varios pares
        // negativos. Las cinco capturas se validan por separado.
        if(decoded&&trainedPositives.size()==TRAIN&&
           preferences.getInt("calibration_negative_captures",0)==SCRATCH+MOVEMENT&&
           threshold>=.55f&&threshold<=35f&&
           gap>=130&&gap<=650&&width>=10&&width<=150&&
           activity>=0&&activity<=3f&&quiet>=0&&quiet<=1&&
           extras>=0&&tolerance>=40&&tolerance<=140){
            trainedThreshold=threshold;
            trainedGap=gap;trainedAxialShare=axial;trainedWidth=width;
            trainedActivity=activity;trainedQuiet=quiet;
            trainedExtraPeaks=extras;trainedGapTolerance=tolerance;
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
            notifyCalibration("recording",
                    completed>=TRAIN&&completed<TRAIN+SCRATCH?
                      "Desliza o acaricia con el dedo la parte trasera SIN golpearla.":
                    completed>=TRAIN+SCRATCH&&completed<TRAIN+SCRATCH+MOVEMENT?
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
                notifyCalibration("retry","No distinguí dos golpes. Repite los dos toques.");
                return;
            }
            positives.add(sample);
            completed++;
        }else if(completed<TRAIN+SCRATCH+MOVEMENT){
            // Muestras NEGATIVAS: tres roces con el dedo y dos movimientos
            // sin golpe. Guardar la huella de cualquier falso par producido.
            Pair negative=findPair(captureFrames,.42f,130L,720L,0f);
            if(negative!=null)negatives.add(negative);
            completed++;
        }else{
            Pair verified=findPair(captureFrames,calibrationThreshold(),
                    activeGapMin(),activeGapMax(),trainedAxialShare);
            if(verified==null||!matchesTrainedTaps(verified)){
                notifyCalibration("retry",
                    "El patrón no coincide todavía. Repite el doble toque.");
                return;
            }
            completed++;
        }
        if(completed==TRAIN+SCRATCH+MOVEMENT && !buildCandidateProfile()){
            completed=0;positives.clear();negatives.clear();
            notifyCalibration("restart",
                "Los roces se parecen demasiado a los golpes. Repite la calibración con golpes secos y roces normales.");
            return;
        }
        if(completed>=TOTAL){
            persistProfile();
            calibration=false;epoch++;
            capturing=false;recording=false;
            enabled=true;
            preferences.edit().putBoolean("enabled",true).apply();
            refresh();
            notifyCalibration("complete",
                "Patrón aprendido y comprobado. El doble toque ya puede avanzar.");
            return;
        }
        if(completed==TRAIN){
            notifyCalibration("progress",
                "Ahora registra tres roces del dedo por detrás, sin golpes.");
        }else if(completed==TRAIN+SCRATCH){
            notifyCalibration("progress",
                "Ahora registra dos movimientos normales del teléfono.");
        }else if(completed==TRAIN+SCRATCH+MOVEMENT){
            notifyCalibration("progress",
                "El patrón está aprendido. Comprueba dos dobles toques.");
        }else{
            notifyCalibration("progress","Muestra registrada.");
        }
    }

    private boolean buildCandidateProfile(){
        if(positives.size()!=TRAIN)return false;
        ArrayList<Float> values=new ArrayList<>(),axes=new ArrayList<>(),
            widths=new ArrayList<>(),activities=new ArrayList<>(),
            quiets=new ArrayList<>(),extras=new ArrayList<>();
        long minGap=Long.MAX_VALUE,maxGap=0;
        for(Pair pair:positives){
            values.add(pair.minimum);axes.add(pair.axialShare);
            widths.add(pair.width);activities.add(pair.activity);
            quiets.add(pair.quiet);extras.add(pair.extras);
            minGap=Math.min(minGap,pair.separation);
            maxGap=Math.max(maxGap,pair.separation);
        }
        trainedGap=medianGap(positives);
        trainedGapTolerance=Math.max(55L,Math.min(125L,(maxGap-minGap)/2L+48L));
        trainedThreshold=Math.max(.56f,median(values)*.35f);
        trainedAxialShare=median(axes);
        trainedWidth=median(widths);
        trainedActivity=median(activities);
        trainedQuiet=median(quiets);
        trainedExtraPeaks=median(extras);
        trainedPositives.clear();trainedPositives.addAll(positives);
        trainedNegatives.clear();trainedNegatives.addAll(negatives);

        // Una calibración con roces prácticamente idénticos a los golpes
        // no puede garantizar fiabilidad: rechazarla antes de activarla.
        for(Pair pair:positives){
            float positive=distanceTo(pair,trainedPositives);
            float negative=distanceTo(pair,trainedNegatives);
            if(negative<.12f && positive<.12f)return false;
        }
        return trainedWidth>=10f&&trainedWidth<=150f &&
            trainedActivity<2.8f&&trainedGap>=130&&trainedGap<=650;
    }

    private float calibrationThreshold(){
        // La coincidencia con el patrón manda. El deslizador sólo ajusta
        // la amplitud mínima ligeramente, sin aceptar roces por fuerza.
        float factor=1.05f-(sensitivity-1)*.012f;
        return Math.max(.54f,trainedThreshold*factor);
    }
    private long activeGapMin(){
        return Math.max(130L,trainedGap-trainedGapTolerance);
    }
    private long activeGapMax(){
        return Math.min(700L,trainedGap+trainedGapTolerance);
    }

    private boolean matchesTrainedTaps(Pair pair){
        if(trainedPositives.size()<TRAIN)return false;
        if(Math.abs(pair.separation-trainedGap)>trainedGapTolerance)return false;
        if(pair.width>Math.min(155f,Math.max(trainedWidth*1.85f,trainedWidth+34f)))
            return false;
        if(pair.activity>Math.min(1.45f,
              Math.max(trainedActivity*2.1f+.18f,trainedActivity+.32f)))
            return false;
        if(pair.extras>Math.max(trainedExtraPeaks+1.5f,2.5f))return false;
        if(trainedQuiet>.20f&&pair.quiet<trainedQuiet*.43f)return false;
        float positive=distanceTo(pair,trainedPositives);
        // Ajuste de sensibilidad sobre la SIMILITUD, no como detector
        // independiente basado en la fuerza de aceleración.
        float allowed=.43f+(sensitivity-5)*.019f;
        if(positive>allowed)return false;
        float negative=distanceTo(pair,trainedNegatives);
        return Float.isInfinite(negative)||positive+.045f<negative*.84f;
    }

    private void persistProfile(){
        preferences.edit().putInt("calibration_version",PROFILE_VERSION)
          .putFloat("calibration_threshold",trainedThreshold)
          .putLong("calibration_gap",trainedGap)
          .putFloat("calibration_axial",trainedAxialShare)
          .putFloat("calibration_width",trainedWidth)
          .putFloat("calibration_activity",trainedActivity)
          .putFloat("calibration_quiet",trainedQuiet)
          .putFloat("calibration_extras",trainedExtraPeaks)
          .putLong("calibration_gap_tolerance",trainedGapTolerance)
          .putString("calibration_positive",encodePairs(trainedPositives))
          .putString("calibration_negative",encodePairs(trainedNegatives))
          .putInt("calibration_negative_captures",SCRATCH+MOVEMENT)
          .apply();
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
            long time=current.at;
            int start=i,end=i;
            while(start>0&&time-samples.get(start-1).at<165&&
                  samples.get(start-1).strength>current.strength*.55f)start--;
            while(end+1<samples.size()&&samples.get(end+1).at-time<165&&
                  samples.get(end+1).strength>current.strength*.55f)end++;
            float width=Math.max(10L,samples.get(end).at-samples.get(start).at);
            if(width>190f)continue;
            float shoulder=0;int n=0;
            for(Frame f:samples){
                long distance=Math.abs(f.at-time);
                if(distance>=60L&&distance<=145L){
                    shoulder+=f.strength;n++;
                }
            }
            float sharpness=(current.strength+.2f)/((n==0?0:shoulder/n)+.2f);
            Peak candidate=new Peak(time,current.strength,current.axial,
                    width,Math.min(20f,sharpness));
            if(!peaks.isEmpty()&&time-peaks.get(peaks.size()-1).at<95L){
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
                    strongest=new Pair(first,second,frames,peaks);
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
        if(pair!=null&&matchesTrainedTaps(pair)&&
                now-pair.secondAt>=125L&&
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
